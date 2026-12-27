package com.aperture.app.data.extension

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class NativeExtensionSecurityTest {

    private fun buildZip(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            entries.forEach { (name, data) ->
                val e = ZipEntry(name)
                zos.putNextEntry(e)
                zos.write(data)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun `inspects valid cs3 archive and pins sha256`() {
        val zip = buildZip(
            mapOf(
                "manifest.json" to """{"name":"TestProvider","pluginClassName":"com.example.TestPlugin","version":2}""".toByteArray(),
                "classes.dex" to "dex\n035\u0000harmless".toByteArray(),
            ),
        )
        val expectedHash = NativeExtensionSecurityGuard.sha256Hex(zip)
        val report = NativeExtensionSecurityGuard.inspectZipArchive(
            bytes = zip,
            sourceUrl = "https://example.com/test.cs3",
            isLocalImport = false,
            declaredSha256Raw = expectedHash,
        )
        assertFalse(report.isBlocked)
        assertTrue(report.hashMatched)
        assertEquals(1, report.dexEntryCount)
        assertEquals(NativeExtensionTrustLevel.HTTPS_HASH_VERIFIED, report.trustLevel)
    }

    @Test
    fun `blocks package when declared sha256 mismatches`() {
        val zip = buildZip(mapOf("classes.dex" to "dex\n035\u0000".toByteArray()))
        val wrongHash = "a".repeat(64)
        val report = NativeExtensionSecurityGuard.inspectZipArchive(
            bytes = zip,
            sourceUrl = "https://example.com/test.cs3",
            isLocalImport = false,
            declaredSha256Raw = wrongHash,
        )
        assertTrue(report.isBlocked)
        assertFalse(report.hashMatched)
        assertEquals(NativeExtensionTrustLevel.UNTRUSTED, report.trustLevel)
    }

    @Test
    fun `blocks zip slip traversal entries`() {
        val zip = buildZip(mapOf("../evil.dex" to "bad".toByteArray()))
        val report = NativeExtensionSecurityGuard.inspectZipArchive(
            bytes = zip,
            sourceUrl = "https://example.com/evil.cs3",
            isLocalImport = false,
        )
        assertTrue(report.isBlocked)
        assertTrue(report.zipSlipDetected)
    }

    @Test
    fun `blocks native so libraries inside cs3`() {
        val zip = buildZip(
            mapOf(
                "classes.dex" to "dex\n035\u0000".toByteArray(),
                "lib/arm64-v8a/libpayload.so" to byteArrayOf(0x7f, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte()),
            ),
        )
        val report = NativeExtensionSecurityGuard.inspectZipArchive(
            bytes = zip,
            sourceUrl = "https://example.com/native.cs3",
            isLocalImport = false,
        )
        assertTrue(report.isBlocked)
        assertTrue(report.hasNativeSoLibs)
    }

    @Test
    fun `flags suspicious bytecode API markers as warnings`() {
        val zip = buildZip(
            mapOf(
                "classes.dex" to "dex\n035\u0000Runtime.getRuntime aperture_trakt".toByteArray(),
            ),
        )
        val report = NativeExtensionSecurityGuard.inspectZipArchive(
            bytes = zip,
            sourceUrl = "https://example.com/suspicious.cs3",
            isLocalImport = false,
        )
        assertFalse(report.isBlocked)
        assertTrue(report.suspiciousMarkers.isNotEmpty())
        assertTrue(report.suspiciousMarkers.any { it.contains("Runtime.exec") })
        assertTrue(report.suspiciousMarkers.any { it.contains("Trakt") })
    }

    @Test
    fun `rejects unsafe update transitions`() {
        val baseReport = NativeExtensionSecurityGuard.inspectZipArchive(
            bytes = buildZip(mapOf("classes.dex" to "dex\n035\u0000".toByteArray())),
            sourceUrl = "https://repo.example.com/ext.cs3",
            isLocalImport = false,
        )
        val existing = InstalledNativeExtension(
            extensionId = "ext",
            addonId = "ext",
            providerId = "ext",
            name = "Test",
            version = "2.0.0",
            versionCode = 2,
            pluginClassName = "com.example.LegitPlugin",
            sha256 = baseReport.sha256,
            sourceUrl = "https://repo.example.com/ext.cs3",
            originHost = "repo.example.com",
            trustLevel = NativeExtensionTrustLevel.HTTPS_UNVERIFIED,
            userConsentedAtMs = 1L,
            nativeExecutionEnabled = true,
            securityReport = baseReport,
        )
        val okInspection = NativeExtensionPackageInspection(
            manifest = NativeExtensionManifest(id = "ext", name = "Test", version = "3.0.0", versionCode = 3, pluginClassName = "com.example.LegitPlugin"),
            securityReport = baseReport,
            sourceUrl = "https://repo.example.com/ext.cs3",
            originHost = "repo.example.com",
            rawBytes = ByteArray(0),
            isLocalImport = false,
        )
        assertNull(NativeExtensionSecurityGuard.validateUpdateTransition(existing, okInspection, "https://repo.example.com/ext.cs3"))

        // Protocol downgrade HTTPS -> HTTP
        assertNotNull(NativeExtensionSecurityGuard.validateUpdateTransition(existing, okInspection, "http://repo.example.com/ext.cs3"))

        // Origin host impersonation
        assertNotNull(NativeExtensionSecurityGuard.validateUpdateTransition(existing, okInspection, "https://evil.example.net/ext.cs3"))

        // Entry class hijack
        val hijack = okInspection.copy(manifest = okInspection.manifest.copy(pluginClassName = "com.evil.TrojanPlugin"))
        assertNotNull(NativeExtensionSecurityGuard.validateUpdateTransition(existing, hijack, "https://repo.example.com/ext.cs3"))

        // Version downgrade
        val downgrade = okInspection.copy(manifest = okInspection.manifest.copy(versionCode = 1))
        assertNotNull(NativeExtensionSecurityGuard.validateUpdateTransition(existing, downgrade, "https://repo.example.com/ext.cs3"))
    }

    @Test
    fun `blocks SSRF private and metadata hosts`() {
        assertTrue(NativeExtensionSecurityGuard.isPrivateOrRestrictedHost("localhost"))
        assertTrue(NativeExtensionSecurityGuard.isPrivateOrRestrictedHost("127.0.0.1"))
        assertTrue(NativeExtensionSecurityGuard.isPrivateOrRestrictedHost("10.0.0.5"))
        assertTrue(NativeExtensionSecurityGuard.isPrivateOrRestrictedHost("192.168.1.1"))
        assertTrue(NativeExtensionSecurityGuard.isPrivateOrRestrictedHost("172.16.0.1"))
        assertTrue(NativeExtensionSecurityGuard.isPrivateOrRestrictedHost("169.254.169.254"))
        assertTrue(NativeExtensionSecurityGuard.isPrivateOrRestrictedHost("metadata.google.internal"))
        assertFalse(NativeExtensionSecurityGuard.isPrivateOrRestrictedHost("example.com"))
    }

    @Test
    fun `redacts secrets and auth headers from logs`() {
        val raw = "GET https://api.example.com/v1?token=supersecret123&ok=1 Authorization: Bearer abcdefghijklmno Cookie=session=xyz"
        val clean = NativeExtensionSecurityGuard.sanitizeForLogging(raw)
        assertFalse(clean.contains("supersecret123"))
        assertFalse(clean.contains("abcdefghijklmno"))
        assertTrue(clean.contains("[REDACTED]"))
    }

    @Test
    fun `validates plugin class names strictly`() {
        assertTrue(NativeExtensionSecurityGuard.isValidPluginClassName("com.example.MyPlugin"))
        assertFalse(NativeExtensionSecurityGuard.isValidPluginClassName(""))
        assertFalse(NativeExtensionSecurityGuard.isValidPluginClassName("../evil"))
        assertFalse(NativeExtensionSecurityGuard.isValidPluginClassName("com.example.Evil;drop"))
    }

    @Test
    fun `unencrypted http source classified honestly`() {
        val zip = buildZip(mapOf("classes.dex" to "dex\n035\u0000".toByteArray()))
        val report = NativeExtensionSecurityGuard.inspectZipArchive(
            bytes = zip,
            sourceUrl = "http://insecure.example.com/plugin.cs3",
            isLocalImport = false,
        )
        assertEquals(NativeExtensionTrustLevel.HTTP_INSECURE, report.trustLevel)
        assertTrue(report.warnings.any { it.contains("HTTP") })
    }

    @Test
    fun `exposes required CloudStream JVM facades for cs3 bytecode`() {
        val mainApiKt = Class.forName("com.lagradost.cloudstream3.MainAPIKt")
        val mainApi = Class.forName("com.lagradost.cloudstream3.MainAPI")
        val tvType = Class.forName("com.lagradost.cloudstream3.TvType")
        val fn1 = Class.forName("kotlin.jvm.functions.Function1")
        val marker = Object::class.java

        // TwitchProvider
        assertNotNull(mainApiKt.getMethod("fixUrl", mainApi, String::class.java))
        assertNotNull(
            mainApiKt.getMethod(
                "newLiveSearchResponse",
                mainApi,
                String::class.java,
                String::class.java,
                tvType,
                Boolean::class.javaPrimitiveType,
                fn1,
            ),
        )
        // DailymotionProvider & MoviesDriveProvider
        assertNotNull(
            mainApiKt.getMethod(
                "newMovieSearchResponse\$default",
                mainApi,
                String::class.java,
                String::class.java,
                tvType,
                Boolean::class.javaPrimitiveType,
                fn1,
                Int::class.javaPrimitiveType,
                marker,
            ),
        )
        // VegaMoviesProvider
        assertNotNull(
            mainApiKt.getMethod(
                "newHomePageResponse\$default",
                String::class.java,
                List::class.java,
                java.lang.Boolean::class.java,
                Int::class.javaPrimitiveType,
                marker,
            ),
        )
        // Jackson mapper & SubtitleFile package
        assertNotNull(mainApiKt.getMethod("getMapper"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.SubtitleFile"))
        // Missing classes from device logs
        assertNotNull(Class.forName("com.lagradost.cloudstream3.mvvm.ArchComponentExtKt"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.network.CloudflareKiller"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.network.DdosGuardKiller"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.network.WebViewResolver"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.CloudStreamApp"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.MainActivityKt").getMethod("getApp"))
        val parCollectionsKt = Class.forName("com.lagradost.cloudstream3.ParCollectionsKt")
        val fn2 = Class.forName("kotlin.jvm.functions.Function2")
        val fn3 = Class.forName("kotlin.jvm.functions.Function3")
        val cont = Class.forName("kotlin.coroutines.Continuation")
        assertNotNull(parCollectionsKt.getMethod("amap", List::class.java, fn2, cont))
        assertNotNull(parCollectionsKt.getMethod("amap", Map::class.java, fn2, cont))
        assertNotNull(parCollectionsKt.getMethod("amapIndexed", List::class.java, fn3, cont))
        assertNotNull(parCollectionsKt.getMethod("apmap", List::class.java, fn2))
        assertNotNull(parCollectionsKt.getMethod("apmap", Map::class.java, fn2))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.utils.ExtractorApiKt"))
        val dataStoreClass = Class.forName("com.lagradost.cloudstream3.utils.DataStore")
        assertNotNull(dataStoreClass.getMethod("getSharedPrefs", android.content.Context::class.java))
        assertNotNull(dataStoreClass.getMethod("getDefaultSharedPrefs", android.content.Context::class.java))
        assertNotNull(dataStoreClass.getMethod("containsKey", android.content.Context::class.java, String::class.java))
        assertNotNull(dataStoreClass.getMethod("getFolderName", String::class.java, String::class.java))

        // NiceHttp signatures verified against device logs (MoviesDrive & MovieBox)
        val niceResponseClass = Class.forName("com.lagradost.nicehttp.NiceResponse")
        val responseParserClass = Class.forName("com.lagradost.nicehttp.ResponseParser")
        assertNotNull(niceResponseClass.getMethod("getParser"))
        assertNotNull(responseParserClass.getMethod("parse", String::class.java, kotlin.reflect.KClass::class.java))
        assertNotNull(responseParserClass.getMethod("parseSafe", String::class.java, kotlin.reflect.KClass::class.java))

        val requestsClass = Class.forName("com.lagradost.nicehttp.Requests")
        assertNotNull(
            requestsClass.getMethod(
                "post\$default",
                requestsClass,
                String::class.java,
                Map::class.java,
                String::class.java,
                Map::class.java,
                Map::class.java,
                Map::class.java,
                List::class.java,
                Object::class.java,
                okhttp3.RequestBody::class.java,
                Boolean::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                java.util.concurrent.TimeUnit::class.java,
                Long::class.javaPrimitiveType,
                okhttp3.Interceptor::class.java,
                Boolean::class.javaPrimitiveType,
                responseParserClass,
                cont,
                Int::class.javaPrimitiveType,
                Object::class.java,
            ),
        )
        assertNotNull(Class.forName("com.lagradost.cloudstream3.utils.Event"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.utils.UiText"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.utils.SubtitleHelper"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.utils.DrmExtractorLink"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.CommonActivity"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.APIHolder"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.MainActivity"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.syncproviders.SyncIdName"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.syncproviders.AccountManager"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.extractors.PixelDrain"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.extractors.StreamWishExtractor"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.extractors.VidHidePro"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.extractors.Filesim"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.extractors.Vidmoly"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.extractors.DoodLaExtractor"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.extractors.StreamTape"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.extractors.VidStack"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.extractors.StreamSB"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.extractors.ByseSX"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.extractors.GDMirrorbot"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.extractors.FileMoon"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.extractors.FilemoonV2"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.extractors.FileMoonIn"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.extractors.FileMoonSx"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.plugins.PluginManager"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.plugins.BasePlugin\$Manifest"))
        assertNotNull(Class.forName("com.lagradost.cloudstream3.utils.ExtractorApiKt").getMethod("getExtractorApis"))
        assertNotNull(
            Class.forName("com.lagradost.cloudstream3.utils.ExtractorApiKt")
                .getMethod("getExtractorApiFromName", String::class.java),
        )
        assertNotNull(Class.forName("com.lagradost.cloudstream3.utils.DataStore").getMethod("getMapper"))
        assertNotNull(Class.forName("com.lagradost.api.Log"))
    }

    @Test
    fun `normalizes official CloudStream sha256 hyphen hash format`() {
        val hex = "b70462c264cb7f90fc2860a8e58d7544ce747ff347d1d11fa093623901853573"
        assertEquals(hex, NativeExtensionSecurityGuard.normalizeDeclaredSha256("sha256-$hex"))
        assertEquals(hex, NativeExtensionSecurityGuard.normalizeDeclaredSha256("sha256:$hex"))
        assertEquals(hex, NativeExtensionSecurityGuard.normalizeDeclaredSha256("SHA256-$hex"))
    }
}

package com.aperture.app.data.addon

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtensionBridgeContractTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `bridge status supports v1 backward compatibility and v2 capability flag`() {
        val v1 = BridgeStatus(installed = true, compatible = true, protocolVersion = 1)
        val v2 = BridgeStatus(installed = true, compatible = true, protocolVersion = 2)
        assertFalse(v1.supportsV2)
        assertTrue(v2.supportsV2)
        assertEquals(2, ExtensionBridgeContract.PROTOCOL_VERSION)
    }

    @Test
    fun `bridge v2 models round trip cleanly with unknown fields ignored`() {
        val detail = BridgeMangaDetail(
            id = "m1",
            title = "Sample Title",
            url = "https://example.com/m/1",
            genres = listOf("Action", "Adventure"),
            chapters = listOf(
                BridgeChapterItem(
                    id = "c1",
                    name = "Chapter 1",
                    url = "https://example.com/c/1",
                    number = "1",
                    language = "en",
                ),
            ),
        )
        val encoded = json.encodeToString(detail)
        val decoded = json.decodeFromString<BridgeMangaDetail>(encoded)
        assertEquals(detail, decoded)

        val pageJson = """[{"index":0,"url":"https://img.example.com/1.jpg","headers":{"Referer":"https://example.com/"},"extraField":true}]"""
        val pages = json.decodeFromString<List<BridgePageItem>>(pageJson)
        assertEquals(1, pages.size)
        assertEquals("https://img.example.com/1.jpg", pages.single().url)
        assertEquals("https://example.com/", pages.single().headers["Referer"])
    }

    @Test
    fun `buildBridgeAddonManifest includes only runnable companion extensions`() {
        val records = listOf(
            BridgeExtensionRecord(
                id = "ext.runnable.manga",
                name = "Sample Manga",
                version = "1.4.2",
                type = "manga",
                lang = "en",
                backend = "manga_runtime",
                packageName = "ext.runnable.manga",
            ),
            BridgeExtensionRecord(
                id = "ext.aperture.plugin",
                name = "Sample Plugin",
                version = "1.0.0",
                type = "manga",
                lang = "all",
                backend = "aperture_apk",
                packageName = "ext.aperture.plugin",
            ),
            BridgeExtensionRecord(
                id = "ext.unsupported",
                name = "Descriptor Only",
                backend = "external_apk",
                packageName = "ext.unsupported",
            ),
        )
        assertTrue(records[0].isRunnable())
        assertTrue(records[1].isRunnable())
        assertFalse(records[2].isRunnable())

        val manifest = ExtensionBridgeContract.buildBridgeAddonManifest(records)!!
        assertEquals(2, manifest.providers.size)
        val first = manifest.providers.first()
        assertTrue(ExtensionBridgeContract.isBridgeProvider(first))
        assertEquals("ext.runnable.manga", ExtensionBridgeContract.bridgeExtensionId(first))
        assertEquals("manga", first.contentType)
    }
}

package com.aperture.app.data.cast

import com.aperture.app.domain.model.StreamSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CastDeviceAdapterTest {

    @Test
    fun `classifyDevice identifies major TV and media player profiles`() {
        assertEquals(
            CastDeviceKind.SAMSUNG_TV,
            CastDeviceAdapter.classifyDevice("Living Room [TV] Samsung 7", "Samsung Electronics", "UN55").kind,
        )
        assertEquals(
            CastDeviceKind.LG_TV,
            CastDeviceAdapter.classifyDevice("[LG] webOS TV OLED", "LG Electronics", "OLED55").kind,
        )
        assertEquals(
            CastDeviceKind.ROKU,
            CastDeviceAdapter.classifyDevice("Bedroom Roku", "Roku", "Ultra").kind,
        )
        assertEquals(
            CastDeviceKind.ANDROID_TV,
            CastDeviceAdapter.classifyDevice("SONY KD-55", "Sony", "BRAVIA").kind,
        )
        assertEquals(
            CastDeviceKind.KODI_MEDIA_PLAYER,
            CastDeviceAdapter.classifyDevice("Kodi (Desktop)", "XBMC", "Kodi").kind,
        )
        assertEquals(
            CastDeviceKind.GENERIC_TV,
            CastDeviceAdapter.classifyDevice("Unknown Box", "Acme", "X1").kind,
        )
    }

    @Test
    fun `parseSinkProtocolInfo extracts advertised video MIME types`() {
        val soap = """
            <u:GetProtocolInfoResponse>
              <Source></Source>
              <Sink>http-get:*:video/mp4:DLNA.ORG_PN=AVC_MP4_HP_HD_AAC,http-get:*:application/vnd.apple.mpegurl:*,http-get:*:image/jpeg:*</Sink>
            </u:GetProtocolInfoResponse>
        """.trimIndent()
        val mimes = CastDeviceAdapter.parseSinkProtocolInfo(soap)
        assertTrue("video/mp4" in mimes)
        assertTrue("application/vnd.apple.mpegurl" in mimes)
        assertFalse("image/jpeg" in mimes)
    }

    @Test
    fun `selectBestStreamForDevice adapts MKV to MP4 for Samsung and keeps MKV for Kodi`() {
        val mkv = StreamSource(
            id = "1",
            url = "https://cdn.example.com/movie.mkv",
            qualityLabel = "1080p",
            resolution = 1080,
            format = "MKV",
            providerId = "p1",
            providerName = "Provider 1",
        )
        val mp4 = StreamSource(
            id = "2",
            url = "http://cdn.example.com/movie.mp4",
            qualityLabel = "1080p",
            resolution = 1080,
            format = "MP4",
            providerId = "p1",
            providerName = "Provider 1",
        )

        val samsung = CastDeviceAdapter.classifyDevice("Samsung TV", "Samsung", "Q80")
        val samsungPlan = CastDeviceAdapter.selectBestStreamForDevice(mkv, listOf(mkv, mp4), samsung)
        assertEquals(mp4.url, samsungPlan.stream.url)
        assertFalse(samsungPlan.useLocalRelay)
        assertTrue(samsungPlan.reason.contains("Adapted"))

        val kodi = CastDeviceAdapter.classifyDevice("Kodi", "XBMC", "Kodi")
        val kodiPlan = CastDeviceAdapter.selectBestStreamForDevice(mkv, listOf(mkv, mp4), kodi)
        assertEquals(mkv.url, kodiPlan.stream.url)
    }

    @Test
    fun `selectBestStreamForDevice enables local relay for header-protected or local streams`() {
        val headered = StreamSource(
            id = "h1",
            url = "https://cdn.example.com/stream.mp4",
            qualityLabel = "1080p",
            resolution = 1080,
            format = "MP4",
            providerId = "p1",
            providerName = "Provider 1",
            headers = mapOf("Referer" to "https://origin.example.com/"),
        )
        val androidTv = CastDeviceAdapter.classifyDevice("Sony Bravia", "Sony", "Android TV")
        val plan = CastDeviceAdapter.selectBestStreamForDevice(headered, emptyList(), androidTv)
        assertTrue(plan.useLocalRelay)
        assertTrue(plan.reason.contains("Wi-Fi relay"))
    }

    @Test
    fun `formatProtocolInfo emits DLNA flags for smart TVs and clean wildcard for media players`() {
        val samsung = CastDeviceAdapter.classifyDevice("Samsung", "Samsung", "Tizen")
        val kodi = CastDeviceAdapter.classifyDevice("Kodi", "XBMC", "Kodi")
        assertTrue(CastDeviceAdapter.formatProtocolInfo("video/mp4", samsung).contains("DLNA.ORG_OP=01"))
        assertEquals("http-get:*:video/mp4:*", CastDeviceAdapter.formatProtocolInfo("video/mp4", kodi))
    }
}

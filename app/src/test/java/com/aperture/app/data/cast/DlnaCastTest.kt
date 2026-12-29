package com.aperture.app.data.cast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DlnaCastTest {

    @Test
    fun `isPrivateLanHost allows only RFC1918 IPv4 addresses`() {
        assertTrue(DlnaCastManager.isPrivateLanHost("192.168.1.42"))
        assertTrue(DlnaCastManager.isPrivateLanHost("10.0.0.5"))
        assertTrue(DlnaCastManager.isPrivateLanHost("172.16.0.1"))
        assertTrue(DlnaCastManager.isPrivateLanHost("172.31.255.254"))

        assertFalse(DlnaCastManager.isPrivateLanHost("172.32.0.1"))
        assertFalse(DlnaCastManager.isPrivateLanHost("8.8.8.8"))
        assertFalse(DlnaCastManager.isPrivateLanHost("example.com"))
        assertFalse(DlnaCastManager.isPrivateLanHost("127.0.0.1"))
    }

    @Test
    fun `parseSsdpLocation and parseDeviceDescriptionXml resolve AVTransport control URL`() {
        val ssdp = """
            HTTP/1.1 200 OK
            CACHE-CONTROL: max-age=1800
            LOCATION: http://192.168.1.25:9197/dmr
            ST: urn:schemas-upnp-org:device:MediaRenderer:1
        """.trimIndent()
        assertEquals("http://192.168.1.25:9197/dmr", DlnaCastManager.parseSsdpLocation(ssdp))

        val xml = """
            <root>
              <device>
                <friendlyName>Living Room TV</friendlyName>
                <manufacturer>Acme TV</manufacturer>
                <modelName>Smart 4K</modelName>
                <UDN>uuid:1234-5678</UDN>
                <serviceList>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                    <controlURL>/upnp/control/AVTransport1</controlURL>
                  </service>
                </serviceList>
              </device>
            </root>
        """.trimIndent()
        val dev = DlnaCastManager.parseDeviceDescriptionXml("http://192.168.1.25:9197/dmr", xml)
        assertNotNull(dev)
        assertEquals("Living Room TV", dev!!.name)
        assertEquals("Acme TV", dev.manufacturer)
        assertEquals("http://192.168.1.25:9197/upnp/control/AVTransport1", dev.controlUrl)

        // Rejects non-LAN control URLs
        val externalXml = xml.replace("/upnp/control/AVTransport1", "http://8.8.8.8/evil")
        assertNull(DlnaCastManager.parseDeviceDescriptionXml("http://192.168.1.25:9197/dmr", externalXml))
    }

    @Test
    fun `formatDlnaRelTime formats HHMMSS cleanly`() {
        assertEquals("00:00:00", DlnaCastManager.formatDlnaRelTime(-500))
        assertEquals("00:01:05", DlnaCastManager.formatDlnaRelTime(65_000L))
        assertEquals("01:02:03", DlnaCastManager.formatDlnaRelTime(((3600L + 120L + 3L) * 1000L)))
    }

    @Test
    fun `parseByteRange handles standard suffix and open ranges`() {
        assertEquals(CastByteRange(0, 99), LocalLanMediaServer.parseByteRange("bytes=0-99", 500))
        assertEquals(CastByteRange(100, 499), LocalLanMediaServer.parseByteRange("bytes=100-", 500))
        assertEquals(CastByteRange(450, 499), LocalLanMediaServer.parseByteRange("bytes=-50", 500))
        assertEquals(CastByteRange(0, 499), LocalLanMediaServer.parseByteRange("bytes=0-9999", 500))
        assertNull(LocalLanMediaServer.parseByteRange("bytes=600-700", 500))
        assertNull(LocalLanMediaServer.parseByteRange("items=0-5", 500))
    }
}

package com.ricebaby.video.player.cast

import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DlnaProtocolTest {
    private val location = "http://192.168.50.20:8000/description/device.xml".toHttpUrl()

    @Test fun addressesAreLiteralPrivateHostsOnTheSameNetwork() {
        val net = LanSubnet(InetAddress.getByName("192.168.50.31") as Inet4Address, 24)
        assertNotNull(net.peer("192.168.50.20"))
        for (value in listOf("192.168.50.0", "192.168.50.255", "192.168.51.20", "192.168.50.020",
                "127.0.0.1", "example.com", "224.0.0.1", "0.0.0.0", "::1", "192.168.50.256")) {
            assertNull(value, net.peer(value))
        }
    }

    @Test fun ssdpBindsLocationToTheRespondingDevice() {
        fun parse(url: String) = ssdpLocation("HTTP/1.1 200 OK\r\nLoCaTioN: $url\r\n\r\n", location.host)
        assertEquals(location, parse(location.toString()))
        assertNull(parse("http://192.168.50.33/device.xml"))
        assertNull(parse("http://example.com/device.xml"))
        assertNull(parse("http://u:p@192.168.50.20/device.xml"))
        val packet = ssdpMessage(RENDERER_TYPE, "239.255.255.250").decodeToString()
        assertTrue(packet.startsWith("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\n"))
        assertTrue(packet.endsWith("ST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n"))
    }

    private fun description(path: String, extra: String = "") = """
        <root xmlns="urn:schemas-upnp-org:device-1-0">$extra<device>
        <deviceType>urn:schemas-upnp-org:device:MediaServer:1</deviceType>
        <deviceList><device><friendlyName>TV &amp; Box</friendlyName>
        <deviceType>urn:schemas-upnp-org:device:MediaRenderer:1</deviceType>
        <serviceList><service><serviceType>urn:schemas-upnp-org:service:AVTransport:2</serviceType>
        <controlURL>$path</controlURL></service></serviceList></device></deviceList>
        </device></root>
    """.trimIndent()

    @Test fun rendererResolvesRelativeUrlsAndRestrictsTheControlHost() {
        val device = parseRenderer(description("av/control"), location, 9)!!
        assertEquals("TV & Box", device.name)
        assertEquals("${AV_TRANSPORT}2", device.service)
        assertEquals("http://192.168.50.20:8000/description/av/control", device.control.toString())
        val base = "<URLBase>http://192.168.50.20:8001/base/</URLBase>"
        assertEquals(8001, parseRenderer(description("control", base), location, 9)!!.control.port)
        assertNull(parseRenderer(description("http://192.168.50.21/other"), location, 9))
        assertNull(parseRenderer(description("//example.org/remote"), location, 9))
        assertNull(parseRenderer(description("/control", "<URLBase>http://example.org</URLBase>"), location, 9))
        assertThrows(IOException::class.java) { parseRenderer("<!DOCTYPE root>" + description("/av"), location, 9) }
    }

    @Test fun uriAndMetadataAreEscapedIndependently() {
        val uri = "https://video.example/proxy?url=one%2Ftwo&ep=2"
        val media = CastMedia(1, "海 & <星>", uri, "application/x-mpegURL", 0, 0)
        val cmd = setMedia(media)
        assertEquals(uri, cmd.args["CurrentURI"])
        assertTrue(cmd.args.getValue("CurrentURIMetaData").contains("海 &amp; &lt;星&gt;"))
        val soap = cmd.xml("${AV_TRANSPORT}1")
        assertTrue(soap.contains("application/vnd.apple.mpegurl"))
        assertTrue(soap.contains("one%2Ftwo&amp;ep=2"))
        assertTrue(soap.contains("one%2Ftwo&amp;amp;ep=2"))
        assertFalse(soap.contains("<星>"))
        assertEquals("", setMedia(media, metadata = false).args["CurrentURIMetaData"])
        assertThrows(IOException::class.java) { setMedia(media.copy(uri = "https://user:pass@example.org/movie")) }
        assertThrows(IOException::class.java) { setMedia(media.copy(uri = "file:///data/local")) }
    }

    @Test fun timeAndFaultResponsesHandleUpnpConventions() {
        assertEquals("101:01:05", dlnaTime(363_665_700))
        assertEquals(363_665_000L, parseTime("101:01:05.95"))
        assertNull(parseTime("NOT_IMPLEMENTED"))
        assertNull(parseTime("00:68:24"))
        assertEquals("REL_TIME", seek(4_000).args["Unit"])
        fun envelope(body: String) = """<s:Envelope xmlns:s="urn:test"><s:Body>$body</s:Body></s:Envelope>"""
        val xml = envelope("""<u:GetPositionInfoResponse xmlns:u="urn:av"><RelTime>00:03:00</RelTime></u:GetPositionInfoResponse>""")
        assertEquals("00:03:00", parseReply(xml, Action.GetPositionInfo)["RelTime"])
        val failed = envelope("<s:Fault><detail><UPnPError><errorCode>714</errorCode></UPnPError></detail></s:Fault>")
        assertEquals(714, assertThrows(DlnaFault::class.java) { parseReply(failed, Action.Play) }.code)
        assertThrows(IOException::class.java) { parseReply(xml, Action.Play) }
    }

    @Test fun httpSupportsFixedAndChunkedRepliesWithinTheSizeLimit() {
        fun read(text: String) = readResponse(Buffer().writeUtf8(text)).xml
        assertEquals("abcd", read("HTTP/1.0 200 OK\r\nContent-Length: 4\r\n\r\nabcd"))
        assertEquals("hello", read("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n2\r\nhe\r\n3;x=1\r\nllo\r\n0\r\n\r\n"))
        assertEquals("bye", read("HTTP/1.1 200 OK\r\n\r\nbye"))
        assertThrows(IOException::class.java) { read("HTTP/1.1 302 Redirect\r\nLocation: /elsewhere\r\n\r\n") }
        assertThrows(IOException::class.java) { read("HTTP/1.1 200 OK\r\nContent-Length: 800000\r\n\r\n") }
        assertThrows(IOException::class.java) { read("HTTP/1.1 200 OK\r\nContent-Length: 5\r\n\r\nabc") }
    }
}

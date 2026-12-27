package com.ricebaby.video.player.cast

import java.io.IOException
import java.io.StringReader
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.w3c.dom.Element
import org.xml.sax.InputSource
import org.xml.sax.SAXException

internal data class Renderer(
    val name: String,
    val control: HttpUrl,
    val service: String,
    val network: Long,
)

internal data class CastMedia(
    val token: Long,
    val title: String,
    val uri: String,
    val mime: String?,
    val positionMs: Long,
    val durationMs: Long,
)

internal class DlnaFault(val code: Int) : IOException("AVTransport $code")

internal enum class Action {
    SetAVTransportURI, Play, Pause, Stop, Seek, GetTransportInfo, GetPositionInfo,
}

internal data class Command(val action: Action, val args: Map<String, String> = emptyMap()) {
    fun xml(service: String): String = buildString {
        append("""<?xml version="1.0" encoding="utf-8"?>""")
        append("""<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">""")
        append("""<s:Body><u:$action xmlns:u="$service"><InstanceID>0</InstanceID>""")
        for ((name, value) in args) append("<$name>${escapeXml(value)}</$name>")
        append("</u:$action></s:Body></s:Envelope>")
    }
}

internal val play = Command(Action.Play, mapOf("Speed" to "1"))

internal fun seek(ms: Long) = Command(
    Action.Seek,
    mapOf("Unit" to "REL_TIME", "Target" to dlnaTime(ms)),
)

internal fun setMedia(media: CastMedia, metadata: Boolean = true): Command {
    val url = media.uri.toHttpUrlOrNull() ?: throw IOException("Invalid stream")
    if (url.username.isNotEmpty() || url.password.isNotEmpty()) throw IOException("Private stream")
    val mime = when (media.mime?.lowercase(Locale.ROOT)) {
        "application/x-mpegurl", "application/vnd.apple.mpegurl" -> "application/vnd.apple.mpegurl"
        "application/dash+xml" -> "application/dash+xml"
        else -> "video/mp4"
    }
    // DIDL 文档是 SOAP 参数的文本。先转义媒体字段，再由 Command 对整个参数转义。
    val didl = if (!metadata) "" else buildString {
        append("""<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/">""")
        append("""<item id="0" parentID="-1" restricted="1"><dc:title>${escapeXml(media.title)}</dc:title>""")
        append("<upnp:class>object.item.videoItem</upnp:class>")
        append("""<res protocolInfo="http-get:*:$mime:*">${escapeXml(media.uri)}</res></item></DIDL-Lite>""")
    }
    return Command(Action.SetAVTransportURI, mapOf("CurrentURI" to media.uri, "CurrentURIMetaData" to didl))
}

private fun escapeXml(text: String): String = buildString {
    for (c in text) when (c) {
        '&' -> append("&amp;")
        '<' -> append("&lt;")
        '>' -> append("&gt;")
        '"' -> append("&quot;")
        '\'' -> append("&apos;")
        else -> if (c >= ' ' || c == '\n' || c == '\t' || c == '\r') append(c)
    }
}

internal fun dlnaTime(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return String.format(Locale.ROOT, "%02d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
}

internal fun parseTime(value: String?): Long? {
    val parts = value?.trim()?.substringBefore('.')?.split(':') ?: return null
    if (parts.size != 3) return null
    val h = parts[0].toIntOrNull()?.takeIf { it >= 0 } ?: return null
    val m = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
    val s = parts[2].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
    return ((h * 60L + m) * 60 + s) * 1000
}

internal const val RENDERER_TYPE = "urn:schemas-upnp-org:device:MediaRenderer:"
internal const val AV_TRANSPORT = "urn:schemas-upnp-org:service:AVTransport:"

internal fun ssdpMessage(target: String, host: String): ByteArray = (
    "M-SEARCH * HTTP/1.1\r\nHOST: $host:1900\r\nMAN: \"ssdp:discover\"\r\n" +
        "MX: 2\r\nST: ${target}1\r\n\r\n"
    ).toByteArray(Charsets.US_ASCII)

internal fun ssdpLocation(response: String, sender: String): HttpUrl? {
    val lines = response.lineSequence()
    if (!lines.first().trim().startsWith("HTTP/1.1 200", ignoreCase = true)) return null
    val url = lines.drop(1).firstOrNull { it.substringBefore(':').trim().equals("location", true) }
        ?.substringAfter(':')?.trim()?.toHttpUrlOrNull() ?: return null
    return url.takeIf { it.isDeviceUrl(sender) }
}

private fun HttpUrl.isDeviceUrl(sender: String) =
    scheme == "http" && host == sender && username.isEmpty() && password.isEmpty() && fragment == null

internal fun parseRenderer(xml: String, location: HttpUrl, network: Long): Renderer? {
    val root = readXml(xml)
    val base = root.child("URLBase")?.textContent?.trim()?.takeIf(String::isNotBlank)?.let {
        it.toHttpUrlOrNull()?.takeIf { url -> url.isDeviceUrl(location.host) } ?: return null
    } ?: location
    val devices = root.getElementsByTagNameNS("*", "device")
    for (index in 0 until devices.length) {
        val node = devices.item(index) as? Element ?: continue
        val type = node.child("deviceType")?.textContent?.trim() ?: continue
        if (!type.startsWith(RENDERER_TYPE)) continue
        val name = node.child("friendlyName")?.textContent?.trim()?.take(80)?.ifBlank { null } ?: "DLNA 设备"
        val services = node.child("serviceList") ?: continue
        for (service in services.children("service")) {
            val id = service.child("serviceType")?.textContent?.trim() ?: continue
            if (!id.startsWith(AV_TRANSPORT) || id.removePrefix(AV_TRANSPORT).toIntOrNull() !in 1..99) continue
            val path = service.child("controlURL")?.textContent?.trim()?.takeIf(String::isNotBlank) ?: continue
            val control = base.resolve(path)?.takeIf { it.isDeviceUrl(location.host) } ?: continue
            return Renderer(name, control, id, network)
        }
    }
    return null
}

internal fun parseReply(xml: String, action: Action): Map<String, String> {
    val root = readXml(xml)
    val body = root.child("Body") ?: throw IOException("Missing SOAP body")
    val fault = body.child("Fault")
    if (fault != null) {
        val code = fault.getElementsByTagNameNS("*", "errorCode").item(0)?.textContent?.trim()?.toIntOrNull()
        throw DlnaFault(code ?: 0)
    }
    val response = body.child("${action}Response") ?: throw IOException("Missing action response")
    return response.children().associate { it.localName to it.textContent.trim() }
}

private fun Element.children(tag: String? = null) = sequence {
    var next = firstChild
    while (next != null) {
        val item = next
        if (item is Element && (tag == null || item.localName == tag)) yield(item)
        next = item.nextSibling
    }
}

private fun Element.child(tag: String) = children(tag).firstOrNull()

private fun readXml(xml: String): Element {
    // 设备声明来自不受信任的局域网。拒绝 DTD 和外部实体，不解析额外资源。
    if (xml.contains("<!DOCTYPE", true) || xml.contains("<!ENTITY", true)) throw IOException("Unsafe XML")
    val parser = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        isExpandEntityReferences = false
    }.newDocumentBuilder()
    parser.setEntityResolver { _, _ -> throw SAXException("External references disabled") }
    return try {
        parser.parse(InputSource(StringReader(xml.removePrefix("\uFEFF")))).documentElement
    } catch (e: SAXException) {
        throw IOException("Invalid UPnP response", e)
    }
}

package com.ricebaby.video.player.cast

import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.HttpUrl
import okio.Buffer
import okio.BufferedSource
import okio.buffer
import okio.sink
import okio.source

/** 只接受本地网段内的 IPv4 字面地址。不解析主机名，也不跟随设备的重定向。 */
internal data class LanSubnet(val local: Inet4Address, val prefix: Int) {
    fun peer(host: String): Inet4Address? {
        if (prefix !in 1..32) return null
        val fields = host.split('.')
        if (fields.size != 4) return null
        val bytes = ByteArray(4)
        for ((index, field) in fields.withIndex()) {
            val octet = field.toIntOrNull()?.takeIf { it in 0..255 && it.toString() == field } ?: return null
            bytes[index] = octet.toByte()
        }
        val ip = InetAddress.getByAddress(bytes) as? Inet4Address ?: return null
        if (!ip.isSiteLocalAddress && !ip.isLinkLocalAddress) return null
        val mask = -1 shl (32 - prefix)
        val target = bytes.asBits()
        if ((target and mask) != (local.address.asBits() and mask)) return null
        if (prefix < 31 && (target and mask.inv() == 0 || target or mask == -1)) return null
        return ip
    }
}

private fun ByteArray.asBits() = fold(0) { acc, byte -> (acc shl 8) or (byte.toInt() and 255) }

internal data class DeviceResponse(val status: Int, val xml: String)

private const val MAX_XML = 256L * 1024
private const val MAX_HEADERS = 16L * 1024

/**
 * DLNA 的设备描述和设备控制是局域网 HTTP/1.1。仅在选定的本地 Network 上使用短连接，
 * 不放宽应用的网络安全配置，不复用带站点授权信息的 OkHttp 客户端。
 */
internal suspend fun deviceRequest(
    socket: Socket,
    peer: Inet4Address,
    url: HttpUrl,
    renderer: Renderer? = null,
    command: Command? = null,
): DeviceResponse = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { runCatching { socket.close() } }
    continuation.resumeWith(runCatching {
        socket.use {
            require(url.host == peer.hostAddress && url.scheme == "http")
            val path = url.encodedPath + (url.encodedQuery?.let { query -> "?$query" } ?: "")
            val body = command?.xml(requireNotNull(renderer).service)?.toByteArray()
            socket.soTimeout = 2800
            socket.connect(InetSocketAddress(peer, url.port), 1800)
            val request = buildString {
                append(if (body == null) "GET" else "POST")
                append(" $path HTTP/1.1\r\nHost: ${url.host}:${url.port}\r\n")
                append("Connection: close\r\nAccept-Encoding: identity\r\n")
                if (body != null) {
                    append("Content-Type: text/xml; charset=\"utf-8\"\r\n")
                    append("SOAPAction: \"${renderer.service}#${command.action}\"\r\n")
                    append("Content-Length: ${body.size}\r\n")
                }
                append("\r\n")
            }
            val sink = socket.sink().buffer()
            sink.writeUtf8(request)
            if (body != null) sink.write(body)
            sink.flush()
            readResponse(socket.source().buffer())
        }
    })
}

internal fun readResponse(source: BufferedSource): DeviceResponse {
    val status = source.readUtf8LineStrict(1024).substringAfter("HTTP/1.", "")
        .substringAfter(' ', "").trim().substringBefore(' ').toIntOrNull()
        ?: throw IOException("Invalid HTTP status")
    if (status !in 200..299 && status != 500) throw IOException("Renderer HTTP $status")
    var remaining = MAX_HEADERS
    var length: Long? = null
    var chunked = false
    while (true) {
        val line = source.readUtf8LineStrict(remaining)
        if (line.isEmpty()) break
        remaining -= line.length + 2L
        if (remaining <= 0) throw IOException("Device headers too large")
        val value = line.substringAfter(':').trim()
        when (line.substringBefore(':').trim().lowercase()) {
            "content-length" -> length = value.toLongOrNull()?.takeIf { it in 0..MAX_XML }
                ?: throw IOException("Invalid document size")
            "transfer-encoding" -> {
                if (!value.equals("chunked", true)) throw IOException("Unsupported transfer encoding")
                chunked = true
            }
        }
    }
    val data = Buffer()
    when {
        chunked -> {
            var chunks = 0
            while (true) {
                val size = source.readUtf8LineStrict(256).substringBefore(';').trim().toLongOrNull(16)
                    ?: throw IOException("Invalid chunk")
                if (size == 0L) break
                if (++chunks > 4096 || size !in 1..(MAX_XML - data.size)) throw IOException("Oversized response")
                source.readFully(data, size)
                if (source.readUtf8LineStrict(1).isNotEmpty()) throw IOException("Invalid chunk boundary")
            }
        }
        length != null -> source.readFully(data, length)
        else -> while (source.read(data, MAX_XML + 1 - data.size) != -1L) {
            if (data.size > MAX_XML) throw IOException("Oversized response")
        }
    }
    return DeviceResponse(status, data.readUtf8())
}

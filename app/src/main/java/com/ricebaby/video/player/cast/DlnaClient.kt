package com.ricebaby.video.player.cast

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal class NoLan : IOException()
internal class InvalidDeviceAddress : IOException()

internal fun interface Transport {
    suspend fun send(device: Renderer, command: Command): Map<String, String>
}

class DlnaClient @Inject constructor(@ApplicationContext context: Context) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private data class Link(val network: Network, val subnet: LanSubnet)

    private fun link(): Link {
        val manager = connectivity ?: throw NoLan()
        val network = manager.activeNetwork ?: throw NoLan()
        val caps = manager.getNetworkCapabilities(network) ?: throw NoLan()
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
            !(caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
        ) throw NoLan()
        val address = manager.getLinkProperties(network)?.linkAddresses?.firstOrNull {
            it.address is Inet4Address && (it.address.isSiteLocalAddress || it.address.isLinkLocalAddress)
        } ?: throw NoLan()
        return Link(network, LanSubnet(address.address as Inet4Address, address.prefixLength))
    }

    /** 只在选择面板打开时探测。M-SEARCH 的响应是单播，不需要长时间监听组播。 */
    internal fun discover(manual: String = ""): Flow<Renderer> = channelFlow {
        val lan = link()
        val entered = manual.trim()
        val visited = mutableSetOf<HttpUrl>()
        val slots = Semaphore(4)
        fun describe(url: HttpUrl) {
            if (visited.size >= 16 || !visited.add(url)) return
            launch {
                val device = slots.withPermit {
                    try {
                        val response = request(lan, url)
                        if (response.status in 200..299) parseRenderer(response.xml, url, lan.network.networkHandle)
                        else null
                    } catch (_: IOException) {
                        null // 一台设备未响应不能影响其他电视
                    }
                }
                if (device != null) send(device)
            }
        }

        // 部分路由器不转发组播。指定 IP 时单播查询，给出设备描述地址时直接读取。
        if (entered.contains(':') || entered.contains('/')) {
            val url = (if ("://" in entered) entered else "http://$entered").toHttpUrlOrNull()
                ?: throw InvalidDeviceAddress()
            if (url.scheme != "http" || url.username.isNotEmpty() || url.password.isNotEmpty() ||
                url.fragment != null || lan.subnet.peer(url.host) == null
            ) throw InvalidDeviceAddress()
            describe(url)
            return@channelFlow
        }
        val target = if (entered.isEmpty()) InetAddress.getByName("239.255.255.250")
        else lan.subnet.peer(entered) ?: throw InvalidDeviceAddress()
        MulticastSocket(0).use { socket ->
            lan.network.bindSocket(socket)
            socket.networkInterface = NetworkInterface.getByInetAddress(lan.subnet.local) ?: throw NoLan()
            socket.timeToLive = 2
            socket.soTimeout = 220
            val start = System.nanoTime()
            val buffer = ByteArray(8192)
            var round = 0
            while (visited.size < 16) {
                ensureActive()
                val elapsed = (System.nanoTime() - start) / 1_000_000
                if (elapsed >= 3400) break
                if (round == 0 || (round == 1 && elapsed >= 950)) {
                    for (type in listOf(RENDERER_TYPE, AV_TRANSPORT)) {
                        val bytes = ssdpMessage(type, target.hostAddress ?: throw NoLan())
                        socket.send(DatagramPacket(bytes, bytes.size, target, 1900))
                    }
                    round++
                }
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (_: SocketTimeoutException) {
                    continue
                }
                val ip = packet.address.hostAddress ?: continue
                if (lan.subnet.peer(ip) == null || (entered.isNotEmpty() && ip != entered)) continue
                val text = String(buffer, 0, packet.length, Charsets.ISO_8859_1)
                ssdpLocation(text, ip)?.let(::describe)
            }
        }
    }.flowOn(Dispatchers.IO)

    internal val transport = Transport { device, command ->
        withContext(Dispatchers.IO) {
            val lan = link()
            if (device.network != lan.network.networkHandle) throw NoLan()
            val reply = request(lan, device.control, device, command)
            if (reply.xml.isBlank() && reply.status in 200..299 &&
                command.action !in setOf(Action.GetPositionInfo, Action.GetTransportInfo)
            ) emptyMap() else {
                val fields = parseReply(reply.xml, command.action)
                if (reply.status !in 200..299) throw IOException("Device error")
                fields
            }
        }
    }

    private suspend fun request(
        link: Link,
        url: HttpUrl,
        device: Renderer? = null,
        command: Command? = null,
    ): DeviceResponse {
        val peer = link.subnet.peer(url.host) ?: throw InvalidDeviceAddress()
        return withTimeoutOrNull(4200) {
            deviceRequest(link.network.socketFactory.createSocket(), peer, url, device, command)
        } ?: throw SocketTimeoutException()
    }
}

package com.gaorfan.gplayerpromax

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.util.UUID

internal data class PcConnection(val id: String, val name: String, val url: String)

internal object PcLanDiscovery {
    private const val PORT = 8787
    private const val RECEIVE_WINDOW_MS = 1200L
    private val uuidPattern = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")

    data class Reply(val id: String, val url: String)

    @Suppress("DEPRECATION")
    fun find(context: Context): List<Reply> {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val network = manager.allNetworks.firstOrNull {
            manager.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        } ?: manager.allNetworks.firstOrNull {
            manager.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        } ?: return emptyList()

        val link = manager.getLinkProperties(network) ?: return emptyList()
        val broadcasts = link.linkAddresses.mapNotNull { address ->
            if (address.address !is Inet4Address || address.prefixLength !in 1..30) {
                return@mapNotNull null
            }
            val ipv4 = ByteBuffer.wrap(address.address.address).int
            val hostMask = -1 ushr address.prefixLength
            InetAddress.getByAddress(ByteBuffer.allocate(4).putInt(ipv4 or hostMask).array())
        }.toMutableSet()
        if (broadcasts.isEmpty()) return emptyList()
        broadcasts += InetAddress.getByName("255.255.255.255")

        val nonce = UUID.randomUUID().toString().replace("-", "")
        val probe = "GPLAYER_DISCOVER_V1 $nonce".toByteArray(Charsets.US_ASCII)
        val replies = linkedSetOf<Reply>()
        DatagramSocket().use { socket ->
            network.bindSocket(socket)
            socket.broadcast = true
            fun sendProbe() {
                for (address in broadcasts) {
                    try {
                        socket.send(DatagramPacket(probe, probe.size, address, PORT))
                    } catch (_: IOException) {
                        // Some Android networks accept only the subnet broadcast.
                    }
                }
            }

            val started = SystemClock.elapsedRealtime()
            val deadline = started + RECEIVE_WINDOW_MS
            sendProbe()
            var sentAgain = false
            val buffer = ByteArray(128)
            while (!Thread.currentThread().isInterrupted) {
                val now = SystemClock.elapsedRealtime()
                if (now >= deadline) break
                if (!sentAgain && now >= started + 400) {
                    sendProbe()
                    sentAgain = true
                }
                socket.soTimeout = (deadline - now).coerceIn(1L, 200L).toInt()
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (_: SocketTimeoutException) {
                    continue
                }
                if (packet.port != PORT || packet.address !is Inet4Address) continue
                val prefix = "GPLAYER_PC_V1 $nonce "
                val answer = String(packet.data, packet.offset, packet.length, Charsets.US_ASCII)
                if (!answer.startsWith(prefix)) continue
                val id = answer.substring(prefix.length)
                if (uuidPattern.matches(id)) {
                    replies += Reply(id, "http://${packet.address.hostAddress}:$PORT/")
                    if (replies.size >= 12) break
                }
            }
        }
        return replies.toList()
    }
}

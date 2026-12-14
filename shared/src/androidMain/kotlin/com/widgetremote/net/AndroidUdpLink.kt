package com.widgetremote.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer

/** [UdpLink] on a DatagramSocket bound to [listenPort]. Holds a multicast lock while open, so broadcast replies arrive. */
class AndroidUdpLink(context: Context, private val listenPort: Int) : UdpLink {
    private val app = context.applicationContext
    private val _incoming = MutableSharedFlow<Datagram>(extraBufferCapacity = 64)
    override val incoming: SharedFlow<Datagram> = _incoming.asSharedFlow()

    @Volatile private var socket: DatagramSocket? = null
    private var lock: WifiManager.MulticastLock? = null

    @Synchronized override fun open(): Boolean {
        if (socket != null) return true
        val s = runCatching {
            DatagramSocket(null).apply { reuseAddress = true; broadcast = true; bind(InetSocketAddress(listenPort)) }
        }.getOrElse { Log.w(TAG, "bind $listenPort failed: $it"); return false }
        socket = s
        lock = app.getSystemService(WifiManager::class.java)?.createMulticastLock("widgetremote")?.apply {
            setReferenceCounted(false); runCatching { acquire() }
        }
        Thread({
            val buf = ByteArray(16 * 1024)
            while (!s.isClosed) {
                val packet = DatagramPacket(buf, buf.size)
                try { s.receive(packet) } catch (e: Exception) { break }
                val ip = packet.address?.hostAddress ?: continue
                _incoming.tryEmit(Datagram(ip, String(packet.data, 0, packet.length, Charsets.UTF_8)))
            }
        }, "udp-$listenPort").apply { isDaemon = true; start() }
        return true
    }

    @Synchronized override fun close() {
        socket?.close(); socket = null
        lock?.let { runCatching { it.release() } }; lock = null
    }

    override suspend fun send(ip: String, text: String) = withContext(Dispatchers.IO) {
        val s = socket
        if (s == null) UdpOnce.send(ip, listenPort, text)
        else runCatching { s.send(packet(ip, listenPort, text)) }.onFailure { Log.w(TAG, "send to $ip failed: $it") }
        Unit
    }

    companion object {
        private const val TAG = "WidgetRemote"

        internal fun packet(ip: String, port: Int, text: String): DatagramPacket {
            val bytes = text.toByteArray(Charsets.UTF_8)
            return DatagramPacket(bytes, bytes.size, InetAddress.getByName(ip), port)
        }

        /** Where a scan goes: each Wi‑Fi subnet's broadcast address, then 255.255.255.255. */
        fun broadcastAddresses(context: Context): List<String> {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            val subnets = runCatching {
                cm.getLinkProperties(cm.activeNetwork)?.linkAddresses.orEmpty().mapNotNull { la ->
                    val a = la.address as? Inet4Address ?: return@mapNotNull null
                    val ip = ByteBuffer.wrap(a.address).int
                    val mask = if (la.prefixLength == 0) 0 else -1 shl (32 - la.prefixLength)
                    InetAddress.getByAddress(ByteBuffer.allocate(4).putInt(ip or mask.inv()).array()).hostAddress
                }
            }.getOrDefault(emptyList())
            return (subnets + "255.255.255.255").distinct()
        }
    }
}

/** One packet from a throwaway socket: what the widget uses, so it never needs the listen port or the app. */
object UdpOnce {
    fun send(ip: String, port: Int, text: String): Boolean = runCatching {
        DatagramSocket().use { it.send(AndroidUdpLink.packet(ip, port, text)) }
    }.onFailure { Log.w("WidgetRemote", "send to $ip failed: $it") }.isSuccess
}

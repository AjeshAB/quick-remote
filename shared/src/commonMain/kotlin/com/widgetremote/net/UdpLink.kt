package com.widgetremote.net

import kotlinx.coroutines.flow.SharedFlow

/** One packet from the network. */
data class Datagram(val ip: String, val text: String)

/** A UDP socket bound to the protocol's listen port, since the box replies to that port. */
interface UdpLink {
    /** Every packet that arrives while the link is open. */
    val incoming: SharedFlow<Datagram>

    /** Binds the listen port. False when another app holds it. */
    fun open(): Boolean

    fun close()

    /** Sends one packet. Works even when [open] failed: it then goes from a throwaway socket. */
    suspend fun send(ip: String, text: String)
}

/** A dotted IPv4 address such as 192.168.1.54. */
fun isIpv4(text: String): Boolean {
    val parts = text.trim().split('.')
    return parts.size == 4 && parts.all { p -> p.isNotEmpty() && p.length <= 3 && p.all(Char::isDigit) && p.toInt() <= 255 }
}

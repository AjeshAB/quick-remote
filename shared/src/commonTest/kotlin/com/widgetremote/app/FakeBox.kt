package com.widgetremote.app

import com.widgetremote.net.Datagram
import com.widgetremote.net.UdpLink
import com.widgetremote.store.BoxStore
import com.widgetremote.store.SavedBox
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/** A Jio box at [ip] on a fake Wi‑Fi: answers the way JioMrServer does. */
class FakeBox(var ip: String = "192.168.1.54", val serial: String = "RFLSBF980777", val code: String = "0427") : UdpLink {
    private val flow = MutableSharedFlow<Datagram>(extraBufferCapacity = 64)
    override val incoming: SharedFlow<Datagram> = flow
    val sent = mutableListOf<Pair<String, String>>()
    var on = true
    var refuse = false
    var portFree = true
    var open = false

    override fun open() = portFree.also { open = it }
    override fun close() { open = false }

    override suspend fun send(ip: String, text: String) {
        sent += ip to text
        if (!on) return
        val forUs = ip == this.ip || ip.endsWith(".255")
        if (!forUs) return
        val reply = when {
            text == "STBDETAILS" -> "STBAppDetail:AllApps :[]"
            text.startsWith("CONNECT:") -> "PAIR:$serial:$code"
            text.startsWith("PAIRCODE:") -> if (refuse || !text.endsWith(":$code")) "mismatch:1:false" else "CONNECTED:$serial:$code\u0000"
            text.startsWith("GETSTBONOFFSTATUS:") -> if (text.endsWith(":$code")) "$serial:" else null
            else -> null
        } ?: return
        flow.emit(Datagram(this.ip, reply))
    }
}

class MemoryStore(var box: SavedBox? = null) : BoxStore {
    override fun load() = box
    override fun save(box: SavedBox) { this.box = box }
    override fun clear() { box = null }
    override val clientName = "WidgetRemote-test"
}

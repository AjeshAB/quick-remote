package com.widgetremote.app

import com.widgetremote.remote.atv.AtvLink
import com.widgetremote.remote.atv.AtvMessages
import com.widgetremote.remote.atv.AtvTransport
import com.widgetremote.remote.atv.FakeTv
import com.widgetremote.remote.atv.FakeTv.Companion.pairingReply
import com.widgetremote.remote.atv.ProtoWriter
import com.widgetremote.remote.atv.RsaPublicKey
import com.widgetremote.remote.atv.TvAddress
import com.widgetremote.remote.atv.parseProto
import com.widgetremote.util.hexToBytes

/** Dining room TV on a fake Wi‑Fi: pairs with code 60F028, and on 6466 makes us active and reports volume 13. */
class FakeAtvTransport(var host: String = "192.168.1.33") : AtvTransport {
    override val clientKey = RsaPublicKey(hexToBytes(FakeTv.CLIENT_N), hexToBytes("010001"))
    override val clientName = "Phone"
    var on = true
    val controls = mutableListOf<FakeTv>()

    override suspend fun discover() = if (on) listOf(TvAddress("Dining room TV", host, AtvMessages.REMOTE_PORT)) else emptyList()

    override suspend fun open(host: String, port: Int, pin: String?, timeoutMs: Int): AtvLink? {
        if (!on || host != this.host) return null
        if (pin != null && pin != "FEEDFACE") return null
        return if (port == AtvMessages.PAIRING_PORT) pairingTv() else controlTv()
    }

    /** Keys the TV got, as Android key codes. */
    fun keys(): List<Int> = controls.flatMap { it.sent }.map(::parseProto).filter { it.has(10) }.map { it.message(10)!!.int(1) }

    private fun pairingTv() = FakeTv(replies = { msg ->
        val m = parseProto(msg)
        listOf(
            when {
                m.has(10) -> pairingReply(AtvMessages.PAIRING_ACK)
                m.has(20) -> pairingReply(AtvMessages.OPTIONS)
                m.has(30) -> pairingReply(AtvMessages.CONFIGURATION_ACK)
                else -> pairingReply(AtvMessages.SECRET_ACK)
            },
        )
    })

    private fun controlTv() = FakeTv().apply {
        push(ProtoWriter().message(1) { varint(1, 639) }.build())
        push(ProtoWriter().message(2) { varint(1, 639) }.build())
        push(ProtoWriter().message(50) { varint(6, 100); varint(7, 13); varint(8, 0) }.build())
        controls += this
    }
}

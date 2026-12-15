package com.widgetremote.remote.atv

import com.widgetremote.remote.RemoteKey
import com.widgetremote.remote.atv.AtvMessages.Event
import com.widgetremote.util.toHex
import kotlin.test.Test
import kotlin.test.assertEquals

/** Bytes and events as seen with a real TV in the Phase A spike. */
class AtvMessagesTest {
    @Test fun shortKeyPressIsWhatTheTvAccepted() = assertEquals("52040816100" + "3", AtvMessages.key(RemoteKey.RIGHT).toHex())

    @Test fun pairingRequestCarriesVersionAndStatus() {
        val m = parseProto(AtvMessages.pairingRequest("com.widgetremote", "Phone"))
        assertEquals(2, m.int(1))
        assertEquals(200, m.int(2))
        assertEquals("Phone", m.message(10)!!.string(2))
    }

    @Test fun volumeFromTheTv() {
        val msg = ProtoWriter().message(50) {
            varint(1, 2); varint(2, 2); string(3, "Smart TV"); varint(4, 2); varint(5, 0); varint(6, 100); varint(7, 13); varint(8, 0)
        }.build()
        assertEquals(Event.Volume(level = 13, max = 100, muted = false), AtvMessages.parseRemote(msg))
    }

    @Test fun powerPingConfigureAndApp() {
        assertEquals(Event.Power(true), AtvMessages.parseRemote(ProtoWriter().message(40) { varint(1, 1) }.build()))
        assertEquals(Event.Ping(1), AtvMessages.parseRemote(ProtoWriter().message(8) { varint(1, 1) }.build()))
        assertEquals(Event.Configure(639), AtvMessages.parseRemote(ProtoWriter().message(1) { varint(1, 639) }.build()))
        val ime = ProtoWriter().bytes(20, byteArrayOf(0x0A) + "b\u0011com.gathin.tvhome".encodeToByteArray()).build()
        assertEquals(Event.App("com.gathin.tvhome"), AtvMessages.parseRemote(ime))
    }

    @Test fun pongEchoesThePing() = assertEquals(7, parseProto(AtvMessages.pong(7)).message(9)!!.int(1))
}

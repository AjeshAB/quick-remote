package com.widgetremote.remote.atv

import com.widgetremote.util.toHex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ProtoTest {
    @Test fun roundTrip() {
        val bytes = ProtoWriter().varint(1, 300).string(2, "tv").message(3) { varint(1, 7) }.build()
        val m = parseProto(bytes)
        assertEquals(300, m.int(1))
        assertEquals("tv", m.string(2))
        assertEquals(7, m.message(3)!!.int(1))
    }

    @Test fun framesSplitAcrossReads() {
        val big = ByteArray(200) { it.toByte() }
        val wire = frame(byteArrayOf(1, 2, 3)) + frame(big)
        val reader = FrameReader()
        reader.feed(wire.copyOfRange(0, 2))
        assertNull(reader.next())
        reader.feed(wire.copyOfRange(2, 10))
        assertEquals("010203", reader.next()!!.toHex())
        assertNull(reader.next()) // the 200-byte message isn't all here yet (length is a 2-byte varint)
        reader.feed(wire.copyOfRange(10, wire.size))
        assertEquals(200, reader.next()!!.size)
        assertNull(reader.next())
    }
}

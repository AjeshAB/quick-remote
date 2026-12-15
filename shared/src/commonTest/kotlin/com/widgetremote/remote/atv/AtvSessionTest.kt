package com.widgetremote.remote.atv

import com.widgetremote.remote.RemoteKey
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AtvSessionTest {
    @Test fun handshakePingsKeysAndState() = runTest {
        val tv = FakeTv()
        val session = AtvSession(tv)
        val run = launch { runCatching { session.run() } }

        tv.push(ProtoWriter().message(1) { varint(1, 639) }.build()) // configure
        tv.push(ProtoWriter().message(2) { varint(1, 639) }.build()) // set active
        assertTrue(session.awaitActive())
        session.press(RemoteKey.RIGHT)
        tv.push(ProtoWriter().message(8) { varint(1, 5) }.build()) // ping
        tv.push(ProtoWriter().message(50) { varint(6, 100); varint(7, 13); varint(8, 0) }.build())
        tv.push(ProtoWriter().message(40) { varint(1, 1) }.build())
        advanceUntilIdle()

        val sent = tv.sent.map(::parseProto)
        assertTrue(sent[0].has(1), "answers configure")
        assertEquals(AtvMessages.FEATURES, sent[0].message(1)!!.int(1))
        assertTrue(sent[1].has(2), "answers set active")
        assertEquals(22, sent[2].message(10)!!.int(1))
        assertEquals(5, sent[3].message(9)!!.int(1), "pong echoes the ping")
        val state = session.state.value
        assertEquals(AtvState(active = true, powerOn = true, volume = 13, volumeMax = 100, muted = false), state)

        tv.close()
        run.join()
        assertEquals(false, session.state.value.active)
    }
}

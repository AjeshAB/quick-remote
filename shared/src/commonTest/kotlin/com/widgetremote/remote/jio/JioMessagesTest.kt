package com.widgetremote.remote.jio

import com.widgetremote.remote.RemoteKey
import com.widgetremote.remote.jio.JioMessages.Reply
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class JioMessagesTest {
    @Test fun messagesMatchTheBoxProtocol() {
        assertEquals("STBDETAILS", JioMessages.discover())
        assertEquals("CONNECT:WR-ab12", JioMessages.connect("WR-ab12"))
        assertEquals("PAIRCODE:WR-ab12:0427", JioMessages.pairCode("WR-ab12", "0427"))
        assertEquals("GETSTBONOFFSTATUS:WR-ab12:0427", JioMessages.status("WR-ab12", "0427"))
        assertEquals("KEYCODE:WR-ab12:0427:19", JioMessages.key("WR-ab12", "0427", 19))
        assertEquals("KEYCODE:WR-ab12:0427:26", JioMessages.key("WR-ab12", "0427", RemoteKey.POWER))
        assertEquals("KEYINPUTTEXT::c::0427::hello", JioMessages.text("c", "0427", "hello"))
    }

    @Test fun textCannotBreakTheSeparatorAndASpaceIsSentEmpty() {
        assertEquals("KEYINPUTTEXT::c::1::a:b", JioMessages.text("c", "1", "a::b"))
        assertEquals("KEYINPUTTEXT::c::1::", JioMessages.text("c", "1", " "))
    }

    @Test fun clientNameHasNoSeparatorsOrBoxPrefix() {
        val name = JioMessages.clientName("#a:b c-1")
        assertEquals("WidgetRemote-abc-1", name)
        assertFalse(name.contains(':') || name.startsWith("#"))
    }

    @Test fun repliesAreParsed() {
        assertEquals(Reply.Found, JioMessages.parse("STBAppDetail:AllApps :[{\"raw\":0}]"))
        assertEquals(Reply.Pair("RFLSBFMAV980777", "0427"), JioMessages.parse("PAIR:RFLSBFMAV980777:0427"))
        assertEquals(Reply.Connected("RFLSBFMAV980777", "0427"), JioMessages.parse("CONNECTED:RFLSBFMAV980777:0427\u0000"))
        assertEquals(Reply.Mismatch, JioMessages.parse("mismatch"))
        assertEquals(Reply.Mismatch, JioMessages.parse("mismatch:1:false"))
        assertEquals(Reply.Alive("RFLSBFMAV980777"), JioMessages.parse("RFLSBFMAV980777:"))
        assertNull(JioMessages.parse("STBDETAILS")) // our own broadcast echoes back
        assertNull(JioMessages.parse("PAIR:RFLSBFMAV980777:"))
        assertNull(JioMessages.parse("hello world:"))
    }

    @Test fun remoteButtonsUseAndroidKeyCodes() {
        val expected = mapOf(RemoteKey.UP to 19, RemoteKey.DOWN to 20, RemoteKey.LEFT to 21, RemoteKey.RIGHT to 22,
            RemoteKey.OK to 23, RemoteKey.BACK to 4, RemoteKey.HOME to 3, RemoteKey.VOL_UP to 24,
            RemoteKey.VOL_DOWN to 25, RemoteKey.MUTE to 164, RemoteKey.PLAY_PAUSE to 85, RemoteKey.POWER to 26)
        assertEquals(RemoteKey.entries.toSet(), expected.keys)
        for ((key, code) in expected) assertEquals(code, JioMessages.keyCode(key))
    }
}

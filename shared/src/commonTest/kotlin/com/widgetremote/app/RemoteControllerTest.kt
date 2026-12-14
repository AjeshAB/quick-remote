package com.widgetremote.app

import com.widgetremote.remote.RemoteKey
import com.widgetremote.remote.jio.JioProtocol
import com.widgetremote.store.SavedBox
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RemoteControllerTest {
    private val box = FakeBox()
    private val store = MemoryStore()
    private val changes = mutableListOf<SavedBox?>()

    private fun TestScope.controller() =
        RemoteController(store, box, JioProtocol(box, store.clientName) { listOf("192.168.1.255") }, this, onBoxChanged = { changes += it })

    @Test fun scanFindsTheBox() = runTest {
        val c = controller()
        c.scan(); advanceUntilIdle()
        assertEquals(listOf("192.168.1.54"), c.state.value.found)
        assertEquals(false, c.state.value.scanning)
    }

    @Test fun scanWithNoBoxSaysSo() = runTest {
        box.on = false
        val c = controller()
        c.scan(); advanceUntilIdle()
        assertTrue(c.state.value.found.isEmpty())
        assertTrue(c.state.value.message!!.startsWith("No box found"))
    }

    @Test fun pairingConfirmsTheBoxCodeAndSavesIt() = runTest {
        val c = controller()
        c.pair("192.168.1.54"); advanceUntilIdle()
        val saved = SavedBox("192.168.1.54", "RFLSBF980777", "0427")
        assertEquals(saved, store.box)
        assertEquals(BoxStatus.ONLINE, c.state.value.status)
        assertEquals(listOf<SavedBox?>(saved), changes)
        assertTrue("192.168.1.54" to "PAIRCODE:WidgetRemote-test:0427" in box.sent)
    }

    @Test fun refusedPairingSavesNothing() = runTest {
        box.refuse = true
        val c = controller()
        c.pair("192.168.1.54"); advanceUntilIdle()
        assertNull(store.box)
        assertTrue(c.state.value.message!!.contains("refused"))
    }

    @Test fun silentBoxTimesOut() = runTest {
        box.on = false
        val c = controller()
        c.pair("192.168.1.54"); advanceUntilIdle()
        assertNull(store.box)
        assertNull(c.state.value.pairingIp)
        assertTrue(c.state.value.message!!.contains("didn’t answer"))
    }

    @Test fun badIpIsRejectedWithoutSending() = runTest {
        val c = controller()
        c.pair("192.168.1"); advanceUntilIdle()
        assertTrue(box.sent.isEmpty())
    }

    @Test fun savedBoxIsCheckedOnStart() = runTest {
        store.box = SavedBox("192.168.1.54", "RFLSBF980777", "0427")
        val c = controller()
        assertEquals(BoxStatus.CHECKING, c.state.value.status)
        c.start(); advanceUntilIdle()
        assertEquals(BoxStatus.ONLINE, c.state.value.status)
        assertTrue(box.sent.none { it.second.startsWith("CONNECT:") }) // never puts a code on the TV unasked
    }

    @Test fun boxThatMovedIsFoundBySerial() = runTest {
        store.box = SavedBox("192.168.1.20", "RFLSBF980777", "0427")
        val c = controller()
        c.start(); advanceUntilIdle()
        assertEquals("192.168.1.54", store.box!!.ip)
        assertEquals(BoxStatus.ONLINE, c.state.value.status)
    }

    @Test fun boxThatIsOffIsOffline() = runTest {
        store.box = SavedBox("192.168.1.54", "RFLSBF980777", "0427")
        box.on = false
        val c = controller()
        c.start(); advanceUntilIdle()
        assertEquals(BoxStatus.OFFLINE, c.state.value.status)
        assertEquals("192.168.1.54", store.box!!.ip) // kept: it may just be asleep
    }

    @Test fun keysGoToTheSavedBox() = runTest {
        store.box = SavedBox("192.168.1.54", "RFLSBF980777", "0427")
        val c = controller()
        c.press(RemoteKey.HOME); advanceUntilIdle()
        assertEquals("192.168.1.54" to "KEYCODE:WidgetRemote-test:0427:3", box.sent.last())
    }

    @Test fun portBusyIsExplained() = runTest {
        box.portFree = false
        val c = controller()
        c.scan(); advanceUntilIdle()
        assertEquals(RemoteController.PORT_BUSY, c.state.value.message)
        assertTrue(box.sent.isEmpty())
    }

    @Test fun forgetClearsEverything() = runTest {
        store.box = SavedBox("192.168.1.54", "RFLSBF980777", "0427")
        val c = controller()
        c.forget()
        assertNull(store.box)
        assertEquals(RemoteState(), c.state.value)
        assertEquals(listOf<SavedBox?>(null), changes)
    }
}

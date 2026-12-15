package com.widgetremote.app

import com.widgetremote.remote.RemoteKey
import com.widgetremote.remote.jio.JioProtocol
import com.widgetremote.store.DeviceKind
import com.widgetremote.store.MemoryDeviceStore
import com.widgetremote.store.SavedBox
import com.widgetremote.store.SavedDevice
import com.widgetremote.store.toBox
import com.widgetremote.store.toDevice
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RemoteControllerTest {
    private val box = FakeBox()
    private val atv = FakeAtvTransport()
    private val store = MemoryDeviceStore()
    private var changes = 0
    private val jioBox = SavedBox("192.168.1.54", "RFLSBF980777", "0427")
    private val diningTv = SavedDevice("FEEDFACE", DeviceKind.ANDROID_TV, "Dining room TV", "192.168.1.33", 6466, secret = "FEEDFACE")

    private val saved get() = store.active()?.takeIf { it.kind == DeviceKind.JIO }?.toBox()

    private fun TestScope.controller() =
        RemoteController(store, box, JioProtocol(box, "WidgetRemote-test") { listOf("192.168.1.255") }, atv, this, onChanged = { changes++ })

    // ---- Jio box (as before) ----

    @Test fun scanFindsBothKinds() = runTest {
        val c = controller()
        c.scan(); advanceUntilIdle()
        assertEquals(
            listOf(Found(DeviceKind.ANDROID_TV, "Dining room TV", "192.168.1.33", 6466), Found(DeviceKind.JIO, "Jio box", "192.168.1.54", 4445)),
            c.state.value.found,
        )
        assertEquals(false, c.state.value.scanning)
    }

    @Test fun listStaysWhileSearchingAndDropsATvOnlyAfterTwoMisses() = runTest {
        val c = controller()
        c.scan(); advanceUntilIdle()
        val first = c.state.value.found
        assertEquals(2, first.size)

        atv.on = false
        c.scan()
        assertEquals(first, c.state.value.found) // not emptied while searching
        advanceUntilIdle()
        assertEquals(first, c.state.value.found) // missed once: kept, same place

        c.scan(); advanceUntilIdle()
        assertEquals(listOf(DeviceKind.JIO), c.state.value.found.map { it.kind }) // missed twice: dropped

        atv.on = true
        c.scan(); advanceUntilIdle()
        assertEquals(listOf(DeviceKind.JIO, DeviceKind.ANDROID_TV), c.state.value.found.map { it.kind }) // back, at the end
    }

    @Test fun scanWithNothingSaysSo() = runTest {
        box.on = false; atv.on = false
        val c = controller()
        c.scan(); advanceUntilIdle()
        assertTrue(c.state.value.found.isEmpty())
        assertTrue(c.state.value.message!!.startsWith("No TV found"))
    }

    @Test fun pairingConfirmsTheBoxCodeAndSavesIt() = runTest {
        val c = controller()
        c.pair(Found(DeviceKind.JIO, "Jio box", "192.168.1.54", 4445)); advanceUntilIdle()
        assertEquals(jioBox, saved)
        assertEquals(BoxStatus.ONLINE, c.state.value.status)
        assertEquals(1, changes)
        assertTrue("192.168.1.54" to "PAIRCODE:WidgetRemote-test:0427" in box.sent)
    }

    @Test fun refusedPairingSavesNothing() = runTest {
        box.refuse = true
        val c = controller()
        c.pair("192.168.1.54"); advanceUntilIdle()
        assertNull(store.active())
        assertTrue(c.state.value.message!!.contains("refused"))
    }

    @Test fun silentBoxTimesOut() = runTest {
        box.on = false
        val c = controller()
        c.pair("192.168.1.54"); advanceUntilIdle()
        assertNull(store.active())
        assertNull(c.state.value.pairing)
        assertTrue(c.state.value.message!!.contains("didn’t answer"))
    }

    @Test fun badIpIsRejectedWithoutSending() = runTest {
        val c = controller()
        c.pair("192.168.1"); advanceUntilIdle()
        assertTrue(box.sent.isEmpty())
    }

    @Test fun savedBoxIsCheckedOnStart() = runTest {
        store.save(jioBox.toDevice())
        val c = controller()
        assertEquals(BoxStatus.CHECKING, c.state.value.status)
        c.start(); advanceUntilIdle()
        assertEquals(BoxStatus.ONLINE, c.state.value.status)
        assertTrue(box.sent.none { it.second.startsWith("CONNECT:") }) // never puts a code on the TV unasked
    }

    @Test fun boxThatMovedIsFoundBySerial() = runTest {
        store.save(jioBox.copy(ip = "192.168.1.20").toDevice())
        val c = controller()
        c.start(); advanceUntilIdle()
        assertEquals("192.168.1.54", saved!!.ip)
        assertEquals(BoxStatus.ONLINE, c.state.value.status)
    }

    @Test fun boxThatIsOffIsOffline() = runTest {
        store.save(jioBox.toDevice())
        box.on = false
        val c = controller()
        c.start(); advanceUntilIdle()
        assertEquals(BoxStatus.OFFLINE, c.state.value.status)
        assertEquals("192.168.1.54", saved!!.ip) // kept: it may just be asleep
    }

    @Test fun keysGoToTheSavedBox() = runTest {
        store.save(jioBox.toDevice())
        val c = controller()
        c.press(RemoteKey.HOME); advanceUntilIdle()
        assertEquals("192.168.1.54" to "KEYCODE:WidgetRemote-test:0427:3", box.sent.last())
    }

    @Test fun portBusyIsExplainedWhenNothingElseIsFound() = runTest {
        box.portFree = false; atv.on = false
        val c = controller()
        c.scan(); advanceUntilIdle()
        assertEquals(RemoteController.PORT_BUSY, c.state.value.message)
        assertTrue(box.sent.isEmpty())
    }

    @Test fun forgetClearsEverything() = runTest {
        store.save(jioBox.toDevice())
        val c = controller()
        c.forget()
        assertNull(store.active())
        assertEquals(RemoteState(), c.state.value)
        assertEquals(1, changes)
    }

    // ---- Android TV ----

    @Test fun androidTvPairsWithTheCodeOnScreen() = runTest {
        val c = controller()
        c.pair(Found(DeviceKind.ANDROID_TV, "Dining room TV", "192.168.1.33", 6466)); advanceUntilIdle()
        assertEquals(true, c.state.value.pairing?.needsCode)

        c.submitCode("123456"); advanceUntilIdle()
        assertTrue(c.state.value.pairing!!.error!!.contains("doesn’t match"))
        assertNull(store.active())

        c.submitCode("60f028"); advanceUntilIdle()
        assertNull(c.state.value.pairing)
        assertEquals(diningTv.copy(id = "FEEDFACE"), store.active())
        assertEquals(BoxStatus.ONLINE, c.state.value.status)
        assertEquals(13, c.state.value.tv?.volume)

        c.press(RemoteKey.RIGHT); advanceUntilIdle()
        assertEquals(listOf(22), atv.keys())
        c.stop()
    }

    @Test fun typedIpOfAnAndroidTvPairsAsOne() = runTest {
        val c = controller()
        c.pair("192.168.1.33"); advanceUntilIdle()
        assertEquals(DeviceKind.ANDROID_TV, c.state.value.pairing?.target?.kind)
        assertEquals(true, c.state.value.pairing?.needsCode)
        assertTrue(box.sent.isEmpty()) // no Jio pairing tried
        c.cancelPairing()
        assertNull(c.state.value.pairing)
    }

    @Test fun androidTvThatMovedIsFoundByItsKey() = runTest {
        store.save(diningTv.copy(host = "192.168.1.20"))
        val c = controller()
        c.start(); advanceUntilIdle()
        assertEquals("192.168.1.33", store.active()!!.host)
        assertEquals(BoxStatus.ONLINE, c.state.value.status)
        c.stop()
    }

    @Test fun androidTvThatIsOffEndsOffline() = runTest {
        store.save(diningTv)
        atv.on = false
        val c = controller()
        c.start(); advanceUntilIdle()
        assertEquals(BoxStatus.OFFLINE, c.state.value.status)
        assertTrue(c.state.value.message!!.contains("Dining room TV"))
    }

    @Test fun switchingTvsMovesTheKeys() = runTest {
        store.save(jioBox.toDevice())
        store.save(diningTv)
        val c = controller()
        c.press(RemoteKey.HOME); advanceUntilIdle()
        assertEquals("192.168.1.54" to "KEYCODE:WidgetRemote-test:0427:3", box.sent.last())

        c.select(diningTv.id); advanceUntilIdle()
        assertEquals(diningTv, c.state.value.device)
        c.press(RemoteKey.HOME); advanceUntilIdle()
        assertEquals(listOf(3), atv.keys())
        c.stop()
    }

    @Test fun forgettingTheActiveTvMovesToTheNext() = runTest {
        store.save(diningTv)
        store.save(jioBox.toDevice())
        val c = controller()
        c.forget()
        assertEquals("RFLSBF980777", c.state.value.device?.id)
        assertEquals(listOf("RFLSBF980777"), c.state.value.devices.map { it.id })
    }
}

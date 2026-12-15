package com.widgetremote.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DevicesTest {
    private val jio = SavedBox("192.168.1.54", "RFLSBF980777", "0427").toDevice()
    private val tv = SavedDevice("ab12", DeviceKind.ANDROID_TV, "Dining room TV", "192.168.1.33", 6466, "beef")

    @Test fun jioBoxRoundTrips() {
        assertEquals(SavedBox("192.168.1.54", "RFLSBF980777", "0427"), jio.toBox())
        assertEquals(SavedBox("10.0.0.2", "", "1"), SavedBox("10.0.0.2", "", "1").toDevice().toBox())
    }

    @Test fun firstSavedIsActiveAndRemovingMovesOn() {
        val store = MemoryDeviceStore()
        assertNull(store.active())
        store.save(jio)
        store.save(tv)
        assertEquals(jio, store.active())
        store.setActive(tv.id)
        assertEquals(tv, store.active())
        store.remove(tv.id)
        assertEquals(jio, store.active())
        store.remove(jio.id)
        assertNull(store.active())
    }

    @Test fun savingAgainReplaces() {
        val store = MemoryDeviceStore(listOf(tv))
        store.save(tv.copy(host = "192.168.1.40"))
        assertEquals(listOf(tv.copy(host = "192.168.1.40")), store.all())
    }
}

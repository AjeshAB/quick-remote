package com.widgetremote.remote

import kotlin.test.Test
import kotlin.test.assertEquals

class RemoteKeyTest {
    @Test fun twelveKeys() = assertEquals(12, RemoteKey.entries.size)
}

package com.widgetremote.remote.atv

import com.widgetremote.remote.RemoteKey
import com.widgetremote.remote.atv.AtvMessages.Direction
import com.widgetremote.remote.atv.AtvMessages.Event
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** What the TV has told us on the control connection. */
data class AtvState(
    val active: Boolean = false,
    val powerOn: Boolean? = null,
    val volume: Int? = null,
    val volumeMax: Int? = null,
    val muted: Boolean? = null,
    val app: String? = null,
)

/**
 * The control connection (port 6466). [run] reads until the link closes: it answers configure, set-active and
 * pings, and keeps [state]. Keys can be sent from other coroutines once the TV made us active ([awaitActive]).
 */
class AtvSession(
    private val link: AtvLink,
    private val model: String = "Quick Remote",
    private val vendor: String = "Quick Remote",
    private val packageName: String = "com.widgetremote",
    private val appVersion: String = "1",
) {
    private val _state = MutableStateFlow(AtvState())
    val state: StateFlow<AtvState> = _state

    private val sending = Mutex()
    private val active = CompletableDeferred<Unit>()

    suspend fun run() {
        try {
            while (true) handle(AtvMessages.parseRemote(link.receive()))
        } finally {
            _state.update { it.copy(active = false) }
        }
    }

    /** True once the TV accepted us, false if it didn't within [timeoutMs]. */
    suspend fun awaitActive(timeoutMs: Long = 5000): Boolean = withTimeoutOrNull(timeoutMs) { active.await() } != null

    suspend fun press(key: RemoteKey, direction: Direction = Direction.SHORT) = send(AtvMessages.key(key, direction))
    suspend fun launch(appLink: String) = send(AtvMessages.appLink(appLink))

    fun close() = link.close()

    private suspend fun handle(event: Event) {
        when (event) {
            is Event.Configure -> send(AtvMessages.configure(model, vendor, packageName, appVersion))
            Event.SetActive -> {
                send(AtvMessages.setActive())
                _state.update { it.copy(active = true) }
                active.complete(Unit)
            }
            is Event.Ping -> send(AtvMessages.pong(event.value))
            is Event.Volume -> _state.update { it.copy(volume = event.level, volumeMax = event.max, muted = event.muted) }
            is Event.Power -> _state.update { it.copy(powerOn = event.on) }
            is Event.App -> _state.update { it.copy(app = event.packageName) }
            is Event.Error, is Event.Other -> Unit
        }
    }

    private suspend fun send(message: ByteArray) = sending.withLock { link.send(message) }
}

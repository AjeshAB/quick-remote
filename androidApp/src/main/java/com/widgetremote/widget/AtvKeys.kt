package com.widgetremote.widget

import android.content.Context
import android.util.Log
import com.widgetremote.remote.RemoteKey
import com.widgetremote.remote.atv.AndroidAtvTransport
import com.widgetremote.remote.atv.AtvSession
import com.widgetremote.store.SavedDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keys from the widget, tiles and shortcuts to an Android TV. The first key opens a TLS session (a few hundred ms);
 * the session stays open while [KeyService] runs, so the keys after it go straight out. Keys leave in tap order.
 */
object AtvKeys {
    private const val TAG = "AtvKeys"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var session: AtvSession? = null
    private var sessionFor: String? = null
    private var reader: Job? = null

    fun send(context: Context, device: SavedDevice, key: RemoteKey) {
        val app = context.applicationContext
        scope.launch {
            lock.withLock {
                val s = sessionTo(app, device)
                if (s == null) Log.w(TAG, "${device.name} unreachable, $key dropped")
                else if (s.awaitActive(3000)) runCatching { s.press(key) }.onFailure { drop() }
            }
        }
    }

    fun close() {
        scope.launch { lock.withLock { drop() } }
    }

    private suspend fun sessionTo(context: Context, device: SavedDevice): AtvSession? {
        if (sessionFor == device.id && session != null && reader?.isActive == true) return session
        drop()
        val transport = AndroidAtvTransport(context)
        // Android's background firewall opens a moment after the service starts: retry briefly.
        repeat(10) { attempt ->
            val link = transport.open(device.host, device.port, pin = device.secret, timeoutMs = 2000)
            if (link != null) {
                val s = AtvSession(link)
                session = s
                sessionFor = device.id
                reader = scope.launch { runCatching { s.run() } }
                return s
            }
            if (attempt == 0) Log.i(TAG, "network not ready yet, retrying")
            delay(150)
        }
        return null
    }

    private fun drop() {
        session?.close()
        reader?.cancel()
        session = null
        sessionFor = null
        reader = null
    }
}

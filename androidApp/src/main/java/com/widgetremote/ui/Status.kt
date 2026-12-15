package com.widgetremote.ui

import com.widgetremote.app.BoxStatus
import com.widgetremote.app.RemoteState
import com.widgetremote.store.DeviceKind

enum class Light { OFF, ON, ERROR }

/**
 * The status line: the active TV's name and how it is. A Jio box shows its address; an Android TV what it reports
 * (standby, volume or mute).
 */
fun statusLine(state: RemoteState): Pair<Light, String> {
    val d = state.device ?: return Light.OFF to "Not connected"
    return when (state.status) {
        BoxStatus.ONLINE -> Light.ON to when (d.kind) {
            DeviceKind.JIO -> "${d.name} · ${d.host}"
            DeviceKind.ANDROID_TV -> {
                val tv = state.tv
                when {
                    tv?.powerOn == false -> "${d.name} · standby"
                    tv?.muted == true -> "${d.name} · muted"
                    tv?.volume != null -> "${d.name} · vol ${tv.volume}"
                    else -> d.name
                }
            }
        }
        BoxStatus.OFFLINE -> Light.ERROR to "${d.name} · not answering"
        else -> Light.OFF to "${d.name} · checking…"
    }
}

/** How a kind of TV is called in lists. */
val DeviceKind.label get() = when (this) {
    DeviceKind.JIO -> "Jio set-top box"
    DeviceKind.ANDROID_TV -> "Google TV / Android TV"
}

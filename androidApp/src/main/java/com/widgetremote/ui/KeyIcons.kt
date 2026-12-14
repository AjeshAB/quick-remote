package com.widgetremote.ui

import com.widgetremote.R
import com.widgetremote.remote.RemoteKey

/** Icon and spoken label for each remote key; shared by the app and the widget. OK has no icon: it shows "OK". */
fun RemoteKey.icon(): Int? = when (this) {
    RemoteKey.UP -> R.drawable.ic_up
    RemoteKey.DOWN -> R.drawable.ic_down
    RemoteKey.LEFT -> R.drawable.ic_left
    RemoteKey.RIGHT -> R.drawable.ic_right
    RemoteKey.OK -> null
    RemoteKey.BACK -> R.drawable.ic_back
    RemoteKey.HOME -> R.drawable.ic_home
    RemoteKey.VOL_UP -> R.drawable.ic_vol_up
    RemoteKey.VOL_DOWN -> R.drawable.ic_vol_down
    RemoteKey.MUTE -> R.drawable.ic_mute
    RemoteKey.PLAY_PAUSE -> R.drawable.ic_play_pause
    RemoteKey.POWER -> R.drawable.ic_power
}

fun RemoteKey.label(): String = when (this) {
    RemoteKey.UP -> "Up"
    RemoteKey.DOWN -> "Down"
    RemoteKey.LEFT -> "Left"
    RemoteKey.RIGHT -> "Right"
    RemoteKey.OK -> "OK"
    RemoteKey.BACK -> "Back"
    RemoteKey.HOME -> "Home"
    RemoteKey.VOL_UP -> "Volume up"
    RemoteKey.VOL_DOWN -> "Volume down"
    RemoteKey.MUTE -> "Mute"
    RemoteKey.PLAY_PAUSE -> "Play / pause"
    RemoteKey.POWER -> "Power"
}

package com.widgetremote.remote.jio

import com.widgetremote.remote.RemoteKey

/**
 * Wi‑Fi remote protocol of Jio set-top boxes (JioMrServer on the box). Ported from AirMouse's JioRemote.kt.
 *
 * Plain-text UDP. The box listens on [PORT] and always replies to the sender's IP on [PORT]:
 *  - `STBDETAILS` (anyone) → `STBAppDetail:…`, used only to find boxes; shows nothing on the TV
 *  - `CONNECT:<client>` → `PAIR:<serial>:<code>` and the code is shown on the TV
 *  - `PAIRCODE:<client>:<code>` → `CONNECTED:<serial>:<code>`, or `mismatch…`
 *  - `GETSTBONOFFSTATUS:<client>:<code>` → `<serial>:` only while that pairing is still valid
 *  - `KEYCODE:<client>:<code>:<android key code>` injects the key
 *  - `KEYINPUTTEXT::<client>::<code>::<text>` types text
 */
object JioMessages {
    const val PORT = 4445

    fun discover() = "STBDETAILS"
    fun connect(client: String) = "CONNECT:$client"
    fun pairCode(client: String, code: String) = "PAIRCODE:$client:$code"
    fun status(client: String, code: String) = "GETSTBONOFFSTATUS:$client:$code"
    fun key(client: String, code: String, keyCode: Int) = "KEYCODE:$client:$code:$keyCode"
    fun key(client: String, code: String, key: RemoteKey) = key(client, code, keyCode(key))

    /** The box splits on "::" and trims the packet, so a lone space is sent empty. */
    fun text(client: String, code: String, text: String) =
        "KEYINPUTTEXT::$client::$code::" + text.replace("::", ":").let { if (it.isBlank()) "" else it }

    /** Client names are split on ':' and a leading '#' means "the box itself": keep to letters, digits, '-'. */
    fun clientName(seed: String) = "WidgetRemote-" + seed.filter { it.isLetterOrDigit() || it == '-' }.take(24)

    sealed class Reply {
        data object Found : Reply()
        data class Pair(val serial: String, val code: String) : Reply()
        data class Connected(val serial: String, val code: String) : Reply()
        data object Mismatch : Reply()
        data class Alive(val serial: String) : Reply()
    }

    private val SERIAL = Regex("[A-Za-z0-9]{4,32}")

    fun parse(message: String): Reply? {
        val m = message.trim { it <= ' ' } // like the box: control characters and NUL padding too
        fun parts() = m.split(':')
        return when {
            m.startsWith("STBAppDetail:") -> Reply.Found
            m.startsWith("PAIR:") -> parts().takeIf { it.size >= 3 && it[2].isNotEmpty() }?.let { Reply.Pair(it[1], it[2]) }
            m.startsWith("CONNECTED:") -> parts().takeIf { it.size >= 3 && it[2].isNotEmpty() }?.let { Reply.Connected(it[1], it[2]) }
            m == "mismatch" || m.startsWith("mismatch:") -> Reply.Mismatch // boxes send "mismatch:1:false"
            // The status reply is the box serial followed by one ':' and nothing else.
            m.endsWith(':') && SERIAL.matches(m.dropLast(1)) -> Reply.Alive(m.dropLast(1))
            else -> null
        }
    }

    /** Android key codes the box injects. */
    fun keyCode(key: RemoteKey) = when (key) {
        RemoteKey.UP -> 19
        RemoteKey.DOWN -> 20
        RemoteKey.LEFT -> 21
        RemoteKey.RIGHT -> 22
        RemoteKey.OK -> 23          // DPAD_CENTER
        RemoteKey.BACK -> 4
        RemoteKey.HOME -> 3
        RemoteKey.VOL_UP -> 24
        RemoteKey.VOL_DOWN -> 25
        RemoteKey.MUTE -> 164
        RemoteKey.PLAY_PAUSE -> 85
        RemoteKey.POWER -> 26
    }
}

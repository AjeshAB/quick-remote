package com.widgetremote.remote.atv

import com.widgetremote.remote.RemoteKey

/**
 * Android TV Remote v2 messages (the protocol of the Google TV phone app). Pairing runs on port 6467, control on
 * 6466; both over TLS with the phone's client certificate. Field numbers checked against a real TV (Phase A).
 */
object AtvMessages {
    const val PAIRING_PORT = 6467
    const val REMOTE_PORT = 6466
    const val SERVICE_TYPE = "_androidtvremote2._tcp"

    const val STATUS_OK = 200L
    private const val ENCODING_HEX = 3
    private const val CODE_LENGTH = 6
    private const val ROLE_INPUT = 1

    /** ping, key, IME, power, volume, app link. */
    const val FEATURES = 1 or 2 or 4 or 32 or 64 or 512

    enum class Direction(val wire: Int) { START_LONG(1), END_LONG(2), SHORT(3) }

    // ---- pairing (6467): an outer message with protocol version 2 and status OK, plus one part ----

    private fun outer(part: ProtoWriter.() -> Unit) = ProtoWriter().varint(1, 2).varint(2, STATUS_OK.toInt()).apply(part).build()

    private fun ProtoWriter.encoding() = apply { varint(1, ENCODING_HEX); varint(2, CODE_LENGTH) }

    fun pairingRequest(serviceName: String, clientName: String) = outer { message(10) { string(1, serviceName); string(2, clientName) } }
    fun options() = outer { message(20) { message(1) { encoding() }; varint(3, ROLE_INPUT) } }
    fun configuration() = outer { message(30) { message(1) { encoding() }; varint(2, ROLE_INPUT) } }
    fun secret(secret: ByteArray) = outer { message(40) { bytes(1, secret) } }

    /** A pairing reply: its status, and whether it carries the part that was expected. */
    data class PairingReply(val status: Long, val parts: Set<Int>) {
        val ok get() = status == STATUS_OK
    }

    fun parsePairing(data: ByteArray): PairingReply = parseProto(data).let { PairingReply(it.long(2), it.numbers - setOf(1, 2)) }

    const val PAIRING_ACK = 11
    const val OPTIONS = 20
    const val CONFIGURATION_ACK = 31
    const val SECRET_ACK = 41

    // ---- control (6466) ----

    fun configure(model: String, vendor: String, packageName: String, appVersion: String) = ProtoWriter().message(1) {
        varint(1, FEATURES)
        message(2) { string(1, model); string(2, vendor); varint(3, 1); string(4, "1"); string(5, packageName); string(6, appVersion) }
    }.build()

    fun setActive() = ProtoWriter().message(2) { varint(1, FEATURES) }.build()
    fun pong(value: Long) = ProtoWriter().message(9) { varint(1, value) }.build()
    fun key(keyCode: Int, direction: Direction = Direction.SHORT) =
        ProtoWriter().message(10) { varint(1, keyCode); varint(2, direction.wire) }.build()
    fun key(key: RemoteKey, direction: Direction = Direction.SHORT) = key(keyCode(key), direction)
    fun appLink(link: String) = ProtoWriter().message(90) { string(1, link) }.build()

    /** What the TV says on the control connection. */
    sealed class Event {
        data class Configure(val features: Int) : Event()
        data object SetActive : Event()
        data class Ping(val value: Long) : Event()
        data class Volume(val level: Int, val max: Int, val muted: Boolean) : Event()
        data class Power(val on: Boolean) : Event()
        data class App(val packageName: String) : Event()
        data class Error(val text: String) : Event()
        data class Other(val fields: Set<Int>) : Event()
    }

    fun parseRemote(data: ByteArray): Event {
        val m = parseProto(data)
        return when {
            m.has(1) -> Event.Configure(m.message(1)?.int(1) ?: 0)
            m.has(2) -> Event.SetActive
            m.has(8) -> Event.Ping(m.message(8)?.long(1) ?: 0)
            m.has(50) -> m.message(50)!!.let { Event.Volume(level = it.int(7), max = it.int(6), muted = it.long(8) != 0L) }
            m.has(40) -> Event.Power(m.message(40)?.long(1) == 1L)
            m.has(20) -> Event.App(appPackage(m.bytes(20)!!))
            m.has(3) -> Event.Error(m.message(3).toString())
            else -> Event.Other(m.numbers)
        }
    }

    /** The front app's package, from the IME message's app info (the first printable dotted name in it). */
    private fun appPackage(data: ByteArray): String =
        Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+").find(data.decodeToString())?.value.orEmpty()

    /** Android key codes; the same ones the Jio box takes. */
    fun keyCode(key: RemoteKey) = when (key) {
        RemoteKey.UP -> 19
        RemoteKey.DOWN -> 20
        RemoteKey.LEFT -> 21
        RemoteKey.RIGHT -> 22
        RemoteKey.OK -> 23
        RemoteKey.BACK -> 4
        RemoteKey.HOME -> 3
        RemoteKey.VOL_UP -> 24
        RemoteKey.VOL_DOWN -> 25
        RemoteKey.MUTE -> 164
        RemoteKey.PLAY_PAUSE -> 85
        RemoteKey.POWER -> 26
    }
}

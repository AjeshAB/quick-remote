package com.widgetremote.remote.atv

/**
 * One TLS connection to the TV carrying whole messages (framing is the link's job). Android implements it over an
 * SSLSocket with the phone's client certificate; tests use a fake TV.
 */
interface AtvLink {
    /** The TV's certificate public key, for the pairing secret and for pinning. */
    val serverKey: RsaPublicKey

    /** SHA-256 of the TV's public key (hex): names the TV and is pinned once paired. */
    val fingerprint: String

    suspend fun send(message: ByteArray)

    /** The next message; throws when the connection closes. */
    suspend fun receive(): ByteArray

    fun close()
}

/** An RSA public key as big-endian unsigned bytes (no leading zero bytes). */
class RsaPublicKey(modulus: ByteArray, exponent: ByteArray) {
    val modulus = modulus.dropWhile { it == 0.toByte() }.toByteArray()
    val exponent = exponent.dropWhile { it == 0.toByte() }.toByteArray()
}

/** Where an Android TV is, as found on the network or typed in. */
data class TvAddress(val name: String, val host: String, val port: Int = AtvMessages.REMOTE_PORT)

/** What the platform gives the shared code to reach Android TVs. */
interface AtvTransport {
    /** This phone's certificate key, for the pairing secret. */
    val clientKey: RsaPublicKey

    /** The phone's name, shown on the TV while pairing. */
    val clientName: String

    /** Android TVs advertising the remote service on this Wi‑Fi. */
    suspend fun discover(): List<TvAddress>

    /**
     * A TLS connection to [host]:[port] with the phone's certificate. With [pin] the TV's key must match it
     * ([AtvLink.fingerprint]), so a different device at that address is refused. Null when it can't connect.
     */
    suspend fun open(host: String, port: Int, pin: String? = null, timeoutMs: Int = 4000): AtvLink?
}

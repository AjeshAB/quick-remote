package com.widgetremote.remote.atv

/**
 * One TLS connection to the TV carrying whole messages (framing is the link's job). Android implements it over an
 * SSLSocket with the phone's client certificate; tests use a fake TV.
 */
interface AtvLink {
    /** The TV's certificate public key, for the pairing secret and for pinning. */
    val serverKey: RsaPublicKey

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

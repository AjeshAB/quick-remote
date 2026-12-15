package com.widgetremote.remote.atv

import com.widgetremote.remote.atv.AtvMessages.CONFIGURATION_ACK
import com.widgetremote.remote.atv.AtvMessages.OPTIONS
import com.widgetremote.remote.atv.AtvMessages.PAIRING_ACK
import com.widgetremote.remote.atv.AtvMessages.SECRET_ACK
import com.widgetremote.util.Sha256
import com.widgetremote.util.hexToBytes

/**
 * Pairing with an Android TV on port 6467: [start] asks the TV to show a code; [finish] sends the secret made from
 * the code the user typed. Both keys are the RSA public keys of the two TLS certificates.
 */
class AtvPairing(private val link: AtvLink, private val clientKey: RsaPublicKey, private val clientName: String) {

    sealed class Step {
        /** The TV shows a 6-character code now. */
        data object NeedsCode : Step()
        data object Paired : Step()
        /** The code doesn't fit (caught on the phone, before sending). */
        data object WrongCode : Step()
        data class Failed(val why: String) : Step()
    }

    suspend fun start(): Step {
        link.send(AtvMessages.pairingRequest(SERVICE_NAME, clientName))
        expect(PAIRING_ACK, "pairing request")?.let { return it }
        link.send(AtvMessages.options())
        expect(OPTIONS, "options")?.let { return it }
        link.send(AtvMessages.configuration())
        expect(CONFIGURATION_ACK, "configuration")?.let { return it }
        return Step.NeedsCode
    }

    suspend fun finish(code: String): Step {
        val secret = secret(clientKey, link.serverKey, code) ?: return Step.WrongCode
        link.send(AtvMessages.secret(secret))
        return expect(SECRET_ACK, "code") ?: Step.Paired
    }

    /** Null when the reply is OK and has [part]; otherwise why it failed. */
    private suspend fun expect(part: Int, what: String): Step? {
        val reply = AtvMessages.parsePairing(link.receive())
        return when {
            reply.ok && part in reply.parts -> null
            reply.status == 402L -> Step.WrongCode
            else -> Step.Failed("The TV refused the $what (status ${reply.status})")
        }
    }

    companion object {
        const val SERVICE_NAME = "com.widgetremote"

        /**
         * SHA-256 over client modulus, client exponent, server modulus, server exponent and the code's last 4 hex
         * characters. Its first byte must equal the code's first 2 characters, so a typo is caught here. Null when
         * the code is malformed or doesn't fit.
         */
        fun secret(client: RsaPublicKey, server: RsaPublicKey, code: String): ByteArray? {
            val c = code.trim().uppercase()
            if (c.length != 6 || c.any { it !in "0123456789ABCDEF" }) return null
            val hash = Sha256.digest(client.modulus + client.exponent + server.modulus + server.exponent + hexToBytes(c.substring(2)))
            return hash.takeIf { (it[0].toInt() and 0xff) == c.substring(0, 2).toInt(16) }
        }
    }
}

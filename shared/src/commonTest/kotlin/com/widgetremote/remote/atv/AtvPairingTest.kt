package com.widgetremote.remote.atv

import com.widgetremote.remote.atv.AtvPairing.Step
import com.widgetremote.remote.atv.FakeTv.Companion.pairingReply
import com.widgetremote.util.hexToBytes
import com.widgetremote.util.toHex
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AtvPairingTest {
    private val client = RsaPublicKey(hexToBytes(FakeTv.CLIENT_N), hexToBytes("010001"))
    private val server = RsaPublicKey(hexToBytes("00" + FakeTv.SERVER_N), hexToBytes("00010001")) // leading zeros dropped

    @Test fun secretMatchesWhatTheRealTvAccepted() =
        assertEquals(FakeTv.SECRET_60F028, AtvPairing.secret(client, server, "60f028")!!.toHex())

    @Test fun mistypedCodeIsCaughtOnThePhone() {
        assertNull(AtvPairing.secret(client, server, "61F028"))
        assertNull(AtvPairing.secret(client, server, "60F02"))
        assertNull(AtvPairing.secret(client, server, "60F02G"))
    }

    /** A TV that walks through pairing as Dining room TV did. */
    private fun tv(secretStatus: Int = 200) = FakeTv(replies = { msg ->
        val m = parseProto(msg)
        listOf(
            when {
                m.has(10) -> pairingReply(AtvMessages.PAIRING_ACK)
                m.has(20) -> pairingReply(AtvMessages.OPTIONS)
                m.has(30) -> pairingReply(AtvMessages.CONFIGURATION_ACK)
                else -> pairingReply(AtvMessages.SECRET_ACK, secretStatus)
            },
        )
    })

    @Test fun pairsWithTheRightCode() = runTest {
        val tv = tv()
        val pairing = AtvPairing(tv, client, "Phone")
        assertEquals(Step.NeedsCode, pairing.start())
        assertEquals(Step.Paired, pairing.finish("60F028"))
        assertEquals(FakeTv.SECRET_60F028, parseProto(tv.sent.last()).message(40)!!.bytes(1)!!.toHex())
    }

    @Test fun wrongCodeIsNotSent() = runTest {
        val tv = tv()
        val pairing = AtvPairing(tv, client, "Phone")
        pairing.start()
        assertEquals(Step.WrongCode, pairing.finish("123456"))
        assertEquals(3, tv.sent.size)
    }

    @Test fun tvRefusingTheSecret() = runTest {
        val pairing = AtvPairing(tv(secretStatus = 402), client, "Phone")
        pairing.start()
        assertEquals(Step.WrongCode, pairing.finish("60F028"))
    }

    @Test fun tvRefusingAtTheStart() = runTest {
        val pairing = AtvPairing(FakeTv(replies = { listOf(pairingReply(AtvMessages.PAIRING_ACK, 400)) }), client, "Phone")
        assertEquals(Step.Failed("The TV refused the pairing request (status 400)"), pairing.start())
    }
}

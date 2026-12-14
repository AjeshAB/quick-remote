package com.widgetremote.remote.jio

import com.widgetremote.net.UdpLink
import com.widgetremote.remote.PairResult
import com.widgetremote.remote.RemoteKey
import com.widgetremote.remote.TvProtocol
import com.widgetremote.remote.jio.JioMessages.Reply
import com.widgetremote.store.SavedBox
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The Jio box over Wi‑Fi. [broadcasts] gives the addresses a scan goes to (the subnet broadcast and 255.255.255.255).
 * Pairing needs nothing typed: the box sends its code back in `PAIR:` and we confirm it, as AirMouse and JioHome do.
 */
class JioProtocol(
    private val link: UdpLink,
    private val client: String,
    private val broadcasts: () -> List<String>,
) : TvProtocol {

    override suspend fun scan(): List<String> = coroutineScope {
        val found = LinkedHashSet<String>()
        val listen = launch(start = CoroutineStart.UNDISPATCHED) {
            link.incoming.collect { if (JioMessages.parse(it.text) == Reply.Found) found += it.ip }
        }
        repeat(SCAN_ROUNDS) {
            broadcasts().forEach { link.send(it, JioMessages.discover()) }
            delay(SCAN_GAP_MS)
        }
        delay(SCAN_MS - SCAN_ROUNDS * SCAN_GAP_MS)
        listen.cancelAndJoin()
        found.toList()
    }

    override suspend fun pair(ip: String): PairResult {
        val offer = ask(ip, JioMessages.connect(client), PAIR_MS) { it as? Reply.Pair } ?: return PairResult.NoAnswer
        return when (val r = ask(ip, JioMessages.pairCode(client, offer.code), PAIR_MS) { it.takeIf { it is Reply.Connected || it == Reply.Mismatch } }) {
            is Reply.Connected -> PairResult.Paired(SavedBox(ip, r.serial, r.code))
            Reply.Mismatch -> PairResult.Refused
            else -> PairResult.NoAnswer
        }
    }

    override suspend fun check(box: SavedBox): Boolean {
        val alive = ask(box.ip, JioMessages.status(client, box.code), CHECK_MS) { it as? Reply.Alive } ?: return false
        return box.serial.isEmpty() || alive.serial == box.serial
    }

    override suspend fun send(box: SavedBox, key: RemoteKey) = link.send(box.ip, JioMessages.key(client, box.code, key))

    /** Sends [message] to [ip] and waits for the first reply from it that [pick] accepts. */
    private suspend fun <T : Any> ask(ip: String, message: String, timeoutMs: Long, pick: (Reply) -> T?): T? = coroutineScope {
        // Listen before sending, so a fast reply is not missed.
        val answer = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeoutOrNull(timeoutMs) {
                link.incoming.mapNotNull { d -> if (d.ip == ip) JioMessages.parse(d.text)?.let(pick) else null }.first()
            }
        }
        link.send(ip, message)
        answer.await()
    }

    companion object {
        const val SCAN_MS = 3000L
        const val SCAN_ROUNDS = 3
        const val SCAN_GAP_MS = 500L
        const val CHECK_MS = 1500L
        const val PAIR_MS = 15_000L
    }
}

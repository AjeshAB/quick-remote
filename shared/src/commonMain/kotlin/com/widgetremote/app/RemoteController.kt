package com.widgetremote.app

import com.widgetremote.net.UdpLink
import com.widgetremote.net.isIpv4
import com.widgetremote.remote.PairResult
import com.widgetremote.remote.RemoteKey
import com.widgetremote.remote.TvProtocol
import com.widgetremote.store.BoxStore
import com.widgetremote.store.SavedBox
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class BoxStatus { NONE, CHECKING, ONLINE, OFFLINE }

data class RemoteState(
    val box: SavedBox? = null,
    val status: BoxStatus = BoxStatus.NONE,
    val scanning: Boolean = false,
    val found: List<String> = emptyList(),
    val pairingIp: String? = null,
    val message: String? = null,
)

/**
 * What the screens show and do. Platform code supplies the link, store and protocol, and is told when the saved
 * box changes ([onBoxChanged]) so it can refresh the widget.
 */
class RemoteController(
    private val store: BoxStore,
    private val link: UdpLink,
    private val protocol: TvProtocol,
    private val scope: CoroutineScope,
    private val onBoxChanged: (SavedBox?) -> Unit = {},
) {
    private val _state = MutableStateFlow(RemoteState(box = store.load()).let { it.copy(status = if (it.box == null) BoxStatus.NONE else BoxStatus.CHECKING) })
    val state: StateFlow<RemoteState> = _state

    private var busy: Job? = null

    /** The app came to the screen: listen, and check the saved box. */
    fun start() {
        if (!openLink()) return
        if (_state.value.box != null) check()
    }

    fun stop() = link.close()

    /** Is the saved box still there? If not, look for it at a new IP (DHCP), matched by its serial. */
    fun check() {
        val box = _state.value.box ?: return
        job {
            _state.update { it.copy(status = BoxStatus.CHECKING, message = null) }
            if (protocol.check(box)) return@job _state.update { it.copy(status = BoxStatus.ONLINE) }
            for (ip in protocol.scan().filter { it != box.ip }) {
                val moved = box.copy(ip = ip)
                if (protocol.check(moved)) { remember(moved); return@job _state.update { it.copy(status = BoxStatus.ONLINE) } }
            }
            _state.update { it.copy(status = BoxStatus.OFFLINE, message = "Box not responding. Is it on and on this Wi‑Fi?") }
        }
    }

    fun scan() {
        if (!openLink()) return
        job {
            _state.update { it.copy(scanning = true, found = emptyList(), message = null) }
            val found = protocol.scan()
            _state.update {
                it.copy(scanning = false, found = found,
                    message = if (found.isEmpty()) "No box found. Check the phone and the box are on the same Wi‑Fi." else null)
            }
        }
    }

    fun pair(ip: String) {
        val target = ip.trim()
        if (!isIpv4(target)) return _state.update { it.copy(message = "“$ip” is not an IP address like 192.168.1.54") }
        if (!openLink()) return
        job {
            _state.update { it.copy(pairingIp = target, message = null) }
            val result = protocol.pair(target)
            _state.update { it.copy(pairingIp = null) }
            when (result) {
                is PairResult.Paired -> { remember(result.box); _state.update { it.copy(status = BoxStatus.ONLINE) } }
                PairResult.Refused -> _state.update { it.copy(message = "The box refused the pairing. Try again.") }
                PairResult.NoAnswer -> _state.update { it.copy(message = "The box at $target didn’t answer. Wake it and try again.") }
            }
        }
    }

    fun press(key: RemoteKey) {
        val box = _state.value.box ?: return
        scope.launch { protocol.send(box, key) }
    }

    fun forget() {
        busy?.cancel()
        store.clear()
        _state.value = RemoteState()
        onBoxChanged(null)
    }

    private fun remember(box: SavedBox) {
        store.save(box)
        _state.update { it.copy(box = box) }
        onBoxChanged(box)
    }

    private fun openLink(): Boolean {
        if (link.open()) return true
        _state.update { it.copy(message = PORT_BUSY) }
        return false
    }

    /** One scan, pair or check at a time. */
    private fun job(block: suspend () -> Unit) {
        if (busy?.isActive == true) return
        busy = scope.launch { block() }
    }

    companion object {
        const val PORT_BUSY = "Another remote app (JioHome or AirMouse) is using the Wi‑Fi remote port. Close it and try again."
    }
}

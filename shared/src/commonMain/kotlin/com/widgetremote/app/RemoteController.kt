package com.widgetremote.app

import com.widgetremote.net.UdpLink
import com.widgetremote.net.isIpv4
import com.widgetremote.remote.PairResult
import com.widgetremote.remote.RemoteKey
import com.widgetremote.remote.TvProtocol
import com.widgetremote.remote.atv.AtvLink
import com.widgetremote.remote.atv.AtvMessages
import com.widgetremote.remote.atv.AtvPairing
import com.widgetremote.remote.atv.AtvSession
import com.widgetremote.remote.atv.AtvState
import com.widgetremote.remote.atv.AtvTransport
import com.widgetremote.store.DeviceKind
import com.widgetremote.store.DeviceStore
import com.widgetremote.store.SavedDevice
import com.widgetremote.store.toBox
import com.widgetremote.store.toDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class BoxStatus { NONE, CHECKING, ONLINE, OFFLINE }

/** A TV seen on the network (or typed in), not yet paired. */
data class Found(val kind: DeviceKind, val name: String, val host: String, val port: Int)

/** Pairing in progress. For an Android TV, [needsCode] means the TV is showing a code for the user to type. */
data class Pairing(val target: Found, val needsCode: Boolean = false, val busy: Boolean = true, val error: String? = null)

data class RemoteState(
    val devices: List<SavedDevice> = emptyList(),
    /** The active TV: what the remote controls. */
    val device: SavedDevice? = null,
    val status: BoxStatus = BoxStatus.NONE,
    val scanning: Boolean = false,
    val found: List<Found> = emptyList(),
    val pairing: Pairing? = null,
    /** What an Android TV reports (power, volume, front app); null for a Jio box. */
    val tv: AtvState? = null,
    val message: String? = null,
)

/**
 * What the screens show and do, for Jio boxes (UDP, [jio]) and Android TVs (TLS, [atv]). Platform code supplies
 * the link, store and transports, and is told when the saved TVs change ([onChanged]) so it can refresh widgets.
 */
class RemoteController(
    private val store: DeviceStore,
    private val link: UdpLink,
    private val jio: TvProtocol,
    private val atv: AtvTransport?,
    private val scope: CoroutineScope,
    private val onChanged: () -> Unit = {},
) {
    private val _state = MutableStateFlow(
        RemoteState(devices = store.all(), device = store.active()).let { it.copy(status = if (it.device == null) BoxStatus.NONE else BoxStatus.CHECKING) },
    )
    val state: StateFlow<RemoteState> = _state

    private var busy: Job? = null
    private var scanJob: Job? = null
    private val misses = HashMap<Pair<DeviceKind, String>, Int>()
    private var started = false

    // Android TV: the live control session, and a pairing waiting for its code.
    private val session = MutableStateFlow<AtvSession?>(null)
    private var sessionJob: Job? = null
    private var pairingLink: AtvLink? = null
    private var pairing: AtvPairing? = null

    /** The app came to the screen: listen, and check the active TV. */
    fun start() {
        started = true
        val device = _state.value.device ?: return
        if (device.kind == DeviceKind.JIO && !openLink()) return
        check()
    }

    fun stop() {
        started = false
        link.close()
        closeSession()
    }

    /** Is the active TV there? A Jio box is looked for at a new IP by its serial; an Android TV by its key. */
    fun check() {
        val device = _state.value.device ?: return
        when (device.kind) {
            DeviceKind.JIO -> job { checkJio(device) }
            DeviceKind.ANDROID_TV -> connect(device)
        }
    }

    /**
     * Looks for both kinds at once: Jio boxes by UDP broadcast, Android TVs by mDNS. The list stays up while it
     * searches: TVs keep their place, new ones are added at the end, and one is dropped only after it is missed by
     * [MISSES_TO_DROP] searches in a row (mDNS answers now and then go missing). Runs beside pairing, never during
     * code entry.
     */
    fun scan() {
        if (scanJob?.isActive == true || _state.value.pairing != null) return
        val jioReady = link.open()
        scanJob = scope.launch {
            _state.update { it.copy(scanning = true, message = null) }
            val seen = coroutineScope {
                val tvs = async { atv?.discover().orEmpty().map { Found(DeviceKind.ANDROID_TV, it.name, it.host, it.port) } }
                val boxes = async { if (jioReady) jio.scan().map { Found(DeviceKind.JIO, "Jio box", it, JIO_PORT) } else emptyList() }
                tvs.await() + boxes.await()
            }
            val key = { f: Found -> f.kind to f.host }
            val seenKeys = seen.map(key).toSet()
            val kept = _state.value.found.mapNotNull { old ->
                if (key(old) in seenKeys) { misses.remove(key(old)); seen.first { key(it) == key(old) } }
                else {
                    val n = (misses[key(old)] ?: 0) + 1
                    misses[key(old)] = n
                    old.takeIf { n < MISSES_TO_DROP }
                }
            }
            val found = kept + seen.filter { f -> kept.none { key(it) == key(f) } }
            _state.update {
                it.copy(scanning = false, found = found, message = when {
                    found.isNotEmpty() -> null
                    !jioReady -> PORT_BUSY
                    else -> "No TV found. Check the phone and the TV are on the same Wi‑Fi."
                })
            }
        }
    }

    /** Pairs with something from the scan. */
    fun pair(target: Found) {
        when (target.kind) {
            DeviceKind.JIO -> if (openLink()) job { pairJio(target.host) }
            DeviceKind.ANDROID_TV -> job { pairAtv(target, null) }
        }
    }

    /** Pairs with a typed IP: an Android TV if it answers on the pairing port, otherwise a Jio box. */
    fun pair(ip: String) {
        val target = ip.trim()
        if (!isIpv4(target)) return _state.update { it.copy(message = "“$ip” is not an IP address like 192.168.1.54") }
        job {
            val tv = Found(DeviceKind.ANDROID_TV, "Android TV", target, AtvMessages.REMOTE_PORT)
            _state.update { it.copy(pairing = Pairing(tv), message = null) }
            val open = atv?.open(target, AtvMessages.PAIRING_PORT, timeoutMs = PROBE_MS)
            if (open != null) return@job pairAtv(tv, open)
            _state.update { it.copy(pairing = null) }
            if (openLink()) pairJio(target)
        }
    }

    /** The code the Android TV shows. */
    fun submitCode(code: String) {
        val p = pairing ?: return
        val current = _state.value.pairing ?: return
        job {
            _state.update { it.copy(pairing = current.copy(busy = true, error = null)) }
            val step = runCatching { p.finish(code) }.getOrElse { AtvPairing.Step.Failed(it.message ?: "connection lost") }
            when (step) {
                AtvPairing.Step.Paired -> {
                    val fingerprint = pairingLink!!.fingerprint
                    endPairing()
                    val t = current.target
                    adopt(SavedDevice(fingerprint.take(16), DeviceKind.ANDROID_TV, t.name, t.host, t.port, secret = fingerprint))
                    check()
                }
                AtvPairing.Step.WrongCode ->
                    _state.update { it.copy(pairing = current.copy(busy = false, error = "That code doesn’t match. Check the TV and type it again.")) }
                is AtvPairing.Step.Failed, AtvPairing.Step.NeedsCode -> {
                    endPairing()
                    _state.update { it.copy(message = "Pairing stopped. Try again.") }
                }
            }
        }
    }

    fun cancelPairing() {
        busy?.cancel()
        endPairing()
    }

    /** Makes [id] the active TV. */
    fun select(id: String) {
        if (id == _state.value.device?.id) return
        store.setActive(id)
        closeSession()
        _state.update { it.copy(device = store.active(), status = BoxStatus.CHECKING, tv = null, message = null) }
        onChanged()
        if (started) start()
    }

    fun press(key: RemoteKey) {
        val device = _state.value.device ?: return
        when (device.kind) {
            DeviceKind.JIO -> scope.launch { jio.send(device.toBox(), key) }
            DeviceKind.ANDROID_TV -> scope.launch {
                if (sessionJob?.isActive != true) connect(device)
                val s = withTimeoutOrNull(KEY_WAIT_MS) { session.filterNotNull().first() } ?: return@launch
                if (s.awaitActive(KEY_WAIT_MS)) runCatching { s.press(key) }
            }
        }
    }

    /** Forgets [id] (the active TV by default); the next saved TV becomes active. */
    fun forget(id: String? = _state.value.device?.id) {
        id ?: return
        val wasActive = id == _state.value.device?.id
        if (wasActive) { busy?.cancel(); closeSession() }
        store.remove(id)
        _state.update {
            if (!wasActive) it.copy(devices = store.all())
            else RemoteState(devices = store.all(), device = store.active(), status = if (store.active() == null) BoxStatus.NONE else BoxStatus.CHECKING)
        }
        onChanged()
        if (wasActive && started && _state.value.device != null) start()
    }

    // ---- Jio ----

    private suspend fun checkJio(device: SavedDevice) {
        _state.update { it.copy(status = BoxStatus.CHECKING, message = null) }
        val box = device.toBox()
        if (jio.check(box)) return _state.update { it.copy(status = BoxStatus.ONLINE) }
        for (ip in jio.scan().filter { it != box.ip }) {
            if (jio.check(box.copy(ip = ip))) {
                store.save(device.copy(host = ip))
                _state.update { it.copy(devices = store.all(), device = store.active(), status = BoxStatus.ONLINE) }
                return onChanged()
            }
        }
        _state.update { it.copy(status = BoxStatus.OFFLINE, message = "Box not responding. Is it on and on this Wi‑Fi?") }
    }

    private suspend fun pairJio(ip: String) {
        _state.update { it.copy(pairing = Pairing(Found(DeviceKind.JIO, "Jio box", ip, JIO_PORT)), message = null) }
        val result = jio.pair(ip)
        _state.update { it.copy(pairing = null) }
        when (result) {
            is PairResult.Paired -> { adopt(result.box.toDevice()); _state.update { it.copy(status = BoxStatus.ONLINE) } }
            PairResult.Refused -> _state.update { it.copy(message = "The box refused the pairing. Try again.") }
            PairResult.NoAnswer -> _state.update { it.copy(message = "The box at $ip didn’t answer. Wake it and try again.") }
        }
    }

    // ---- Android TV ----

    private suspend fun pairAtv(target: Found, opened: AtvLink?) {
        val transport = atv ?: return
        endPairing()
        _state.update { it.copy(pairing = Pairing(target), message = null) }
        val link = opened ?: transport.open(target.host, AtvMessages.PAIRING_PORT)
        if (link == null) return _state.update { it.copy(pairing = null, message = "${target.name} didn’t answer. Is it on?") }
        pairingLink = link
        val p = AtvPairing(link, transport.clientKey, transport.clientName)
        pairing = p
        when (val step = runCatching { p.start() }.getOrElse { AtvPairing.Step.Failed(it.message ?: "connection lost") }) {
            AtvPairing.Step.NeedsCode -> _state.update { it.copy(pairing = Pairing(target, needsCode = true, busy = false)) }
            else -> {
                endPairing()
                _state.update { it.copy(message = (step as? AtvPairing.Step.Failed)?.why ?: "Pairing stopped. Try again.") }
            }
        }
    }

    private fun endPairing() {
        pairingLink?.close()
        pairingLink = null
        pairing = null
        _state.update { it.copy(pairing = null) }
    }

    /** Keeps a control session to [device] while the app is open; a few retries; a TV that moved is found by its key. */
    private fun connect(device: SavedDevice) {
        val transport = atv ?: return
        closeSession()
        sessionJob = scope.launch {
            var failures = 0
            while (failures < RETRIES) {
                _state.update { if (it.device?.id == device.id) it.copy(status = BoxStatus.CHECKING) else it }
                val link = transport.open(device.host, device.port, pin = device.secret) ?: findMoved(transport, device)
                if (link != null) {
                    val s = AtvSession(link)
                    session.value = s
                    val watch = launch { s.state.collect { tv -> _state.update { it.copy(tv = tv, status = if (tv.active) BoxStatus.ONLINE else it.status) } } }
                    runCatching { s.run() }
                    watch.cancel()
                    session.value = null
                    failures = 0
                    if (!started) return@launch
                } else failures++
                _state.update { it.copy(status = BoxStatus.OFFLINE) }
                delay(RETRY_MS * (failures + 1))
            }
            _state.update { it.copy(status = BoxStatus.OFFLINE, message = "${device.name} isn’t answering. Is it on and on this Wi‑Fi?") }
        }
    }

    private suspend fun findMoved(transport: AtvTransport, device: SavedDevice): AtvLink? {
        for (tv in transport.discover().filter { it.host != device.host }) {
            val link = transport.open(tv.host, tv.port, pin = device.secret) ?: continue
            store.save(device.copy(host = tv.host, port = tv.port))
            _state.update { it.copy(devices = store.all(), device = store.active()) }
            onChanged()
            return link
        }
        return null
    }

    private fun closeSession() {
        sessionJob?.cancel()
        sessionJob = null
        session.value?.close()
        session.value = null
    }

    /** Saves a newly paired TV and makes it the active one. */
    private fun adopt(device: SavedDevice) {
        store.save(device)
        store.setActive(device.id)
        closeSession()
        _state.update { it.copy(devices = store.all(), device = store.active(), tv = null, status = BoxStatus.CHECKING) }
        onChanged()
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
        const val JIO_PORT = 4445
        private const val PROBE_MS = 1500
        private const val KEY_WAIT_MS = 5000L
        private const val RETRIES = 3
        private const val RETRY_MS = 2000L
        const val MISSES_TO_DROP = 2
    }
}

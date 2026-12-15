package com.widgetremote.store

/** What kind of TV a saved device is, which says how to talk to it. */
enum class DeviceKind { JIO, ANDROID_TV }

/**
 * A paired TV.
 *  - Jio box: [id] is its serial, [secret] the pairing code it gave us, [port] 4445.
 *  - Android TV: [id] identifies the TV (its certificate's key), [secret] the pinned server key (hex), [port] 6466.
 */
data class SavedDevice(
    val id: String,
    val kind: DeviceKind,
    val name: String,
    val host: String,
    val port: Int,
    val secret: String = "",
)

/** Several paired TVs and which one is active (the one the app, tiles and default widget control). */
interface DeviceStore {
    fun all(): List<SavedDevice>
    fun active(): SavedDevice?
    fun get(id: String): SavedDevice? = all().firstOrNull { it.id == id }

    /** Adds or replaces (by [SavedDevice.id]). */
    fun save(device: SavedDevice)
    fun setActive(id: String)

    /** Forgets [id]; if it was active, the next saved device becomes active. */
    fun remove(id: String)
}

fun SavedBox.toDevice() = SavedDevice(id = serial.ifEmpty { ip }, kind = DeviceKind.JIO, name = "Jio box", host = ip, port = 4445, secret = code)

fun SavedDevice.toBox(): SavedBox {
    require(kind == DeviceKind.JIO) { "$kind is not a Jio box" }
    return SavedBox(ip = host, serial = if (id == host) "" else id, code = secret)
}

/** Kept in memory; tests and previews. */
class MemoryDeviceStore(initial: List<SavedDevice> = emptyList()) : DeviceStore {
    private val devices = LinkedHashMap<String, SavedDevice>().apply { initial.forEach { put(it.id, it) } }
    private var activeId: String? = initial.firstOrNull()?.id

    override fun all() = devices.values.toList()
    override fun active() = activeId?.let(devices::get)
    override fun save(device: SavedDevice) { devices[device.id] = device; if (activeId == null) activeId = device.id }
    override fun setActive(id: String) { if (id in devices) activeId = id }
    override fun remove(id: String) {
        devices.remove(id)
        if (activeId == id) activeId = devices.keys.firstOrNull()
    }
}

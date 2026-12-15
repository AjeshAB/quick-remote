package com.widgetremote.store

import android.content.Context

/**
 * The paired TVs in SharedPreferences ("widgetremote", which the widget also reads). On first use the single Jio
 * box saved by earlier versions (boxIp / boxSerial / boxCode) becomes the first device, and stays active.
 */
class AndroidDeviceStore(context: Context) : DeviceStore {
    private val prefs = context.applicationContext.getSharedPreferences("widgetremote", Context.MODE_PRIVATE)

    init { migrate() }

    override fun all(): List<SavedDevice> = ids().mapNotNull(::read)

    override fun active(): SavedDevice? = prefs.getString(ACTIVE, null)?.let(::read) ?: all().firstOrNull()

    override fun save(device: SavedDevice) {
        val ids = ids().toMutableList().apply { if (device.id !in this) add(device.id) }
        prefs.edit()
            .putString(IDS, ids.joinToString(SEP))
            .putString(key(device.id, "kind"), device.kind.name)
            .putString(key(device.id, "name"), device.name)
            .putString(key(device.id, "host"), device.host)
            .putInt(key(device.id, "port"), device.port)
            .putString(key(device.id, "secret"), device.secret)
            .apply { if (prefs.getString(ACTIVE, null) == null) putString(ACTIVE, device.id) }
            .apply()
    }

    override fun setActive(id: String) { if (id in ids()) prefs.edit().putString(ACTIVE, id).apply() }

    override fun remove(id: String) {
        val ids = ids() - id
        prefs.edit().apply {
            putString(IDS, ids.joinToString(SEP))
            FIELDS.forEach { remove(key(id, it)) }
            if (prefs.getString(ACTIVE, null) == id) { if (ids.isEmpty()) remove(ACTIVE) else putString(ACTIVE, ids.first()) }
        }.apply()
    }

    private fun ids(): List<String> = prefs.getString(IDS, null)?.split(SEP)?.filter { it.isNotEmpty() }.orEmpty()

    private fun read(id: String): SavedDevice? {
        val kind = prefs.getString(key(id, "kind"), null)?.let { runCatching { DeviceKind.valueOf(it) }.getOrNull() } ?: return null
        return SavedDevice(
            id = id, kind = kind,
            name = prefs.getString(key(id, "name"), null).orEmpty(),
            host = prefs.getString(key(id, "host"), null) ?: return null,
            port = prefs.getInt(key(id, "port"), 0),
            secret = prefs.getString(key(id, "secret"), null).orEmpty(),
        )
    }

    private fun migrate() {
        if (prefs.contains(IDS)) return
        val ip = prefs.getString("boxIp", null)
        val code = prefs.getString("boxCode", null)
        if (ip == null || code == null) { prefs.edit().putString(IDS, "").apply(); return }
        save(SavedBox(ip, prefs.getString("boxSerial", "").orEmpty(), code).toDevice())
    }

    private fun key(id: String, field: String) = "dev.$id.$field"

    private companion object {
        const val IDS = "devices"
        const val ACTIVE = "activeDevice"
        const val SEP = "|"
        val FIELDS = listOf("kind", "name", "host", "port", "secret")
    }
}

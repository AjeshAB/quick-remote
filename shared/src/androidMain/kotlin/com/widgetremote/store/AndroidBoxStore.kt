package com.widgetremote.store

import android.content.Context
import com.widgetremote.remote.jio.JioMessages
import java.util.UUID

/** The saved box in SharedPreferences. The widget reads the same prefs. */
class AndroidBoxStore(context: Context) : BoxStore {
    private val prefs = context.applicationContext.getSharedPreferences("widgetremote", Context.MODE_PRIVATE)

    override fun load(): SavedBox? {
        val ip = prefs.getString(IP, null) ?: return null
        val code = prefs.getString(CODE, null) ?: return null
        return SavedBox(ip, prefs.getString(SERIAL, "").orEmpty(), code)
    }

    override fun save(box: SavedBox) {
        prefs.edit().putString(IP, box.ip).putString(SERIAL, box.serial).putString(CODE, box.code).apply()
    }

    override fun clear() {
        prefs.edit().remove(IP).remove(SERIAL).remove(CODE).apply()
    }

    override val clientName: String
        get() = prefs.getString(CLIENT, null)
            ?: JioMessages.clientName(UUID.randomUUID().toString().take(8)).also { prefs.edit().putString(CLIENT, it).apply() }

    private companion object {
        const val IP = "boxIp"
        const val SERIAL = "boxSerial"
        const val CODE = "boxCode"
        const val CLIENT = "client"
    }
}

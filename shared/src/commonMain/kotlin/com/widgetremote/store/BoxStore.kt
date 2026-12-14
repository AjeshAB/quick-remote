package com.widgetremote.store

/** A paired box: where it is and the pairing code it gave us. */
data class SavedBox(val ip: String, val serial: String, val code: String)

interface BoxStore {
    fun load(): SavedBox?
    fun save(box: SavedBox)
    fun clear()

    /** This phone's name to the box, made once and kept. */
    val clientName: String
}

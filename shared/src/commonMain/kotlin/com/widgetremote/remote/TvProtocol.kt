package com.widgetremote.remote

import com.widgetremote.store.SavedBox

sealed class PairResult {
    data class Paired(val box: SavedBox) : PairResult()
    data object Refused : PairResult()
    data object NoAnswer : PairResult()
}

/** One way of talking to a TV box over Wi‑Fi. v1 has only the Jio box. */
interface TvProtocol {
    /** IPs of the boxes that answer on this Wi‑Fi. */
    suspend fun scan(): List<String>

    suspend fun pair(ip: String): PairResult

    /** True when [box] still answers and still accepts our pairing. */
    suspend fun check(box: SavedBox): Boolean

    suspend fun send(box: SavedBox, key: RemoteKey)
}

package com.widgetremote.ui

import android.content.Context

/** Light or dark, for the app and the widget. [SYSTEM] follows the phone. */
enum class ThemeMode(val label: String) { SYSTEM("System default"), LIGHT("Light"), DARK("Dark") }

/** How the app's remote is placed: at the bottom for one thumb, or the classic tall remote in the middle. */
enum class RemoteMode(val label: String) { ONE_HAND("One hand"), CENTERED("Centered") }

/** Where the chosen [ThemeMode] and [RemoteMode] are kept. */
object Appearance {
    private const val PREFS = "widgetremote"
    private const val KEY = "theme"

    fun load(context: Context): ThemeMode =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM

    fun save(context: Context, mode: ThemeMode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, mode.name).apply()
    }

    fun loadRemote(context: Context): RemoteMode =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(REMOTE, null)
            ?.let { runCatching { RemoteMode.valueOf(it) }.getOrNull() } ?: RemoteMode.ONE_HAND

    fun saveRemote(context: Context, mode: RemoteMode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(REMOTE, mode.name).apply()
    }

    private const val REMOTE = "remote"
}

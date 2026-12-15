package com.widgetremote.ui

import android.content.Context

/** Light or dark, for the app and the widget. [SYSTEM] follows the phone. */
enum class ThemeMode(val label: String) { SYSTEM("System default"), LIGHT("Light"), DARK("Dark") }

/** Where the chosen [ThemeMode] is kept. */
object Appearance {
    private const val PREFS = "widgetremote"
    private const val KEY = "theme"

    fun load(context: Context): ThemeMode =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM

    fun save(context: Context, mode: ThemeMode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, mode.name).apply()
    }
}

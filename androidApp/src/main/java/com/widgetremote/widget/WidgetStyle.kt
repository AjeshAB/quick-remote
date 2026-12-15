package com.widgetremote.widget

import android.content.Context
import com.widgetremote.ui.ThemeMode

/** One widget's own look, set from its Customize screen. [theme] null follows the app's theme. */
data class WidgetStyle(val theme: ThemeMode? = null, val transparent: Boolean = false, val status: Boolean = true) {
    companion object {
        private const val PREFS = "widgetremote_widgets"

        fun load(context: Context, appWidgetId: Int): WidgetStyle {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return WidgetStyle(
                theme = p.getString("$appWidgetId.theme", null)?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() },
                transparent = p.getBoolean("$appWidgetId.transparent", false),
                status = p.getBoolean("$appWidgetId.status", true),
            )
        }

        fun save(context: Context, appWidgetId: Int, style: WidgetStyle) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("$appWidgetId.theme", style.theme?.name)
                .putBoolean("$appWidgetId.transparent", style.transparent)
                .putBoolean("$appWidgetId.status", style.status)
                .apply()
        }

        fun delete(context: Context, appWidgetIds: IntArray) {
            val e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            for (id in appWidgetIds) e.remove("$id.theme").remove("$id.transparent").remove("$id.status")
            e.apply()
        }
    }
}

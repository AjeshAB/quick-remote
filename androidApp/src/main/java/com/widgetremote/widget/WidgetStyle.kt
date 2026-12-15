package com.widgetremote.widget

import android.content.Context
import com.widgetremote.ui.ThemeMode

/** The widget's background and key style. */
enum class WidgetBackground(val label: String) { METAL("Metal"), GLASS("Glass"), DOT("Dot") }

/**
 * One widget's own look and TV, set from its Customize screen. [theme] null follows the app's theme (Metal only);
 * [device] null follows the app's active TV.
 */
data class WidgetStyle(
    val theme: ThemeMode? = null,
    val background: WidgetBackground = WidgetBackground.METAL,
    val status: Boolean = true,
    val device: String? = null,
) {
    companion object {
        private const val PREFS = "widgetremote_widgets"

        fun load(context: Context, appWidgetId: Int): WidgetStyle {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val background = p.getString("$appWidgetId.background", null)
                ?.let { runCatching { WidgetBackground.valueOf(it) }.getOrNull() }
                ?: if (p.getBoolean("$appWidgetId.transparent", false)) WidgetBackground.GLASS else WidgetBackground.METAL
            return WidgetStyle(
                theme = p.getString("$appWidgetId.theme", null)?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() },
                background = background,
                status = p.getBoolean("$appWidgetId.status", true),
                device = p.getString("$appWidgetId.device", null),
            )
        }

        fun save(context: Context, appWidgetId: Int, style: WidgetStyle) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("$appWidgetId.theme", style.theme?.name)
                .putString("$appWidgetId.background", style.background.name)
                .remove("$appWidgetId.transparent")
                .putBoolean("$appWidgetId.status", style.status)
                .putString("$appWidgetId.device", style.device)
                .apply()
        }

        fun delete(context: Context, appWidgetIds: IntArray) {
            val e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            for (id in appWidgetIds) {
                e.remove("$id.theme").remove("$id.background").remove("$id.transparent").remove("$id.status").remove("$id.device")
            }
            e.apply()
        }
    }
}

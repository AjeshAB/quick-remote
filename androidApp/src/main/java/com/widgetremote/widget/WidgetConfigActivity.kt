package com.widgetremote.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.widgetremote.ui.Appearance
import com.widgetremote.ui.LocalRemote
import com.widgetremote.ui.MetalBackground
import com.widgetremote.ui.MonoTheme
import com.widgetremote.ui.PillButton
import com.widgetremote.store.AndroidDeviceStore
import com.widgetremote.ui.ThemeMode
import com.widgetremote.ui.ToggleTabs

/**
 * A widget's Customize screen: the launcher opens it from the widget's long-press menu (One UI, Nothing OS,
 * Pixel and others show it because the widget is "reconfigurable"). Theme, background, status line and TV, per widget.
 */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        // Leaving without Done keeps the widget as it was.
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))

        setContent {
            var style by remember { mutableStateOf(WidgetStyle.load(this, id)) }
            MonoTheme(style.theme ?: Appearance.load(this)) {
                MetalBackground {
                    val ink = LocalRemote.current.ink
                    Column(
                        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Customize widget", style = MaterialTheme.typography.headlineSmall, color = ink)
                        Text("Applies to this widget only.", style = MaterialTheme.typography.bodyMedium, color = ink.copy(alpha = 0.6f))
                        Spacer(Modifier.height(16.dp))
                        Label(if (style.background == WidgetBackground.METAL) "Theme" else "Theme (for Metal)")
                        val themes = listOf(null) + ThemeMode.entries
                        ToggleTabs(
                            listOf("App", "System", "Light", "Dark"), themes.indexOf(style.theme),
                            { style = style.copy(theme = themes[it]) },
                        )
                        Spacer(Modifier.height(12.dp))
                        Label("Background")
                        ToggleTabs(WidgetBackground.entries.map { it.label }, style.background.ordinal, { style = style.copy(background = WidgetBackground.entries[it]) })
                        Spacer(Modifier.height(12.dp))
                        Label("Status line")
                        ToggleTabs(listOf("Show", "Hide"), if (style.status) 0 else 1, { style = style.copy(status = it == 0) })
                        // Which TV the keys go to: the app's active TV, or always one TV (two widgets, two TVs).
                        val devices = remember { AndroidDeviceStore(this@WidgetConfigActivity).all() }
                        if (devices.size > 1) {
                            Spacer(Modifier.height(12.dp))
                            Label("TV")
                            val choices = listOf<String?>(null) + devices.map { it.id }
                            ToggleTabs(
                                listOf("Active") + devices.map { it.name },
                                choices.indexOf(style.device).coerceAtLeast(0),
                                { style = style.copy(device = choices[it]) },
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            PillButton("Cancel", { finish() }, Modifier.weight(1f))
                            PillButton("Done", {
                                WidgetStyle.save(this@WidgetConfigActivity, id, style)
                                WifiWatch.refresh(this@WidgetConfigActivity) { runOnUiThread { finish() } }
                            }, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Label(text: String) = Text(
        text, Modifier.padding(start = 4.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelLarge, color = LocalRemote.current.ink.copy(alpha = 0.6f),
    )
}

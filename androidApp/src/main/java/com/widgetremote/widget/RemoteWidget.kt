package com.widgetremote.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.SizeMode
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartService
import androidx.glance.appwidget.action.actionStartActivity as startActivityIntent
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.widgetremote.MainActivity
import com.widgetremote.R
import com.widgetremote.remote.RemoteKey
import com.widgetremote.store.AndroidBoxStore
import com.widgetremote.store.SavedBox
import com.widgetremote.ui.icon
import com.widgetremote.ui.label

/**
 * The home screen remote on a 4-column grid (each key a circle 25% of the width): status row with Power, a ring
 * D-pad with OK, a volume rocker, and Back / Home / Play‑pause / Mute. Each key starts [KeyService], which sends it over Wi‑Fi, so it works with the app closed.
 * The status shows when the phone is off Wi‑Fi (kept current by [WifiWatch]). With no box saved, a tap opens the app.
 */
class RemoteWidget : GlanceAppWidget() {
    // Exact: draw for the widget's real size, so the keys grow with it instead of leaving empty space.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val box = AndroidBoxStore(context).load()
        val wifi = WifiWatch.connected(context)
        provideContent { Content(box, wifi) }
    }

    /**
     * A 4-column grid: every key is a circle in a cell 25% of the width. Rows: status + Power, the D-pad (3 x 3
     * cells) beside the volume rocker (1 x 3), then Back / Home / Play‑pause / Mute. Five rows tall in all.
     */
    @Composable
    private fun Content(box: SavedBox?, wifi: Boolean) {
        val context = LocalContext.current
        val size = LocalSize.current
        val cell = minOf((size.width - PAD * 2) / 4, (size.height - PAD * 2) / 5)
        val key = cell * 0.84f
        val openApp = actionStartActivity<MainActivity>(actionParametersOf(CONNECT to (box == null)))
        val tap = { k: RemoteKey -> if (box == null) openApp else actionStartService(KeyService.intent(context, k), isForegroundService = true) }

        Column(
            GlanceModifier.fillMaxSize().background(BACKGROUND).cornerRadius(28.dp).padding(PAD),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val (dot, status, statusTap) = when {
                box == null -> Triple(GREY, "Not set up · tap to connect", openApp)
                !wifi -> Triple(RED, "Wi‑Fi off · disconnected", startActivityIntent(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))
                else -> Triple(GREEN, "Jio box · ${box.ip}", openApp)
            }
            Row(GlanceModifier.width(cell * 4).height(cell), verticalAlignment = Alignment.CenterVertically) {
                Row(GlanceModifier.width(cell * 3).clickable(statusTap).padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(GlanceModifier.size(8.dp).cornerRadius(4.dp).background(dot)) {}
                    Spacer(GlanceModifier.width(6.dp))
                    Text(status, style = TextStyle(color = if (box != null && !wifi) RED else MUTED, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                }
                Cell(cell) { Key(RemoteKey.POWER, tap, key) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                DPad(tap, cell)
                Box(GlanceModifier.width(cell).height(cell * 3), contentAlignment = Alignment.Center) { Rocker(tap, key, cell * 3 * 0.94f) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                for (k in listOf(RemoteKey.BACK, RemoteKey.HOME, RemoteKey.PLAY_PAUSE, RemoteKey.MUTE)) Cell(cell) { Key(k, tap, key) }
            }
        }
    }

    /** One grid cell, its content centred. */
    @Composable
    private fun Cell(cell: Dp, content: @Composable () -> Unit) =
        Box(GlanceModifier.size(cell), contentAlignment = Alignment.Center) { content() }

    /** A ring 3 cells wide: chevrons in the edge cells, a grooved OK in the centre cell. */
    @Composable
    private fun DPad(tap: (RemoteKey) -> Action, cell: Dp) {
        val ring = cell * 3 * 0.94f
        Box(GlanceModifier.size(cell * 3), contentAlignment = Alignment.Center) {
            Box(GlanceModifier.size(ring).background(ImageProvider(R.drawable.widget_key)).cornerRadius(ring / 2), contentAlignment = Alignment.Center) {
                val part = ring / 3
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Arrow(RemoteKey.UP, tap, part)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Arrow(RemoteKey.LEFT, tap, part)
                        val ok = part * 1.1f
                        Box(
                            GlanceModifier.size(ok).background(ImageProvider(R.drawable.widget_ok)).cornerRadius(ok / 2).clickable(tap(RemoteKey.OK)),
                            contentAlignment = Alignment.Center,
                        ) { Text("OK", style = TextStyle(color = CONTENT, fontWeight = FontWeight.Bold, fontSize = (ok.value * 0.27f).sp)) }
                        Arrow(RemoteKey.RIGHT, tap, part)
                    }
                    Arrow(RemoteKey.DOWN, tap, part)
                }
            }
        }
    }

    @Composable
    private fun Arrow(key: RemoteKey, tap: (RemoteKey) -> Action, part: Dp) {
        Box(GlanceModifier.size(part).cornerRadius(part / 2).clickable(tap(key)), contentAlignment = Alignment.Center) {
            Image(ImageProvider(key.icon()!!), key.label(), GlanceModifier.size(part * 0.6f), colorFilter = ColorFilter.tint(CONTENT))
        }
    }

    /** Volume rocker one key wide: + on top, − below. */
    @Composable
    private fun Rocker(tap: (RemoteKey) -> Action, width: Dp, height: Dp) {
        Column(
            GlanceModifier.width(width).height(height).background(ImageProvider(R.drawable.widget_rocker)).cornerRadius(width / 2),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RockerEnd(RemoteKey.VOL_UP, tap, width, height * 0.42f)
            Text("VOL", style = TextStyle(color = CONTENT, fontSize = 9.sp, fontWeight = FontWeight.Medium))
            RockerEnd(RemoteKey.VOL_DOWN, tap, width, height * 0.42f)
        }
    }

    @Composable
    private fun RockerEnd(key: RemoteKey, tap: (RemoteKey) -> Action, width: Dp, height: Dp) {
        Box(GlanceModifier.width(width).height(height).clickable(tap(key)), contentAlignment = Alignment.Center) {
            Image(ImageProvider(key.icon()!!), key.label(), GlanceModifier.size(width * 0.5f), colorFilter = ColorFilter.tint(CONTENT))
        }
    }

    /** A round gradient key filling most of its cell. */
    @Composable
    private fun Key(key: RemoteKey, tap: (RemoteKey) -> Action, size: Dp) {
        Box(
            GlanceModifier.size(size).background(ImageProvider(R.drawable.widget_key)).cornerRadius(size / 2).clickable(tap(key)),
            contentAlignment = Alignment.Center,
        ) {
            Image(ImageProvider(key.icon()!!), key.label(), GlanceModifier.size(size * 0.5f), colorFilter = ColorFilter.tint(CONTENT))
        }
    }

    companion object {
        private val PAD = 12.dp
        private val CONNECT = ActionParameters.Key<Boolean>(MainActivity.EXTRA_CONNECT)

        private val BACKGROUND = ColorProvider(day = Color.White, night = Color.Black)
        private val MUTED = ColorProvider(day = Color(0xFF5E5E5E), night = Color(0xFFB0B0B0))
        private val CONTENT = ColorProvider(day = Color.White, night = Color.Black)
        private val GREEN = ColorProvider(day = Color(0xFF2E7D32), night = Color(0xFF4CAF50))
        private val RED = ColorProvider(day = Color(0xFFD32F2F), night = Color(0xFFFF6B6B))
        private val GREY = ColorProvider(day = Color(0xFF9E9E9E), night = Color(0xFF6E6E6E))

        /** Redraw every widget (after the saved box or the Wi‑Fi changes). */
        suspend fun refresh(context: Context) = RemoteWidget().updateAll(context)

        /** Ask the launcher to add the widget. */
        fun requestPin(context: Context) {
            val manager = context.getSystemService(AppWidgetManager::class.java)
            if (manager?.isRequestPinAppWidgetSupported == true) {
                manager.requestPinAppWidget(ComponentName(context, RemoteWidgetReceiver::class.java), null, null)
            } else {
                Toast.makeText(context, "Long-press the home screen → Widgets → WidgetRemote", Toast.LENGTH_LONG).show()
            }
        }
    }
}

class RemoteWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RemoteWidget()

    // A widget placed (or the launcher refreshing it) re-arms the Wi‑Fi watch, e.g. after a reboot.
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WifiWatch.arm(context)
    }
}

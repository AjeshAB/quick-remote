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
import androidx.glance.unit.ColorProvider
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
 * The home screen remote. Its layout follows the widget's size (see [Content]): keys are circles filling a grid
 * cell, a ring D-pad with OK, and a volume rocker. Each key starts [KeyService], which sends it over Wi‑Fi, so it works with the app closed.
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
     * Picks the layout that gives the biggest keys for the widget's shape (each key a circle filling its cell):
     *  - tall:  4 columns x 5 rows: status + Power, D-pad (3x3) + volume rocker, Back / Home / Play / Mute
     *  - wide:  5 columns x 3 rows under a status strip with Mute + Power: D-pad, rocker, Back / Home / Play
     *  - small: the D-pad alone under a status strip with Power
     */
    @Composable
    private fun Content(box: SavedBox?, wifi: Boolean) {
        val context = LocalContext.current
        val size = LocalSize.current
        val w = size.width - PAD * 2
        val h = size.height - PAD * 2
        val tall = minOf(w / 4, h / 5)
        val wide = minOf(w / 5, h / 3.7f)
        val small = minOf(w / 3, h / 3.7f)
        val openApp = actionStartActivity<MainActivity>(actionParametersOf(CONNECT to (box == null)))
        val tap = { k: RemoteKey -> if (box == null) openApp else actionStartService(KeyService.intent(context, k), isForegroundService = true) }
        val status = status(box, wifi, openApp)

        Column(
            GlanceModifier.fillMaxSize().background(BACKGROUND).cornerRadius(28.dp).padding(PAD),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                maxOf(tall, wide) < MIN_CELL -> {
                    Strip(status, small * 3, small * 0.7f, tap, RemoteKey.POWER)
                    DPad(tap, small)
                }
                wide > tall -> {
                    Strip(status, wide * 5, wide * 0.7f, tap, RemoteKey.MUTE, RemoteKey.POWER)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DPad(tap, wide)
                        Box(GlanceModifier.width(wide).height(wide * 3), contentAlignment = Alignment.Center) { Rocker(tap, wide * 0.84f, wide * 3 * 0.94f) }
                        Column {
                            for (k in listOf(RemoteKey.BACK, RemoteKey.HOME, RemoteKey.PLAY_PAUSE)) Cell(wide) { Key(k, tap, wide * 0.84f) }
                        }
                    }
                }
                else -> {
                    Strip(status, tall * 4, tall, tap, RemoteKey.POWER)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DPad(tap, tall)
                        Box(GlanceModifier.width(tall).height(tall * 3), contentAlignment = Alignment.Center) { Rocker(tap, tall * 0.84f, tall * 3 * 0.94f) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        for (k in listOf(RemoteKey.BACK, RemoteKey.HOME, RemoteKey.PLAY_PAUSE, RemoteKey.MUTE)) Cell(tall) { Key(k, tap, tall * 0.84f) }
                    }
                }
            }
        }
    }

    private class Status(val dot: ColorProvider, val text: String, val color: ColorProvider, val action: Action)

    private fun status(box: SavedBox?, wifi: Boolean, openApp: Action) = when {
        box == null -> Status(GREY, "Not set up · tap to connect", MUTED, openApp)
        !wifi -> Status(RED, "Wi‑Fi off · disconnected", RED,
            startActivityIntent(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))
        else -> Status(GREEN, "Jio box · ${box.ip}", MUTED, openApp)
    }

    /** The status line, with [keys] as round buttons at its right end, each a square [height] wide. */
    @Composable
    private fun Strip(status: Status, width: Dp, height: Dp, tap: (RemoteKey) -> Action, vararg keys: RemoteKey) {
        Row(GlanceModifier.width(width).height(height), verticalAlignment = Alignment.CenterVertically) {
            Row(GlanceModifier.width(width - height * keys.size).clickable(status.action).padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(GlanceModifier.size(8.dp).cornerRadius(4.dp).background(status.dot)) {}
                Spacer(GlanceModifier.width(6.dp))
                Text(status.text, style = TextStyle(color = status.color, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
            }
            for (k in keys) Cell(height) { Key(k, tap, minOf(height * 0.84f, 44.dp)) }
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
        private val MIN_CELL = 44.dp // below this, only the D-pad fits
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

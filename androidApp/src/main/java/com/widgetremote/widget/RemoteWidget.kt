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
 * The home screen remote: status row with Power, a ring D-pad with OK, a volume rocker, and Back / Home /
 * Play‑pause / Mute. Each key starts [KeyService], which sends it over Wi‑Fi, so it works with the app closed.
 * The status shows when the phone is off Wi‑Fi (kept current by [WifiWatch]). With no box saved, a tap opens the app.
 */
class RemoteWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val box = AndroidBoxStore(context).load()
        val wifi = WifiWatch.connected(context)
        provideContent { Content(box, wifi) }
    }

    @Composable
    private fun Content(box: SavedBox?, wifi: Boolean) {
        val context = LocalContext.current
        val openApp = actionStartActivity<MainActivity>(actionParametersOf(CONNECT to (box == null)))
        val tap = { key: RemoteKey -> if (box == null) openApp else actionStartService(KeyService.intent(context, key), isForegroundService = true) }

        Column(
            GlanceModifier.fillMaxSize().background(BACKGROUND).cornerRadius(28.dp).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Status, and Power at the top right like a real remote.
            val (dot, status, statusTap) = when {
                box == null -> Triple(GREY, "Not set up · tap to connect", openApp)
                !wifi -> Triple(RED, "Wi‑Fi off · disconnected", startActivityIntent(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))
                else -> Triple(GREEN, "Jio box · ${box.ip}", openApp)
            }
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(GlanceModifier.defaultWeight().clickable(statusTap), verticalAlignment = Alignment.CenterVertically) {
                    Box(GlanceModifier.size(8.dp).cornerRadius(4.dp).background(dot)) {}
                    Spacer(GlanceModifier.width(6.dp))
                    Text(status, style = TextStyle(color = if (box != null && !wifi) RED else MUTED, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                }
                Key(RemoteKey.POWER, tap, 36.dp, 18.dp)
            }
            Spacer(GlanceModifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                DPad(tap)
                Spacer(GlanceModifier.width(12.dp))
                Rocker(tap)
            }
            Spacer(GlanceModifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                listOf(RemoteKey.BACK, RemoteKey.HOME, RemoteKey.PLAY_PAUSE, RemoteKey.MUTE).forEachIndexed { i, key ->
                    if (i > 0) Spacer(GlanceModifier.width(10.dp))
                    Key(key, tap, 40.dp, 20.dp)
                }
            }
        }
    }

    /** A ring with four chevrons around a grooved OK button. */
    @Composable
    private fun DPad(tap: (RemoteKey) -> Action) {
        Box(
            GlanceModifier.size(140.dp).background(ImageProvider(R.drawable.widget_key)).cornerRadius(70.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Arrow(RemoteKey.UP, tap)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Arrow(RemoteKey.LEFT, tap)
                    Box(
                        GlanceModifier.size(56.dp).background(ImageProvider(R.drawable.widget_ok)).cornerRadius(28.dp).clickable(tap(RemoteKey.OK)),
                        contentAlignment = Alignment.Center,
                    ) { Text("OK", style = TextStyle(color = CONTENT, fontWeight = FontWeight.Bold, fontSize = 15.sp)) }
                    Arrow(RemoteKey.RIGHT, tap)
                }
                Arrow(RemoteKey.DOWN, tap)
            }
        }
    }

    @Composable
    private fun Arrow(key: RemoteKey, tap: (RemoteKey) -> Action) {
        Box(GlanceModifier.size(42.dp).cornerRadius(21.dp).clickable(tap(key)), contentAlignment = Alignment.Center) {
            Image(ImageProvider(key.icon()!!), key.label(), GlanceModifier.size(28.dp), colorFilter = ColorFilter.tint(CONTENT))
        }
    }

    /** Volume rocker: + on top, − below. */
    @Composable
    private fun Rocker(tap: (RemoteKey) -> Action) {
        Column(
            GlanceModifier.width(44.dp).height(140.dp).background(ImageProvider(R.drawable.widget_rocker)).cornerRadius(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RockerEnd(RemoteKey.VOL_UP, tap)
            Text("VOL", style = TextStyle(color = CONTENT, fontSize = 9.sp, fontWeight = FontWeight.Medium))
            RockerEnd(RemoteKey.VOL_DOWN, tap)
        }
    }

    @Composable
    private fun RockerEnd(key: RemoteKey, tap: (RemoteKey) -> Action) {
        Box(GlanceModifier.width(44.dp).height(62.dp).clickable(tap(key)), contentAlignment = Alignment.Center) {
            Image(ImageProvider(key.icon()!!), key.label(), GlanceModifier.size(22.dp), colorFilter = ColorFilter.tint(CONTENT))
        }
    }

    /** A round gradient key: black with white icons by day, white with black at night. */
    @Composable
    private fun Key(key: RemoteKey, tap: (RemoteKey) -> Action, size: Dp, icon: Dp) {
        Box(
            GlanceModifier.size(size).background(ImageProvider(R.drawable.widget_key)).cornerRadius(size / 2).clickable(tap(key)),
            contentAlignment = Alignment.Center,
        ) {
            Image(ImageProvider(key.icon()!!), key.label(), GlanceModifier.size(icon), colorFilter = ColorFilter.tint(CONTENT))
        }
    }

    companion object {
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

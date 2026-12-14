package com.widgetremote.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.layout.Box
import androidx.glance.text.FontWeight
import androidx.compose.ui.unit.sp
import com.widgetremote.ui.icon
import com.widgetremote.ui.label
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.widgetremote.MainActivity
import com.widgetremote.net.UdpOnce
import com.widgetremote.remote.RemoteKey
import com.widgetremote.remote.jio.JioMessages
import com.widgetremote.store.AndroidBoxStore
import com.widgetremote.store.SavedBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The home screen remote. Each tap sends one UDP packet to the saved box straight from the widget,
 * so it works with the app closed. With no box saved, a tap opens the app.
 */
class RemoteWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val box = AndroidBoxStore(context).load()
        provideContent { GlanceTheme { Content(box) } }
    }

    @Composable
    private fun Content(box: SavedBox?) {
        val open = actionStartActivity<MainActivity>(actionParametersOf(CONNECT to (box == null)))
        Column(
            GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(24.dp).padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (box == null) "Not connected · tap to set up" else "Jio box · ${box.ip}",
                GlanceModifier.clickable(open).padding(bottom = 4.dp),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                maxLines = 1,
            )
            val tap = { key: RemoteKey -> if (box == null) open else press(key) }
            Keys(tap, RemoteKey.POWER, RemoteKey.UP, RemoteKey.MUTE)
            Keys(tap, RemoteKey.LEFT, RemoteKey.OK, RemoteKey.RIGHT)
            Keys(tap, RemoteKey.BACK, RemoteKey.DOWN, RemoteKey.HOME)
            Keys(tap, RemoteKey.VOL_DOWN, RemoteKey.PLAY_PAUSE, RemoteKey.VOL_UP)
        }
    }

    @Composable
    private fun Keys(tap: (RemoteKey) -> Action, vararg keys: RemoteKey) {
        Row(GlanceModifier.padding(top = 4.dp)) {
            keys.forEachIndexed { i, key ->
                if (i > 0) Spacer(GlanceModifier.width(6.dp))
                KeyButton(key, tap(key))
            }
        }
    }

    /** A round key: OK is the primary colour with text, the rest an icon on a tonal circle. */
    @Composable
    private fun KeyButton(key: RemoteKey, action: Action) {
        val ok = key == RemoteKey.OK
        val bg = when {
            ok -> GlanceTheme.colors.primary
            key == RemoteKey.POWER -> GlanceTheme.colors.errorContainer
            else -> GlanceTheme.colors.secondaryContainer
        }
        val fg = when {
            ok -> GlanceTheme.colors.onPrimary
            key == RemoteKey.POWER -> GlanceTheme.colors.onErrorContainer
            else -> GlanceTheme.colors.onSecondaryContainer
        }
        Box(
            GlanceModifier.size(48.dp).cornerRadius(24.dp).background(bg).clickable(action),
            contentAlignment = Alignment.Center,
        ) {
            val icon = key.icon()
            if (icon == null) Text(key.label(), style = TextStyle(color = fg, fontWeight = FontWeight.Bold, fontSize = 14.sp))
            else Image(ImageProvider(icon), key.label(), GlanceModifier.size(24.dp), colorFilter = ColorFilter.tint(fg))
        }
    }

    companion object {
        internal val KEY = ActionParameters.Key<String>("key")
        private val CONNECT = ActionParameters.Key<Boolean>(MainActivity.EXTRA_CONNECT)

        private fun press(key: RemoteKey) = actionRunCallback<SendKey>(actionParametersOf(KEY to key.name))

        /** Redraw every widget after the saved box changes. */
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

/** A widget button: one KEYCODE packet to the saved box, from a throwaway socket. */
class SendKey : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val key = parameters[RemoteWidget.KEY]?.let { runCatching { RemoteKey.valueOf(it) }.getOrNull() } ?: return
        val store = AndroidBoxStore(context)
        val box = store.load() ?: return
        withContext(Dispatchers.IO) {
            UdpOnce.send(box.ip, JioMessages.PORT, JioMessages.key(store.clientName, box.code, key))
        }
    }
}

class RemoteWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RemoteWidget()
}

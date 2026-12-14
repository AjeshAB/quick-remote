package com.widgetremote.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.Button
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
import androidx.glance.layout.height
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
        Column(
            GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(20.dp).padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                if (box == null) "Not connected · tap to set up" else "Jio box · ${box.ip}",
                GlanceModifier.clickable(actionStartActivity<MainActivity>()).padding(4.dp),
                style = TextStyle(color = GlanceTheme.colors.onSurface),
            )
            val tap = { key: RemoteKey -> if (box == null) actionStartActivity<MainActivity>() else press(key) }
            Keys(tap, RemoteKey.POWER to "⏻", RemoteKey.UP to "▲", RemoteKey.MUTE to "🔇")
            Keys(tap, RemoteKey.LEFT to "◀", RemoteKey.OK to "OK", RemoteKey.RIGHT to "▶")
            Keys(tap, RemoteKey.BACK to "↩", RemoteKey.DOWN to "▼", RemoteKey.HOME to "⌂")
            Keys(tap, RemoteKey.VOL_DOWN to "−", RemoteKey.PLAY_PAUSE to "⏯", RemoteKey.VOL_UP to "+")
        }
    }

    @Composable
    private fun Keys(tap: (RemoteKey) -> Action, vararg keys: Pair<RemoteKey, String>) {
        Row(GlanceModifier.padding(top = 4.dp)) {
            keys.forEachIndexed { i, (key, label) ->
                if (i > 0) Spacer(GlanceModifier.width(4.dp))
                Button(label, tap(key), GlanceModifier.width(56.dp).height(44.dp))
            }
        }
    }

    companion object {
        internal val KEY = ActionParameters.Key<String>("key")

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

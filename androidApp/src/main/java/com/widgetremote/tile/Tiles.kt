package com.widgetremote.tile

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import androidx.core.content.ContextCompat
import com.widgetremote.R
import com.widgetremote.remote.RemoteKey
import com.widgetremote.store.AndroidBoxStore
import com.widgetremote.widget.KeyService

/**
 * Quick Settings tiles, Android's control center. [RemoteTile] opens the mini remote over the current app; the key
 * tiles send one key each through [KeyService], like the widget. With no box saved, any tile opens the app to connect.
 */
class RemoteTile : TileService() {
    override fun onStartListening() = qsTile.show(this, subtitle = boxSubtitle(this))
    override fun onClick() = openActivity(this, MiniRemoteActivity::class.java)
}

abstract class KeyTile(private val key: RemoteKey) : TileService() {
    override fun onStartListening() = qsTile.show(this, subtitle = boxSubtitle(this))

    override fun onClick() {
        if (AndroidBoxStore(this).load() == null) return openActivity(this, MiniRemoteActivity::class.java)
        // A tile tap counts as the user's own action, so the short foreground service may start; if the phone
        // refuses anyway, open the mini remote instead so the press isn't lost silently.
        runCatching { ContextCompat.startForegroundService(this, KeyService.intent(this, key)) }
            .onFailure { Log.w("WidgetRemote", "tile key ${key.name}: $it"); openActivity(this, MiniRemoteActivity::class.java) }
    }
}

class PlayPauseTile : KeyTile(RemoteKey.PLAY_PAUSE)
class MuteTile : KeyTile(RemoteKey.MUTE)
class PowerTile : KeyTile(RemoteKey.POWER)

/** "Jio box" when one is saved, "Not set up" otherwise (shown under the tile's name on Android 10+). */
private fun boxSubtitle(context: Context) = if (AndroidBoxStore(context).load() != null) "Jio box" else "Not set up"

private fun Tile?.show(context: Context, subtitle: String) {
    this ?: return
    state = if (AndroidBoxStore(context).load() != null) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) this.subtitle = subtitle
    updateTile()
}

/** Opens an activity from a tile and closes the Quick Settings panel. */
private fun TileService.openActivity(context: Context, activity: Class<*>) {
    val intent = Intent(context, activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (Build.VERSION.SDK_INT >= 34) {
        startActivityAndCollapse(PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    } else {
        @Suppress("DEPRECATION") startActivityAndCollapse(intent)
    }
}

/** Asks the system to add the TV Remote tile to Quick Settings (Android 13+); false when it can't be asked. */
fun requestRemoteTile(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < 33) return false
    val bar = context.getSystemService(android.app.StatusBarManager::class.java) ?: return false
    bar.requestAddTileService(
        ComponentName(context, RemoteTile::class.java), "TV Remote",
        Icon.createWithResource(context, R.drawable.ic_tv), context.mainExecutor,
    ) {}
    return true
}

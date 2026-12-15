package com.widgetremote.tile

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.core.content.ContextCompat
import com.widgetremote.MainActivity
import com.widgetremote.remote.RemoteKey
import com.widgetremote.store.AndroidDeviceStore
import com.widgetremote.widget.KeyService

/**
 * Runs an app shortcut (long-press the app icon, or one pinned to the home screen) without showing anything:
 * a key shortcut sends that key through [KeyService], like the widget; with no box saved it opens the app to connect.
 */
class ShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val key = intent?.data?.lastPathSegment?.let { runCatching { RemoteKey.valueOf(it) }.getOrNull() }
        when {
            AndroidDeviceStore(this).active() == null ->
                startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_CONNECT, true))
            key != null -> ContextCompat.startForegroundService(this, KeyService.intent(this, key))
        }
        finish()
    }

    companion object {
        private const val QUICK_REMOTE = "com.widgetremote.QuickRemote"

        /** The "Quick Remote" app-list entry, for gestures that open an app (side button double press, back tap). */
        fun quickRemoteShown(context: Context) = context.packageManager.getComponentEnabledSetting(ComponentName(context.packageName, QUICK_REMOTE)) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED

        fun showQuickRemote(context: Context, show: Boolean) = context.packageManager.setComponentEnabledSetting(
            ComponentName(context.packageName, QUICK_REMOTE),
            if (show) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
    }
}

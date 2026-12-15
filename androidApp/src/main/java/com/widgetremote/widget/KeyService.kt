package com.widgetremote.widget

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.widgetremote.R
import com.widgetremote.net.UdpOnce
import com.widgetremote.remote.RemoteKey
import com.widgetremote.remote.jio.JioMessages
import com.widgetremote.store.AndroidBoxStore
import com.widgetremote.store.AndroidDeviceStore
import com.widgetremote.store.DeviceKind
import java.util.concurrent.Executors

/**
 * Sends a widget key to the box. Android 16's background network firewall blocks an app that is not on screen
 * (APP_BACKGROUND), so a plain widget broadcast loses network a few minutes after the app leaves the screen.
 * A widget tap may start a foreground service, and a foreground service is let through: so each tap starts this
 * short service, which sends the key and stops itself a few seconds after the last tap.
 *
 * A Jio box gets one UDP packet per key; an Android TV gets the key over a TLS session ([AtvKeys]) that stays open
 * until the service stops, so a burst of taps pays for one handshake.
 */
class KeyService : Service() {
    private val sender = Executors.newSingleThreadExecutor() // keys leave in the order they were tapped
    private val main = Handler(Looper.getMainLooper())
    private val idle = Runnable { stopSelf() }
    private var atv = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE else 0
        runCatching { ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), type) }
            .onFailure { Log.w(TAG, "startForeground failed: $it") }

        val key = intent?.getStringExtra(EXTRA_KEY)?.let { runCatching { RemoteKey.valueOf(it) }.getOrNull() }
        val devices = AndroidDeviceStore(this)
        val box = intent?.getStringExtra(EXTRA_DEVICE)?.let(devices::get) ?: devices.active()
        // Send first: vibration and the widget's lit key follow, so they never delay the key.
        val wifi = WifiWatch.connected(this)
        if (wifi && key != null && box != null) when (box.kind) {
            DeviceKind.JIO -> {
                val message = JioMessages.key(AndroidBoxStore(this).clientName, box.secret, key)
                sender.execute { send(box.host, message) }
            }
            DeviceKind.ANDROID_TV -> { atv = true; AtvKeys.send(this, box, key) }
        }
        if (wifi != lastWifi) { lastWifi = wifi; WifiWatch.refresh(this) } // the widget shows the change at once
        // A click for each key; a double buzz when it can't go anywhere. Runs after startForeground: Android
        // ignores touch vibrations from apps in the background.
        if (key != null && box != null) {
            buzz(if (wifi) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_DOUBLE_CLICK)
            WidgetPress.flash(this, key)
        }
        if (!wifi) Toast.makeText(this, "Phone isn’t on Wi‑Fi. Connect to the TV’s Wi‑Fi", Toast.LENGTH_SHORT).show()
        main.removeCallbacks(idle)
        main.postDelayed(idle, if (atv) ATV_IDLE_MS else IDLE_MS)
        return START_NOT_STICKY
    }

    /** The firewall opens a moment after the service starts: retry briefly instead of dropping the key. */
    private fun send(ip: String, message: String) {
        repeat(RETRIES) { attempt ->
            if (UdpOnce.send(ip, JioMessages.PORT, message)) return
            if (attempt == 0) Log.i(TAG, "network not ready yet, retrying")
            Thread.sleep(RETRY_GAP_MS)
        }
        Log.w(TAG, "gave up sending to $ip")
    }

    private fun buzz(effect: Int) {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java)?.defaultVibrator
            else @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
        if (vibrator?.hasVibrator() != true) return
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                vibrator.vibrate(VibrationEffect.createPredefined(effect), VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
            } else {
                vibrator.vibrate(VibrationEffect.createPredefined(effect))
            }
        }.onFailure { Log.w(TAG, "vibrate: $it") }
    }

    // Short services may run 3 minutes at most; we stop long before, but end cleanly if ever reached.
    override fun onTimeout(startId: Int) = stopSelf()

    override fun onDestroy() {
        main.removeCallbacks(idle)
        AtvKeys.close()
        sender.shutdown()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification() = NotificationCompat.Builder(this, channel())
        .setSmallIcon(R.drawable.ic_tv)
        .setContentTitle("Sending to your TV")
        .setSilent(true)
        .setPriority(NotificationCompat.PRIORITY_MIN)
        .build()

    private fun channel(): String {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Widget remote", NotificationManager.IMPORTANCE_MIN)
            )
        }
        return CHANNEL
    }

    companion object {
        private const val TAG = "WidgetRemote"
        private const val CHANNEL = "widget"
        private const val NOTIFICATION_ID = 1
        private const val EXTRA_KEY = "key"
        private const val IDLE_MS = 4000L
        private const val ATV_IDLE_MS = 10_000L // keeps the TLS session warm between taps
        private const val EXTRA_DEVICE = "device"
        private const val RETRIES = 50
        private const val RETRY_GAP_MS = 30L

        /** What the widget last showed, so a tap redraws it only when Wi‑Fi changed. */
        @Volatile private var lastWifi: Boolean? = null

        /**
         * The intent a key starts, for [device] (a saved TV's id) or the active TV when null. The data URI keeps one
         * PendingIntent per key and TV.
         */
        fun intent(context: Context, key: RemoteKey, device: String? = null): Intent =
            Intent(context, KeyService::class.java)
                .setData(Uri.parse("widgetremote://key/${key.name}" + (device?.let { "/$it" } ?: "")))
                .putExtra(EXTRA_KEY, key.name)
                .apply { if (device != null) putExtra(EXTRA_DEVICE, device) }
    }
}

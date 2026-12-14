package com.widgetremote.widget

import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Keeps the widget's Wi‑Fi status current without a running app. Android does not wake an app when Wi‑Fi drops,
 * so the widget is redrawn: when Wi‑Fi comes up (a PendingIntent network callback), on every widget tap, when the
 * app opens, and every ~15 minutes (a periodic job).
 */
object WifiWatch {
    private const val TAG = "WidgetRemote"
    private const val JOB_ID = 42
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** True when the phone has a Wi‑Fi network up. */
    fun connected(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        @Suppress("DEPRECATION")
        return cm.allNetworks.any { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
    }

    /** Arm the Wi‑Fi callback and the periodic check. Safe to call often: both replace earlier ones. */
    fun arm(context: Context) {
        val app = context.applicationContext
        runCatching {
            val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pi = PendingIntent.getBroadcast(app, 0, Intent(app, WifiReceiver::class.java), flags)
            app.getSystemService(ConnectivityManager::class.java).registerNetworkCallback(request, pi)
        }.onFailure { Log.w(TAG, "network callback: $it") }
        runCatching {
            val js = app.getSystemService(JobScheduler::class.java)
            if (js.getPendingJob(JOB_ID) == null) js.schedule(
                JobInfo.Builder(JOB_ID, ComponentName(app, WidgetCheckJob::class.java))
                    .setPeriodic(15 * 60 * 1000L)
                    .build()
            )
        }.onFailure { Log.w(TAG, "job: $it") }
    }

    /** Redraw the widget off the main thread; [done] runs after. */
    fun refresh(context: Context, done: () -> Unit = {}) {
        val app = context.applicationContext
        scope.launch { runCatching { RemoteWidget.refresh(app) }; done() }
    }
}

/** Wi‑Fi came up: show the widget as connected again. */
class WifiReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        WifiWatch.refresh(context) { pending.finish() }
    }
}

/** Every ~15 minutes: catch a Wi‑Fi drop nobody tapped the widget after. */
class WidgetCheckJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        WifiWatch.refresh(this) { jobFinished(params, false) }
        return true
    }

    override fun onStopJob(params: JobParameters) = false
}

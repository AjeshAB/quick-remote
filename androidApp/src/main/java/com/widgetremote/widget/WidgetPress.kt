package com.widgetremote.widget

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.widgetremote.remote.RemoteKey

/**
 * The widget's press feedback. A widget can't animate, so a press redraws it with that key lit (the D-pad side,
 * OK, a key or a volume half, as in the app), and [LIT_MS] later redraws it back.
 */
object WidgetPress {
    private const val LIT_MS = 260L
    private val main = Handler(Looper.getMainLooper())
    private val clear = Runnable { key = null; redraw?.let(WifiWatch::refresh) }
    private var redraw: Context? = null

    /** The key drawn pressed right now, or null. */
    var key by mutableStateOf<RemoteKey?>(null)
        private set

    fun flash(context: Context, pressed: RemoteKey) {
        redraw = context.applicationContext
        main.removeCallbacks(clear)
        key = pressed
        WifiWatch.refresh(context)
        main.postDelayed(clear, LIT_MS)
    }
}

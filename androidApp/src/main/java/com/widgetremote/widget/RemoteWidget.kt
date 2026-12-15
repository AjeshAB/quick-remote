package com.widgetremote.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import androidx.glance.unit.ColorProvider
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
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
import com.widgetremote.ui.BODY_CORNER
import com.widgetremote.ui.continuousRoundRect
import com.widgetremote.ui.label

/**
 * The home screen remote, styled as a silver remote with matte-black keys. Its layout follows the widget's size
 * (see [Content]). Each key starts [KeyService], which sends it over Wi‑Fi, so it works with the app closed.
 * The status shows when the phone is off Wi‑Fi (kept current by [WifiWatch]). With no box saved, a tap opens the app.
 */
class RemoteWidget : GlanceAppWidget() {
    // Exact: draw for the widget's real size, so the keys grow with it instead of leaving empty space.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Read inside the content: each update() recomposes it, so the box, Wi‑Fi and pressed key stay current.
        provideContent { Content(AndroidBoxStore(context).load(), WifiWatch.connected(context), WidgetPress.key) }
    }

    /**
     * A silver remote body with matte-black keys, sized to the widget. [c] is one key cell; the layout with the
     * bigger keys wins:
     *  - tall:  D-pad on top, then Back | Home, Play | volume, Mute | volume (2 columns)
     *  - wide:  D-pad on the left, the same 2-column keys on the right
     *  - small: the D-pad alone
     * Every layout has a status strip on top with Power at its right, like a real remote.
     */
    @Composable
    private fun Content(box: SavedBox?, wifi: Boolean, pressed: RemoteKey?) {
        val context = LocalContext.current
        val size = LocalSize.current
        // The silver body fills the whole widget; only a thin inner margin (INSET cells a side) around the keys.
        val w = size.width
        val h = size.height
        val tall = minOf(w / (2f + 2 * INSET), h / (6.1f + 2 * INSET))
        val wide = minOf(w / (4.2f + 2 * INSET), h / (3.8f + 2 * INSET))
        val small = minOf(w / (2f + 2 * INSET), h / (2.85f + 2 * INSET))
        val openApp = actionStartActivity<MainActivity>(actionParametersOf(CONNECT to (box == null)))
        val tap = { k: RemoteKey -> if (box == null) openApp else actionStartService(KeyService.intent(context, k), isForegroundService = true) }
        val status = status(box, wifi, openApp)
        down = pressed

        run {
            when {
                maxOf(tall, wide) < MIN_CELL -> Body(small) {
                    Strip(status, small * 2, small, tap)
                    Spacer(GlanceModifier.height(small * 0.15f))
                    DPad(tap, small * 2)
                }
                wide > tall -> Body(wide) {
                    Strip(status, wide * 4.2f, wide, tap)
                    Spacer(GlanceModifier.height(wide * 0.1f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(GlanceModifier.width(wide * 2).height(wide * 3), contentAlignment = Alignment.Center) { DPad(tap, wide * 2) }
                        Spacer(GlanceModifier.width(wide * 0.2f))
                        Keys(tap, wide)
                    }
                }
                else -> Body(tall) {
                    Strip(status, tall * 2, tall, tap)
                    Spacer(GlanceModifier.height(tall * 0.15f))
                    DPad(tap, tall * 2)
                    Spacer(GlanceModifier.height(tall * 0.25f))
                    Keys(tap, tall)
                }
            }
        }
    }

    /** The key drawn pressed in this composition (set from [WidgetPress] at the top of [Content]). */
    private var down: RemoteKey? = null

    /**
     * The silver body: fills the widget edge to edge, keys centred in it. Widgets can only clip plain round corners,
     * so the body is drawn as an image at the widget's size with continuous corners of [BODY_CORNER].
     */
    @Composable
    private fun Body(c: Dp, content: @Composable () -> Unit) {
        val context = LocalContext.current
        val size = LocalSize.current
        val body = remember(size) { bodyImage(context, size.width, size.height, BODY_CORNER) }
        Column(
            GlanceModifier.fillMaxSize().background(ImageProvider(body)).padding(c * INSET),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
    }

    /** Brushed silver with a fine edge, in a continuous-corner outline. */
    private fun bodyImage(context: Context, width: Dp, height: Dp, radius: Dp): Bitmap {
        val d = context.resources.displayMetrics.density
        val w = (width.value * d).toInt().coerceAtLeast(1)
        val h = (height.value * d).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val inset = d / 2 // keep the 1dp edge inside the image
        val path = continuousRoundRect(w - 2 * inset, h - 2 * inset, radius.value * d).apply { offset(inset, inset) }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, h.toFloat(),
                intArrayOf(0xFFF4F4F5.toInt(), 0xFFD9DADC.toInt(), 0xFFA9AAAE.toInt()), null, Shader.TileMode.CLAMP)
        }
        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = d; color = 0x33000000 }
        canvas.drawPath(path, fill)
        canvas.drawPath(path, edge)
        return bitmap
    }

    /** Back | Home, Play | volume, Mute | volume: two columns, three rows. */
    @Composable
    private fun Keys(tap: (RemoteKey) -> Action, c: Dp) {
        val key = c * 0.82f
        Row {
            Column {
                Cell(c) { Key(RemoteKey.BACK, R.drawable.wi_back, tap, key) }
                Cell(c) { Key(RemoteKey.PLAY_PAUSE, R.drawable.wi_play_pause, tap, key) }
                Cell(c) { Key(RemoteKey.MUTE, R.drawable.wi_mute, tap, key) }
            }
            Column {
                Cell(c) { Key(RemoteKey.HOME, R.drawable.wi_home, tap, key) }
                Box(GlanceModifier.width(c).height(c * 2), contentAlignment = Alignment.Center) { Rocker(tap, key, c * 1.82f) }
            }
        }
    }

    private class Status(val dot: ColorProvider, val short: String, val long: String, val action: Action)

    private fun status(box: SavedBox?, wifi: Boolean, openApp: Action) = when {
        box == null -> Status(GREY, "Not set up", "Not set up · tap to connect", openApp)
        !wifi -> Status(RED, "Wi‑Fi off", "Wi‑Fi off · disconnected",
            startActivityIntent(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))
        else -> Status(GREEN, "Connected", "Jio box · ${box.ip}", openApp)
    }

    /** The status light and text, with the small outlined Power button at the right. */
    @Composable
    private fun Strip(status: Status, width: Dp, c: Dp, tap: (RemoteKey) -> Action) {
        val power = c * 0.55f
        val textWidth = width - power - 8.dp
        Row(GlanceModifier.width(width).height(c * 0.7f), verticalAlignment = Alignment.CenterVertically) {
            Row(GlanceModifier.width(textWidth).clickable(status.action).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(GlanceModifier.size(6.dp).cornerRadius(3.dp).background(status.dot)) {}
                Spacer(GlanceModifier.width(6.dp))
                Text(
                    if (textWidth > 150.dp) status.long else status.short,
                    style = TextStyle(color = INK, fontSize = 11.sp, fontWeight = FontWeight.Medium), maxLines = 1,
                )
            }
            Spacer(GlanceModifier.width(8.dp))
            Box(
                GlanceModifier.size(power).background(ImageProvider(R.drawable.wr_power)).cornerRadius(power / 2).clickable(tap(RemoteKey.POWER))
                    .semantics { contentDescription = "Power" },
                contentAlignment = Alignment.Center,
            ) { Image(ImageProvider(R.drawable.wi_power), null, GlanceModifier.size(power * 0.6f)) }
        }
    }

    /** One grid cell, its content centred. */
    @Composable
    private fun Cell(c: Dp, content: @Composable () -> Unit) =
        Box(GlanceModifier.size(c), contentAlignment = Alignment.Center) { content() }

    /** Black clickpad: a ring with a white dot at each direction around a darker centre (OK); the pressed part lights. */
    @Composable
    private fun DPad(tap: (RemoteKey) -> Action, d: Dp) {
        val context = LocalContext.current
        val lit = down?.takeIf { it in PAD_KEYS }
        val pad = remember(d, lit) { padImage(context, d, lit) }
        Box(GlanceModifier.size(d), contentAlignment = Alignment.Center) {
            Image(ImageProvider(pad), null, GlanceModifier.size(d))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Zone(RemoteKey.UP, tap, d * 0.5f, d * 0.25f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Zone(RemoteKey.LEFT, tap, d * 0.25f, d * 0.5f)
                    Zone(RemoteKey.OK, tap, d * 0.5f, d * 0.5f)
                    Zone(RemoteKey.RIGHT, tap, d * 0.25f, d * 0.5f)
                }
                Zone(RemoteKey.DOWN, tap, d * 0.5f, d * 0.25f)
            }
        }
    }

    /** The clickpad as drawn in the app: ring, dots, darker centre; the [lit] side or centre a shade lighter. */
    private fun padImage(context: Context, size: Dp, lit: RemoteKey?): Bitmap {
        val density = context.resources.displayMetrics.density
        val px = (size.value * density).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val r = px / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = 0xFF1C1C1E.toInt(); canvas.drawCircle(r, r, r, paint)
        if (lit != null && lit != RemoteKey.OK) {
            val start = when (lit) { RemoteKey.RIGHT -> -45f; RemoteKey.DOWN -> 45f; RemoteKey.LEFT -> 135f; else -> 225f }
            val ring = r * 0.5f
            val mid = r - ring / 2
            paint.style = Paint.Style.STROKE; paint.strokeWidth = ring; paint.color = 0x24FFFFFF
            canvas.drawArc(r - mid, r - mid, r + mid, r + mid, start, 90f, false, paint)
            paint.style = Paint.Style.FILL
        }
        paint.color = 0xFFFFFFFF.toInt()
        val dot = 2f * density
        for ((dx, dy) in listOf(0f to -1f, 0f to 1f, -1f to 0f, 1f to 0f)) canvas.drawCircle(r + dx * r * 0.8f, r + dy * r * 0.8f, dot, paint)
        paint.color = if (lit == RemoteKey.OK) 0xFF3A3A3C.toInt() else 0xFF121214.toInt()
        canvas.drawCircle(r, r, r * 0.5f, paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = density; paint.color = 0xFF2E2E31.toInt()
        canvas.drawCircle(r, r, r * 0.5f, paint)
        return bitmap
    }

    /** A direction's tap area on the ring, marked by a small white dot. */
    @Composable
    private fun Zone(key: RemoteKey, tap: (RemoteKey) -> Action, width: Dp, height: Dp) {
        Box(
            GlanceModifier.width(width).height(height).clickable(tap(key)).semantics { contentDescription = key.label() },
            contentAlignment = Alignment.Center,
        ) {}
    }

    /** Tall black volume pill: + on top, − below. */
    @Composable
    private fun Rocker(tap: (RemoteKey) -> Action, width: Dp, height: Dp) {
        Column(
            GlanceModifier.width(width).height(height).background(ImageProvider(R.drawable.wr_rocker)).cornerRadius(width / 2),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            for ((key, icon) in listOf(RemoteKey.VOL_UP to R.drawable.wi_plus, RemoteKey.VOL_DOWN to R.drawable.wi_minus)) {
                Box(
                    GlanceModifier.width(width).height(height / 2).background(if (key == down) PRESSED else CLEAR)
                        .clickable(tap(key)).semantics { contentDescription = key.label() },
                    contentAlignment = Alignment.Center,
                ) { Image(ImageProvider(icon), null, GlanceModifier.size(width * 0.42f)) }
            }
        }
    }

    /** A flat matte-black round key with a thin white icon. */
    @Composable
    private fun Key(key: RemoteKey, icon: Int, tap: (RemoteKey) -> Action, size: Dp) {
        Box(
            GlanceModifier.size(size).background(ImageProvider(if (key == down) R.drawable.wr_key_down else R.drawable.wr_key)).cornerRadius(size / 2).clickable(tap(key))
                .semantics { contentDescription = key.label() },
            contentAlignment = Alignment.Center,
        ) { Image(ImageProvider(icon), null, GlanceModifier.size(size * 0.42f)) }
    }

    companion object {
        private const val INSET = 0.1f // inner margin, in key cells
        private val MIN_CELL = 40.dp // below this, only the D-pad fits

        private val INK = ColorProvider(Color(0xFF3A3A3C))
        private val PRESSED = ColorProvider(Color(0x33FFFFFF))
        private val CLEAR = ColorProvider(Color.Transparent)
        private val PAD_KEYS = setOf(RemoteKey.UP, RemoteKey.DOWN, RemoteKey.LEFT, RemoteKey.RIGHT, RemoteKey.OK)
        private val GREEN = ColorProvider(Color(0xFF34C759))
        private val RED = ColorProvider(Color(0xFFFF3B30))
        private val GREY = ColorProvider(Color(0xFF8E8E93))
        private val CONNECT = ActionParameters.Key<Boolean>(MainActivity.EXTRA_CONNECT)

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

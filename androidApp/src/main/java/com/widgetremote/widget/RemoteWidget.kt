package com.widgetremote.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.glance.appwidget.GlanceAppWidgetManager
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
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.widgetremote.MainActivity
import com.widgetremote.R
import com.widgetremote.remote.RemoteKey
import com.widgetremote.store.AndroidDeviceStore
import com.widgetremote.store.SavedDevice
import com.widgetremote.ui.Appearance
import com.widgetremote.ui.BODY_CORNER
import com.widgetremote.ui.ThemeMode
import androidx.glance.color.ColorProvider as DayNight
import com.widgetremote.ui.label

/**
 * The home screen remote, styled as a silver remote with matte-black keys. Its layout follows the widget's size
 * (see [Content]). Each key starts [KeyService], which sends it over Wi‑Fi, so it works with the app closed.
 * The status shows when the phone is off Wi‑Fi (kept current by [WifiWatch]). With no TV saved, a tap opens the app.
 * Each widget follows the app's active TV, or the TV picked in its Customize screen.
 */
class RemoteWidget : GlanceAppWidget() {
    // Exact: draw for the widget's real size, so the keys grow with it instead of leaving empty space.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Read inside the content: each update() recomposes it, so the box, Wi‑Fi and pressed key stay current.
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            // Reading the version makes each refresh() recompose this content; without a state read here, Glance
            // skips it and the widget keeps its old style, TV and Wi‑Fi until the next key press.
            @Suppress("UNUSED_VARIABLE") val v = version.intValue
            // This widget's own Customize choices; its theme follows the app's unless set.
            val style = WidgetStyle.load(context, appWidgetId)
            val look = when (style.background) {
                WidgetBackground.GLASS -> Look.GLASS
                WidgetBackground.DOT -> Look.DOT
                WidgetBackground.METAL -> Look.of(style.theme ?: Appearance.load(context))
            }
            CompositionLocalProvider(LocalWidget provides Styled(look, style)) {
                val devices = AndroidDeviceStore(context)
                val device = style.device?.let(devices::get) ?: devices.active()
                Content(device, style.device?.takeIf { devices.get(it) != null }, WifiWatch.connected(context), WidgetPress.key)
            }
        }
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
    private fun Content(box: SavedDevice?, pinned: String?, wifi: Boolean, pressed: RemoteKey?) {
        val context = LocalContext.current
        val size = LocalSize.current
        // The silver body fills the whole widget; only a thin inner margin (INSET cells a side) around the keys.
        val w = size.width
        val h = size.height
        val tall = minOf(w / (2f + 2 * INSET), h / (6.1f + 2 * INSET))
        val wide = minOf(w / (4.2f + 2 * INSET), h / (3.8f + 2 * INSET))
        val small = minOf(w / (2f + 2 * INSET), h / (2.85f + 2 * INSET))
        val openApp = actionStartActivity<MainActivity>(actionParametersOf(CONNECT to (box == null)))
        val tap = { k: RemoteKey -> if (box == null) openApp else actionStartService(KeyService.intent(context, k, pinned), isForegroundService = true) }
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

    /** This widget's look (light, dark or follow the phone), from [LocalWidget]. */
    private val look: Look @Composable get() = LocalWidget.current.look

    /** The key drawn pressed in this composition (set from [WidgetPress] at the top of [Content]). */
    private var down: RemoteKey? = null

    /** The silver body: fills the widget edge to edge, keys centred in it. A drawable, so redraws stay cheap. */
    @Composable
    private fun Body(c: Dp, content: @Composable () -> Unit) {
        Column(
            (if (look.body == 0) GlanceModifier.fillMaxSize() // glass: keys straight on the wallpaper
            else GlanceModifier.fillMaxSize().background(ImageProvider(look.body)).cornerRadius(BODY_CORNER)).padding(c * INSET),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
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

    private fun status(box: SavedDevice?, wifi: Boolean, openApp: Action) = when {
        box == null -> Status(GREY, "Not set up", "Not set up · tap to connect", openApp)
        !wifi -> Status(RED, "Wi‑Fi off", "Wi‑Fi off · disconnected",
            startActivityIntent(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))
        else -> Status(GREEN, box.name.takeIf { it.length <= 14 } ?: "Connected", "${box.name} · ${box.host}", openApp)
    }

    /** The status light and text, with the small outlined Power button at the right. */
    @Composable
    private fun Strip(status: Status, width: Dp, c: Dp, tap: (RemoteKey) -> Action) {
        val power = c * 0.55f
        val textWidth = width - power - 8.dp
        Row(GlanceModifier.width(width).height(c * 0.7f), verticalAlignment = Alignment.CenterVertically) {
            if (!LocalWidget.current.style.status) Spacer(GlanceModifier.width(textWidth)) // status line hidden
            else Row(
                GlanceModifier.width(textWidth).clickable(status.action, NO_RIPPLE).padding(start = 4.dp)
                    .semantics { contentDescription = "Status: ${status.long}" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(GlanceModifier.size(6.dp).cornerRadius(3.dp).background(status.dot)) {}
                Spacer(GlanceModifier.width(6.dp))
                Text(
                    (if (textWidth > 150.dp) status.long else status.short).let { if (look.mono) it.uppercase() else it },
                    style = TextStyle(
                        color = look.ink, fontSize = 11.sp, fontWeight = FontWeight.Medium,
                        fontFamily = if (look.mono) FontFamily.Monospace else null,
                    ),
                    maxLines = 1,
                )
            }
            Spacer(GlanceModifier.width(8.dp))
            Box(
                GlanceModifier.size(power).background(ImageProvider(look.power)).cornerRadius(power / 2).clickable(tap(RemoteKey.POWER), NO_RIPPLE)
                    .semantics { contentDescription = "Power" },
                contentAlignment = Alignment.Center,
            ) { Image(ImageProvider(look.powerIcon), null, GlanceModifier.size(power * 0.6f)) }
        }
    }

    /** One grid cell, its content centred. */
    @Composable
    private fun Cell(c: Dp, content: @Composable () -> Unit) =
        Box(GlanceModifier.size(c), contentAlignment = Alignment.Center) { content() }

    /** Black clickpad: a ring with a white dot at each direction around a darker centre (OK); the pressed part lights. */
    @Composable
    private fun DPad(tap: (RemoteKey) -> Action, d: Dp) {
        val pads = look.pads // plain, up, down, left, right, OK lit
        val pad = when (down) {
            RemoteKey.UP -> pads[1]
            RemoteKey.DOWN -> pads[2]
            RemoteKey.LEFT -> pads[3]
            RemoteKey.RIGHT -> pads[4]
            RemoteKey.OK -> pads[5]
            else -> pads[0]
        }
        Column(
            GlanceModifier.size(d).background(ImageProvider(pad)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Zone(RemoteKey.UP, tap, d * 0.5f, d * 0.25f)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Zone(RemoteKey.LEFT, tap, d * 0.25f, d * 0.5f)
                Zone(RemoteKey.OK, tap, d * 0.5f, d * 0.5f)
                Zone(RemoteKey.RIGHT, tap, d * 0.25f, d * 0.5f)
            }
            Zone(RemoteKey.DOWN, tap, d * 0.5f, d * 0.25f)
        }
    }

    /** A direction's tap area on the ring, marked by a small white dot. */
    @Composable
    private fun Zone(key: RemoteKey, tap: (RemoteKey) -> Action, width: Dp, height: Dp) {
        Box(
            GlanceModifier.width(width).height(height).clickable(tap(key), NO_RIPPLE).semantics { contentDescription = key.label() },
            contentAlignment = Alignment.Center,
        ) {}
    }

    /** Tall black volume pill: + on top, − below. */
    @Composable
    private fun Rocker(tap: (RemoteKey) -> Action, width: Dp, height: Dp) {
        Column(
            GlanceModifier.width(width).height(height).background(ImageProvider(look.rocker)).cornerRadius(width / 2),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            for ((key, icon) in listOf(RemoteKey.VOL_UP to R.drawable.wi_plus, RemoteKey.VOL_DOWN to R.drawable.wi_minus)) {
                Box(
                    GlanceModifier.width(width).height(height / 2).background(if (key == down) look.rockerDown else CLEAR)
                        .clickable(tap(key), NO_RIPPLE).semantics { contentDescription = key.label() },
                    contentAlignment = Alignment.Center,
                ) { Image(ImageProvider(icon), null, GlanceModifier.size(width * 0.42f)) }
            }
        }
    }

    /** A flat matte-black round key with a thin white icon. */
    @Composable
    private fun Key(key: RemoteKey, icon: Int, tap: (RemoteKey) -> Action, size: Dp) {
        Box(
            GlanceModifier.size(size).background(ImageProvider(if (key == down) look.keyDown else look.key)).cornerRadius(size / 2).clickable(tap(key), NO_RIPPLE)
                .semantics { contentDescription = key.label() },
            contentAlignment = Alignment.Center,
        ) { Image(ImageProvider(icon), null, GlanceModifier.size(size * 0.42f)) }
    }

    companion object {
        private const val INSET = 0.1f // inner margin, in key cells
        private val MIN_CELL = 40.dp // below this, only the D-pad fits

        private val CLEAR = ColorProvider(Color.Transparent)
        private val NO_RIPPLE = R.drawable.wr_no_ripple // keys light up themselves; no default ripple
        private val GREEN = ColorProvider(Color(0xFF34C759))
        private val RED = ColorProvider(Color(0xFFFF3B30))
        private val GREY = ColorProvider(Color(0xFF8E8E93))
        private val CONNECT = ActionParameters.Key<Boolean>(MainActivity.EXTRA_CONNECT)

        /** Bumped by [refresh]; read by the content so it recomposes with what changed. */
        private val version = mutableIntStateOf(0)

        /** Redraw every widget (after the saved TVs, a widget's style, the theme or the Wi‑Fi change). */
        suspend fun refresh(context: Context) {
            withContext(Dispatchers.Main) { version.intValue++ }
            RemoteWidget().updateAll(context)
        }

        /** Ask the launcher to add the widget. */
        fun requestPin(context: Context) {
            val manager = context.getSystemService(AppWidgetManager::class.java)
            if (manager?.isRequestPinAppWidgetSupported == true) {
                manager.requestPinAppWidget(ComponentName(context, RemoteWidgetReceiver::class.java), null, null)
            } else {
                Toast.makeText(context, "Long-press the home screen → Widgets → Quick Remote", Toast.LENGTH_LONG).show()
            }
        }
    }
}

/**
 * The widget's drawables and text colour for each [ThemeMode]. "System default" uses resources that have a
 * night variant, and a day/night text colour, so the launcher switches them with the phone's dark mode.
 */
private class Look(
    val body: Int, val power: Int, val powerIcon: Int, val keyDown: Int, val ink: ColorProvider,
    val key: Int = R.drawable.wr_key,
    val mono: Boolean = false, // status in monospace capitals (Dot)
    val rockerDown: ColorProvider = ColorProvider(Color(0x33FFFFFF)), // a volume half while pressed
    val rocker: Int = R.drawable.wr_rocker,
    val pads: List<Int> = listOf(
        R.drawable.wr_pad, R.drawable.wr_pad_up, R.drawable.wr_pad_down,
        R.drawable.wr_pad_left, R.drawable.wr_pad_right, R.drawable.wr_pad_ok,
    ),
) {
    companion object {
        private val INK_LIGHT = Color(0xFF3A3A3C)
        private val INK_DARK = Color(0xFFE5E5EA)
        val LIGHT = Look(R.drawable.wr_body_light, R.drawable.wr_power_light, R.drawable.wi_power_light, R.drawable.wr_key_down_light, ColorProvider(INK_LIGHT))
        val DARK = Look(R.drawable.wr_body_dark, R.drawable.wr_power_dark, R.drawable.wi_power_dark, R.drawable.wr_key_down_dark, ColorProvider(INK_DARK))
        val SYSTEM = Look(R.drawable.wr_body, R.drawable.wr_power, R.drawable.wi_power, R.drawable.wr_key_down, DayNight(day = INK_LIGHT, night = INK_DARK))
        /** Transparent background: white glass keys with white icons and text, for any wallpaper. */
        val GLASS = Look(
            body = 0, power = R.drawable.wr_glass_power, powerIcon = R.drawable.wi_power_dark,
            keyDown = R.drawable.wr_glass_key_down, ink = ColorProvider(Color.White),
            key = R.drawable.wr_glass_key, rocker = R.drawable.wr_glass_rocker,
            pads = listOf(
                R.drawable.wr_glass_pad, R.drawable.wr_glass_pad_up, R.drawable.wr_glass_pad_down,
                R.drawable.wr_glass_pad_left, R.drawable.wr_glass_pad_right, R.drawable.wr_glass_pad_ok,
            ),
        )
        /** Dot: matte black under a dot grid, outlined keys, red when pressed, monospace status. */
        val DOT = Look(
            body = R.drawable.wr_dot_body, power = R.drawable.wr_dot_power, powerIcon = R.drawable.wi_power_red,
            keyDown = R.drawable.wr_dot_key_down, ink = ColorProvider(Color.White),
            key = R.drawable.wr_dot_key, rocker = R.drawable.wr_dot_rocker, mono = true,
            rockerDown = ColorProvider(Color(0xFFE5252A)),
            pads = listOf(
                R.drawable.wr_dot_pad, R.drawable.wr_dot_pad_up, R.drawable.wr_dot_pad_down,
                R.drawable.wr_dot_pad_left, R.drawable.wr_dot_pad_right, R.drawable.wr_dot_pad_ok,
            ),
        )
        fun of(mode: ThemeMode) = when (mode) { ThemeMode.SYSTEM -> SYSTEM; ThemeMode.LIGHT -> LIGHT; ThemeMode.DARK -> DARK }
    }
}

/** A widget's [Look] and its Customize choices, for the composables that draw it. */
private class Styled(val look: Look, val style: WidgetStyle)

private val LocalWidget = staticCompositionLocalOf { Styled(Look.SYSTEM, WidgetStyle()) }

class RemoteWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RemoteWidget()

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        WidgetStyle.delete(context, appWidgetIds)
    }

    // A widget placed (or the launcher refreshing it) re-arms the Wi‑Fi watch, e.g. after a reboot.
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WifiWatch.arm(context)
    }
}

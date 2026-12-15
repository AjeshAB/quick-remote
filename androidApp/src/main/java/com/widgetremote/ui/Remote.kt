package com.widgetremote.ui

import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.focusable
import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.ripple
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.widgetremote.R
import com.widgetremote.remote.RemoteKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

// The same remote as the widget: matte-black keys with thin white icons on a silver (light) or graphite (dark)
// body; the body's colours come from [LocalRemote].
private val KEY = Color(0xFF1C1C1E)
private val PAD_CENTER = Color(0xFF121214)
private val PAD_EDGE = Color(0xFF2E2E31)

/** Keyboard focus ring on the remote's keys. */
private val FOCUS_RING = Color(0xFF0A84FF)
private val PRESS_KEYS = setOf(Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionCenter)

/** The remote body's corner radius, in the app and the widget. */
val BODY_CORNER = 24.dp

/**
 * The remote, sized to the screen. [c] is one key cell, as in the widget:
 *  - portrait, centered: Power, the clickpad, then Back | Home, Play | volume, Mute | volume
 *  - portrait, one hand: laid out for one thumb (the app keeps it at the bottom of the screen): Mute and Power, rarely
 *    used, on top; the clickpad where the thumb rests with volume beside it; Back | Home | Play along the bottom
 *  - landscape: the clickpad on the left, the two key columns on the right
 */
@Composable
fun RemoteLayout(onKey: (RemoteKey) -> Unit, oneHand: Boolean = true) {
    // The indicator slot flashes on every key sent, like a remote's LED.
    val led = remember { Animatable(0f) }
    val ledScope = rememberCoroutineScope()
    val send = { key: RemoteKey ->
        onKey(key)
        ledScope.launch { led.snapTo(1f); led.animateTo(0f, tween(420, easing = FastOutSlowInEasing)) }
        Unit
    }
    CompositionLocalProvider(LocalLed provides led.value) { Layout(send, oneHand) }
}

/** How bright the indicator is right now (0 off, 1 lit). */
private val LocalLed = compositionLocalOf { 0f }

@Composable
private fun Layout(onKey: (RemoteKey) -> Unit, oneHand: Boolean) {
    val config = LocalConfiguration.current
    val w = config.screenWidthDp.dp - 48.dp
    val h = config.screenHeightDp.dp - 120.dp
    if (config.orientation == Configuration.ORIENTATION_LANDSCAPE) {
        val c = minOf(w / 4.64f, h / 4.25f, 110.dp)
        Body(c) {
            PowerStrip(c * 4.2f, c, onKey)
            Spacer(Modifier.height(c * 0.1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(c * 2, c * 3), contentAlignment = Alignment.Center) { ClickPad(c * 2, onKey) }
                Spacer(Modifier.width(c * 0.2f))
                Keys(c, onKey)
            }
        }
    } else if (!oneHand) {
        // Centered: the classic tall remote.
        val c = minOf(w / 2.44f, h / 6.55f, 110.dp)
        Body(c) {
            PowerStrip(c * 2, c, onKey)
            Spacer(Modifier.height(c * 0.15f))
            ClickPad(c * 2, onKey)
            Spacer(Modifier.height(c * 0.25f))
            Keys(c, onKey)
        }
    } else {
        val c = minOf(w / 3.64f, h / 4.6f, 100.dp)
        val width = c * 3.2f
        val k = c * 0.71f // four keys and three even gaps fill the width
        Body(c) {
            PowerStrip(width, c, onKey, oneHandKey = k)
            Spacer(Modifier.height(c * 0.2f))
            // Every row spans the same width with its outer keys flush to its edges: the clickpad and Back on the
            // left; Power, volume and Mute in one column on the right.
            Row(Modifier.width(width), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                ClickPad(c * 2.3f, onKey)
                Rocker(k, c * 2.2f, onKey)
            }
            Spacer(Modifier.height(c * 0.3f))
            Row(Modifier.width(width), horizontalArrangement = Arrangement.SpaceBetween) {
                BlackKey(RemoteKey.BACK, R.drawable.wi_back, k, onKey)
                BlackKey(RemoteKey.HOME, R.drawable.wi_home, k, onKey)
                BlackKey(RemoteKey.PLAY_PAUSE, R.drawable.wi_play_pause, k, onKey)
                BlackKey(RemoteKey.MUTE, R.drawable.wi_mute, k, onKey)
            }
        }
    }
}

/** The whole screen in the remote's metal: silver in light, graphite in dark. */
@Composable
fun MetalBackground(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(LocalRemote.current.body))) { content() }
}

@Composable
private fun Body(c: Dp, content: @Composable () -> Unit) {
    // No body of its own: the whole app is the metal (see [MetalBackground]); the keys sit straight on it.
    Column(
        Modifier.padding(c * 0.22f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

/** Top of the remote: an indicator slot in the middle, the small outlined Power at the right ([mute]: Mute at the left). */
@Composable
private fun PowerStrip(width: Dp, c: Dp, onKey: (RemoteKey) -> Unit, oneHandKey: Dp? = null) {
    // One hand: Power is a full-size key, flush right over the volume and Mute column.
    val key = oneHandKey ?: (c * 0.55f)
    Box(Modifier.size(width, if (oneHandKey != null) key else c * 0.7f)) {
        val lit = LocalLed.current
        val colors = LocalRemote.current
        Box(
            Modifier.align(Alignment.Center).size(c * 0.12f, 4.dp)
                .shadow((6 * lit).dp, RoundedCornerShape(50), ambientColor = Color.White, spotColor = Color.White)
                .clip(RoundedCornerShape(50)).background(lerp(colors.ledOff, Color.White, lit))
        )
        PressArea(
            RemoteKey.POWER, onKey,
            Modifier.align(Alignment.CenterEnd).size(key), CircleShape,
        ) { down ->
            val face by animateColorAsState(if (down) colors.powerFaceDown else colors.powerFace, tween(140), label = "power")
            Box(
                Modifier.fillMaxSize().clip(CircleShape).background(face).border(1.2.dp, colors.powerRim, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(R.drawable.wi_power), null, Modifier.size(key * (if (oneHandKey != null) 0.42f else 0.6f)), tint = colors.powerIcon) }
        }
    }
}

/** Back | Home, Play | volume, Mute | volume. */
@Composable
private fun Keys(c: Dp, onKey: (RemoteKey) -> Unit) {
    val k = c * 0.82f
    Row {
        Column {
            Cell(c) { BlackKey(RemoteKey.BACK, R.drawable.wi_back, k, onKey) }
            Cell(c) { BlackKey(RemoteKey.PLAY_PAUSE, R.drawable.wi_play_pause, k, onKey) }
            Cell(c) { BlackKey(RemoteKey.MUTE, R.drawable.wi_mute, k, onKey) }
        }
        Column {
            Cell(c) { BlackKey(RemoteKey.HOME, R.drawable.wi_home, k, onKey) }
            Box(Modifier.size(c, c * 2), contentAlignment = Alignment.Center) { Rocker(k, c * 1.82f, onKey) }
        }
    }
}

@Composable
private fun Cell(c: Dp, content: @Composable () -> Unit) = Box(Modifier.size(c), contentAlignment = Alignment.Center) { content() }

/** A flat matte-black round key with a thin white icon; a shade lighter while pressed. */
@Composable
private fun BlackKey(key: RemoteKey, icon: Int, size: Dp, onKey: (RemoteKey) -> Unit) {
    PressArea(key, onKey, Modifier.size(size), CircleShape) { down ->
        val face by animateColorAsState(if (down) LocalRemote.current.keyDown else KEY, tween(140), label = "key")
        Box(Modifier.fillMaxSize().clip(CircleShape).background(face), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(size * 0.42f), tint = Color.White)
        }
    }
}

/** Tall black volume pill: + on top, − below. Hold to keep changing the volume. */
@Composable
private fun Rocker(width: Dp, height: Dp, onKey: (RemoteKey) -> Unit) {
    Column(Modifier.size(width, height).clip(RoundedCornerShape(50)).background(KEY)) {
        for ((key, icon) in listOf(RemoteKey.VOL_UP to R.drawable.wi_plus, RemoteKey.VOL_DOWN to R.drawable.wi_minus)) {
            PressArea(key, onKey, Modifier.size(width, height / 2), RoundedCornerShape(0), repeat = true, sink = false) { down ->
                val face by animateColorAsState(if (down) LocalRemote.current.keyDown else Color.Transparent, tween(140), label = "rocker")
                Box(Modifier.fillMaxSize().background(face), contentAlignment = Alignment.Center) {
                    Icon(painterResource(icon), null, Modifier.size(width * 0.42f), tint = Color.White)
                }
            }
        }
    }
}

// ---- Clickpad ----

private const val CENTER = 0.5f  // OK's radius, as a share of the pad radius
private const val DOT = 0.8f     // where the direction dots sit, as a share of the pad radius

/** Black clickpad: a ring with a white dot at each direction around a darker centre (OK). Hold an arrow to repeat. */
@Composable
fun ClickPad(size: Dp, onKey: (RemoteKey) -> Unit) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val send by rememberUpdatedState(onKey)
    var lit by remember { mutableStateOf<RemoteKey?>(null) }  // last zone touched; [glow] fades it in and out
    val glow = remember { Animatable(0f) }
    var touch by remember { mutableStateOf(Offset.Zero) }
    val wave = remember { Animatable(1f) }                   // touch ripple: 0 just touched, 1 finished
    val okPress by animateFloatAsState(if (lit == RemoteKey.OK && glow.targetValue == 1f) 0.94f else 1f, spring(0.45f, 700f), label = "ok")

    Box(
        Modifier
            .size(size)
            .semantics { role = Role.Button; contentDescription = "Direction pad. Tap the centre for OK" }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val key = padKeyAt(down.position, this.size) ?: return@awaitEachGesture
                    down.consume()
                    lit = key
                    touch = down.position
                    scope.launch { glow.animateTo(1f, tween(90)) }
                    scope.launch { wave.snapTo(0f); wave.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
                    val repeat = press(scope, view, key != RemoteKey.OK) { send(key) }
                    waitForUpOrCancellation()
                    repeat.cancel()
                    release(view)
                    scope.launch { glow.animateTo(0f, tween(260, easing = FastOutSlowInEasing)) }
                }
            },
    ) {
        for ((key, align) in listOf(
            RemoteKey.UP to Alignment.TopCenter, RemoteKey.DOWN to Alignment.BottomCenter,
            RemoteKey.LEFT to Alignment.CenterStart, RemoteKey.RIGHT to Alignment.CenterEnd,
        )) Box(Modifier.align(align).size(size / 4).semantics { role = Role.Button; contentDescription = key.label(); onClick { send(key); true } })
        Box(Modifier.align(Alignment.Center).size(size / 2).semantics { role = Role.Button; contentDescription = "OK"; onClick { send(RemoteKey.OK); true } })

        val keyDown = LocalRemote.current.keyDown
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2
            drawCircle(KEY, r)
            lit?.takeIf { it != RemoteKey.OK && glow.value > 0f }?.let { key ->
                val start = when (key) { RemoteKey.RIGHT -> -45f; RemoteKey.DOWN -> 45f; RemoteKey.LEFT -> 135f; else -> 225f }
                val inner = r * CENTER
                val mid = (inner + r) / 2
                drawArc(Color.White.copy(alpha = 0.12f * glow.value), start, 90f, false, center - Offset(mid, mid), Size(mid * 2, mid * 2), style = Stroke(r - inner))
            }
            // A soft ripple from the finger, kept inside the pad.
            if (wave.value < 1f) clipPath(Path().apply { addOval(Rect(center, r)) }) {
                drawCircle(Color.White.copy(alpha = 0.14f * (1 - wave.value)), r * 1.2f * wave.value, touch)
            }
            for (angle in listOf(0.0, 90.0, 180.0, 270.0)) {
                val a = Math.toRadians(angle)
                drawCircle(Color.White, 2.5.dp.toPx(), center + Offset((kotlin.math.cos(a) * r * DOT).toFloat(), (kotlin.math.sin(a) * r * DOT).toFloat()))
            }
            val okLit = if (lit == RemoteKey.OK) glow.value else 0f
            drawCircle(lerp(PAD_CENTER, keyDown, okLit), r * CENTER * okPress)
            drawCircle(PAD_EDGE, r * CENTER * okPress, style = Stroke(1.dp.toPx()))
        }
    }
}

/** Which part of the pad [pos] is on, or null outside it. */
private fun padKeyAt(pos: Offset, size: IntSize): RemoteKey? {
    val dx = pos.x - size.width / 2f
    val dy = pos.y - size.height / 2f
    val r = min(size.width, size.height) / 2f
    val d = hypot(dx, dy)
    if (d > r) return null
    if (d < r * CENTER) return RemoteKey.OK
    val angle = Math.toDegrees(atan2(dy, dx).toDouble())
    return when {
        angle in -45.0..45.0 -> RemoteKey.RIGHT
        angle in 45.0..135.0 -> RemoteKey.DOWN
        angle in -135.0..-45.0 -> RemoteKey.UP
        else -> RemoteKey.LEFT
    }
}

// ---- Press behaviour ----

/** A pressable area: buzzes and sends [key] on touch (repeating while held when [repeat]); [content] sees "down". */
@Composable
private fun PressArea(
    key: RemoteKey,
    onKey: (RemoteKey) -> Unit,
    modifier: Modifier,
    shape: androidx.compose.ui.graphics.Shape,
    repeat: Boolean = false,
    sink: Boolean = true,
    content: @Composable (down: Boolean) -> Unit,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val send by rememberUpdatedState(onKey)
    val source = remember { MutableInteractionSource() }
    var down by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    // Sinks a little while held and springs back on release.
    val scale by animateFloatAsState(if (down && sink) 0.92f else 1f, spring(dampingRatio = 0.45f, stiffness = 700f), label = "sink")
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .indication(source, ripple(color = Color.White))
            .semantics { role = Role.Button; contentDescription = key.label(); onClick { send(key); true } }
            // Keyboards and switch access: the key can take focus (a ring shows it); Enter, Space or centre presses.
            .onFocusChanged { focused = it.isFocused }
            .then(if (focused) Modifier.border(3.dp, FOCUS_RING, shape) else Modifier)
            .onPreviewKeyEvent { e ->
                if (e.key !in PRESS_KEYS) return@onPreviewKeyEvent false
                if (e.type == KeyEventType.KeyDown) { down = true } else if (e.type == KeyEventType.KeyUp) { down = false; send(key) }
                true
            }
            .focusable(interactionSource = source)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val first = awaitFirstDown().also { it.consume() }
                    val pressInteraction = PressInteraction.Press(first.position)
                    source.tryEmit(pressInteraction)
                    down = true
                    val job = press(scope, view, repeat) { send(key) }
                    val up = waitForUpOrCancellation()
                    job.cancel()
                    release(view)
                    source.tryEmit(if (up != null) PressInteraction.Release(pressInteraction) else PressInteraction.Cancel(pressInteraction))
                    down = false
                }
            },
    ) { content(down) }
}

/** The lighter click a real button gives when let go. */
private fun release(view: View) {
    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY_RELEASE)
}

/** Fires once with a buzz; with [repeat], keeps firing while held (400 ms, then every 110 ms). */
private fun press(scope: CoroutineScope, view: View, repeat: Boolean, fire: () -> Unit): Job {
    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    fire()
    return scope.launch {
        if (!repeat) return@launch
        delay(400)
        while (true) {
            fire()
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            delay(110)
        }
    }
}

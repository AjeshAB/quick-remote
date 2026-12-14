package com.widgetremote.ui

import android.content.res.Configuration
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.widgetremote.remote.RemoteKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

/** The remote, laid out for the screen: one column in portrait, D-pad in the middle in landscape. */
@Composable
fun RemoteLayout(onKey: (RemoteKey) -> Unit, footer: @Composable () -> Unit) {
    val config = LocalConfiguration.current
    if (config.orientation == Configuration.ORIENTATION_LANDSCAPE) {
        // Keep everything on one screen: the D-pad takes the height left under the top bar.
        val pad = min(config.screenHeightDp - 112, 300).coerceAtLeast(200).dp
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) { Key(RemoteKey.POWER, onKey); Key(RemoteKey.MUTE, onKey) }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Key(RemoteKey.BACK, onKey); Key(RemoteKey.HOME, onKey); Key(RemoteKey.PLAY_PAUSE, onKey)
                }
                footer()
            }
            DPad(pad, onKey)
            VolumeRocker(vertical = true, onKey)
        }
    } else {
        val pad = min(config.screenWidthDp - 72, 300).dp
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Key(RemoteKey.POWER, onKey); Key(RemoteKey.MUTE, onKey)
            }
            DPad(pad, onKey)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Key(RemoteKey.BACK, onKey); Key(RemoteKey.HOME, onKey); Key(RemoteKey.PLAY_PAUSE, onKey)
            }
            VolumeRocker(vertical = false, onKey)
            footer()
        }
    }
}

@Composable
private fun Key(key: RemoteKey, onKey: (RemoteKey) -> Unit) = RoundKey(key.icon()!!, key.label(), onClick = { onKey(key) })

// ---- D-pad ----

private const val INNER = 0.40f   // OK button radius, as a share of the pad radius
private const val GROOVE = 0.05f  // gap between OK and the ring

/**
 * A remote's D-pad: one ring split into four press zones around a raised OK button, with a groove between.
 * The pressed zone lights up, each press buzzes, and holding an arrow repeats it like a real remote.
 */
@Composable
fun DPad(size: Dp, onKey: (RemoteKey) -> Unit) {
    val b = LocalButtons.current
    val groove = MaterialTheme.colorScheme.background
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val send by rememberUpdatedState(onKey)
    var pressed by remember { mutableStateOf<RemoteKey?>(null) }

    Box(
        Modifier
            .size(size)
            .shadow(18.dp, CircleShape, ambientColor = b.glow, spotColor = b.glow)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val key = keyAt(down.position, this.size) ?: return@awaitEachGesture
                    down.consume()
                    pressed = key
                    val repeat = press(scope, view, key != RemoteKey.OK) { send(key) }
                    waitForUpOrCancellation()
                    repeat.cancel()
                    pressed = null
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2
            val inner = r * INNER
            val ringIn = r * (INNER + GROOVE)
            val gradient = Brush.verticalGradient(listOf(b.top, b.bottom))
            drawCircle(gradient, r)
            pressed?.takeIf { it != RemoteKey.OK }?.let { key ->
                val start = when (key) { RemoteKey.RIGHT -> -45f; RemoteKey.DOWN -> 45f; RemoteKey.LEFT -> 135f; else -> 225f }
                val width = r - ringIn
                val mid = ringIn + width / 2
                drawArc(
                    b.content.copy(alpha = 0.16f), start, 90f, useCenter = false,
                    topLeft = center - Offset(mid, mid), size = Size(mid * 2, mid * 2), style = Stroke(width),
                )
            }
            // Seams between the four zones.
            for (angle in listOf(45f, 135f)) rotate(angle) {
                drawLine(groove.copy(alpha = 0.55f), Offset(center.x - r, center.y), Offset(center.x + r, center.y), strokeWidth = 1.5.dp.toPx())
            }
            drawCircle(groove, ringIn)
            drawCircle(Brush.verticalGradient(listOf(b.top, b.bottom), startY = center.y - inner, endY = center.y + inner), inner)
            if (pressed == RemoteKey.OK) drawCircle(b.content.copy(alpha = 0.16f), inner)
        }

        // Chevrons sit in the middle of the ring.
        val ringMid = size / 2 * (1 - (INNER + GROOVE + 1) / 2)
        val chevron = (size.value * 0.13f).dp
        for ((key, align) in listOf(
            RemoteKey.UP to Alignment.TopCenter, RemoteKey.DOWN to Alignment.BottomCenter,
            RemoteKey.LEFT to Alignment.CenterStart, RemoteKey.RIGHT to Alignment.CenterEnd,
        )) {
            Box(Modifier.align(align).padding(ringMid - chevron / 2).size(chevron).semantics {
                role = Role.Button; contentDescription = key.label(); onClick { send(key); true }
            }) {
                Icon(painterResource(key.icon()!!), null, Modifier.fillMaxSize(), tint = b.content)
            }
        }
        Text(
            "OK", Modifier.align(Alignment.Center).semantics { role = Role.Button; onClick { send(RemoteKey.OK); true } },
            color = b.content, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.085f).sp, letterSpacing = 0.05.em,
        )
    }
}

/** Which part of the pad [pos] is on, or null outside it. */
private fun keyAt(pos: Offset, size: IntSize): RemoteKey? {
    val dx = pos.x - size.width / 2f
    val dy = pos.y - size.height / 2f
    val r = min(size.width, size.height) / 2f
    val d = hypot(dx, dy)
    if (d > r) return null
    if (d < r * (INNER + GROOVE)) return RemoteKey.OK
    val angle = Math.toDegrees(atan2(dy, dx).toDouble())
    return when {
        angle in -45.0..45.0 -> RemoteKey.RIGHT
        angle in 45.0..135.0 -> RemoteKey.DOWN
        angle in -135.0..-45.0 -> RemoteKey.UP
        else -> RemoteKey.LEFT
    }
}

// ---- Volume rocker ----

/** A one-piece volume rocker, − and + at its ends, VOL in the middle. Hold to keep changing the volume. */
@Composable
fun VolumeRocker(vertical: Boolean, onKey: (RemoteKey) -> Unit) {
    val b = LocalButtons.current
    val shape = RoundedCornerShape(50)
    val modifier = Modifier
        .then(if (vertical) Modifier.width(72.dp).height(200.dp) else Modifier.width(240.dp).height(72.dp))
        .shadow(12.dp, shape, ambientColor = b.glow, spotColor = b.glow)
        .clip(shape)
        .background(Brush.verticalGradient(listOf(b.top, b.bottom)))
    val first = if (vertical) RemoteKey.VOL_UP else RemoteKey.VOL_DOWN   // top / left
    val last = if (vertical) RemoteKey.VOL_DOWN else RemoteKey.VOL_UP
    if (vertical) Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        RockerHalf(first, onKey); RockerLabel(); RockerHalf(last, onKey)
    } else Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        RockerHalf(first, onKey); RockerLabel(); RockerHalf(last, onKey)
    }
}

@Composable
private fun RockerLabel() =
    Text("VOL", color = LocalButtons.current.content.copy(alpha = 0.6f), fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.em)

@Composable
private fun ColumnScope.RockerHalf(key: RemoteKey, onKey: (RemoteKey) -> Unit) =
    RockerButton(key, onKey, Modifier.weight(1f).fillMaxWidth())

@Composable
private fun RowScope.RockerHalf(key: RemoteKey, onKey: (RemoteKey) -> Unit) =
    RockerButton(key, onKey, Modifier.weight(1f).fillMaxHeight())

@Composable
private fun RockerButton(key: RemoteKey, onKey: (RemoteKey) -> Unit, modifier: Modifier) {
    val b = LocalButtons.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val send by rememberUpdatedState(onKey)
    var down by remember { mutableStateOf(false) }
    Box(
        modifier
            .background(if (down) b.content.copy(alpha = 0.16f) else androidx.compose.ui.graphics.Color.Transparent)
            .semantics { role = Role.Button; contentDescription = key.label(); onClick { send(key); true } }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    down = true
                    val repeat = press(scope, view, repeat = true) { send(key) }
                    waitForUpOrCancellation()
                    repeat.cancel()
                    down = false
                }
            },
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(key.icon()!!), null, Modifier.size(28.dp), tint = b.content) }
}

// ---- Press behaviour ----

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

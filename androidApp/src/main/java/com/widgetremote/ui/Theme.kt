package com.widgetremote.ui

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.ripple
import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import android.view.HapticFeedbackConstants
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** The remote's key colour; every button in the app uses it, with white icons and text. */
val KeyBlack = Color(0xFF1C1C1E)

/** The remote's own colours: silver with black keys in light, graphite with black keys in dark. */
@Immutable
data class RemoteColors(
    val body: List<Color>, val edge: Color, val keyDown: Color, val ledOff: Color,
    val powerFace: Color, val powerFaceDown: Color, val powerRim: Color, val powerIcon: Color, val ink: Color,
)

private val SilverRemote = RemoteColors(
    body = listOf(Color(0xFFF4F4F5), Color(0xFFD9DADC), Color(0xFFA9AAAE)), edge = Color(0x33000000),
    keyDown = Color(0xFF3A3A3C), ledOff = Color(0xFF2C2C2E),
    powerFace = Color(0xFFECECEE), powerFaceDown = Color(0xFFD1D1D6), powerRim = Color(0xFF8E8E93), powerIcon = Color(0xFF3A3A3C), ink = Color(0xFF1C1C1E),
)
private val GraphiteRemote = RemoteColors(
    body = listOf(Color(0xFF5C5C60), Color(0xFF434346), Color(0xFF2C2C2E)), edge = Color(0x26FFFFFF),
    keyDown = Color(0xFF2E2E31), ledOff = Color(0xFF1C1C1E),
    powerFace = Color(0xFF2C2C2E), powerFaceDown = Color(0xFF3A3A3C), powerRim = Color(0xFF636366), powerIcon = Color(0xFFE5E5EA), ink = Color(0xFFF2F2F7),
)

val LocalRemote = staticCompositionLocalOf { SilverRemote }

@Composable
fun MonoTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    // Status bar icons dark on the light theme, light on the dark one, whatever the phone's own setting.
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = !dark }
    }
    val colors = if (dark) darkColorScheme(
        primary = Color.White, onPrimary = Color.Black, background = Color.Black, onBackground = Color.White,
        surface = Color.Black, onSurface = Color.White, surfaceContainerLow = Color(0xFF121212),
        surfaceContainerHigh = Color(0xFF1C1C1C), onSurfaceVariant = Color(0xFFB0B0B0), outline = Color(0xFF6E6E6E),
        secondaryContainer = Color(0xFF2A2A2A), onSecondaryContainer = Color.White,
    ) else lightColorScheme(
        primary = Color.Black, onPrimary = Color.White, background = Color.White, onBackground = Color.Black,
        surface = Color.White, onSurface = Color.Black, surfaceContainerLow = Color(0xFFF4F4F4),
        surfaceContainerHigh = Color(0xFFEDEDED), onSurfaceVariant = Color(0xFF5E5E5E), outline = Color(0xFF9E9E9E),
        secondaryContainer = Color(0xFFE6E6E6), onSecondaryContainer = Color.Black,
    )
    CompositionLocalProvider(
        LocalRemote provides if (dark) GraphiteRemote else SilverRemote,
    ) {
        MaterialTheme(colorScheme = colors, content = content)
    }
}

/**
 * The surface every button sits on, styled like the remote's keys: flat matte black, white content; while pressed
 * a shade lighter and slightly smaller (springing back), with a key tick.
 */
@Composable
fun KeySurface(
    onClick: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val view = LocalView.current
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, spring(dampingRatio = 0.5f, stiffness = 700f), label = "scale")
    val face by animateColorAsState(if (pressed) LocalRemote.current.keyDown else KeyBlack, tween(140), label = "face")
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .background(face)
            .clickable(enabled = enabled, interactionSource = source, indication = null) {
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) { content() }
    }
}

/** A pill button in the key style: optional icon, then the label. */
@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: Int? = null, enabled: Boolean = true) {
    KeySurface(onClick, RoundedCornerShape(50), modifier.height(48.dp), enabled) {
        Row(
            Modifier.padding(start = if (icon != null) 16.dp else 22.dp, end = 22.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) { Icon(painterResource(icon), null, Modifier.size(20.dp)); Spacer(Modifier.size(8.dp)) }
            Text(text, fontWeight = FontWeight.Medium, fontSize = 15.sp, letterSpacing = 0.02.em)
        }
    }
}

/** A round key with an icon, like the remote's. */
@Composable
fun RoundKey(icon: Int, label: String, onClick: () -> Unit, size: Dp = 64.dp, iconSize: Dp = 28.dp) {
    KeySurface(onClick, CircleShape, Modifier.size(size)) { Icon(painterResource(icon), label, Modifier.size(iconSize)) }
}

/**
 * Rounded segmented tabs: a faint groove in the metal, the chosen tab a black key sliding to its place.
 */
@Composable
fun ToggleTabs(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val ink = LocalRemote.current.ink
    val view = LocalView.current
    // At least 48dp tall, taller with large text. Read as tabs, the chosen one "selected".
    BoxWithConstraints(
        modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(50)).background(ink.copy(alpha = 0.08f)).padding(4.dp),
    ) {
        val tab = maxWidth / options.size
        val x by animateDpAsState(tab * selected, spring(dampingRatio = 0.8f, stiffness = 500f), label = "tab")
        Box(Modifier.matchParentSize()) {
            Box(Modifier.offset(x = x).width(tab).fillMaxHeight().clip(RoundedCornerShape(50)).background(KeyBlack))
        }
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            options.forEachIndexed { i, label ->
                val on = i == selected
                val color by animateColorAsState(if (on) Color.White else ink.copy(alpha = 0.7f), tween(200), label = "text")
                Box(
                    Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(50))
                        .selectable(
                            selected = on, role = Role.Tab,
                            interactionSource = remember { MutableInteractionSource() }, indication = null,
                        ) { if (!on) { view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); onSelect(i) } }
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(label, fontWeight = FontWeight.Medium, letterSpacing = 0.02.em, color = color, textAlign = TextAlign.Center) }
            }
        }
    }
}

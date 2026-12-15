package com.widgetremote.ui

import androidx.compose.foundation.background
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

/**
 * Black and white look: buttons are a vertical gradient pill (lighter on top), with a soft glow that tightens
 * when pressed. Light mode: black buttons, white text. Dark mode: the reverse.
 */
@Immutable
data class ButtonStyle(val top: Color, val bottom: Color, val content: Color, val glow: Color)

private val LightButtons = ButtonStyle(top = Color(0xFF4A4A4A), bottom = Color(0xFF0D0D0D), content = Color.White, glow = Color(0xBE000000))
private val DarkButtons = ButtonStyle(top = Color(0xFFFFFFFF), bottom = Color(0xFFC9C9C9), content = Color.Black, glow = Color(0x99FFFFFF))

val LocalButtons = staticCompositionLocalOf { LightButtons }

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
        LocalButtons provides if (dark) DarkButtons else LightButtons,
        LocalRemote provides if (dark) GraphiteRemote else SilverRemote,
    ) {
        MaterialTheme(colorScheme = colors, content = content)
    }
}

/** The gradient surface every button sits on. */
@Composable
fun GradientSurface(
    onClick: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    glow: Dp = 12.dp,
    content: @Composable () -> Unit,
) {
    val b = LocalButtons.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val view = LocalView.current
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.4f)
            .shadow(if (pressed || !enabled) glow / 3 else glow, shape, clip = false, ambientColor = b.glow, spotColor = b.glow)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(b.top, b.bottom)))
            .clickable(enabled = enabled, interactionSource = source, indication = ripple(color = b.content)) {
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides b.content) { content() }
    }
}

/** The pill button: optional icon, then the label. */
@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: Int? = null, enabled: Boolean = true) {
    GradientSurface(onClick, RoundedCornerShape(50), modifier.height(52.dp), enabled) {
        Row(
            Modifier.padding(start = if (icon != null) 19.dp else 24.dp, end = 24.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) { Icon(painterResource(icon), null, Modifier.size(22.dp)); Spacer(Modifier.size(8.dp)) }
            Text(text, fontWeight = FontWeight.Medium, fontSize = 16.sp, letterSpacing = 0.05.em)
        }
    }
}

/** A round key with an icon. */
@Composable
fun RoundKey(icon: Int, label: String, onClick: () -> Unit, size: Dp = 64.dp, iconSize: Dp = 28.dp, glow: Dp = 12.dp) {
    GradientSurface(onClick, CircleShape, Modifier.size(size), glow = glow) { Icon(painterResource(icon), label, Modifier.size(iconSize)) }
}

/** Rounded segmented tabs, like a toggle: the chosen one is a gradient pill inside a soft track. */
@Composable
fun ToggleTabs(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val b = LocalButtons.current
    Row(
        modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .then(if (on) Modifier.shadow(6.dp, RoundedCornerShape(50), ambientColor = b.glow, spotColor = b.glow) else Modifier)
                    .clip(RoundedCornerShape(50))
                    .then(if (on) Modifier.background(Brush.verticalGradient(listOf(b.top, b.bottom))) else Modifier)
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, fontWeight = FontWeight.Medium, letterSpacing = 0.05.em,
                    color = if (on) b.content else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

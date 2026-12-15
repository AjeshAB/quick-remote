package com.widgetremote.ui

import android.graphics.Path
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

/**
 * Apple-style continuous corners ("squircle"): each corner starts curving 1.528 x [r] from the corner and eases
 * into the straight edge, rather than a circle arc meeting it with a visible kink. Two cubic curves per corner meet
 * at the 45° point of an ordinary arc of radius [r], so the corner looks as round as [r] but blends smoothly.
 * [r] is clamped so opposite corners never overlap.
 */
fun continuousRoundRect(w: Float, h: Float, r: Float): Path {
    val radius = minOf(r, minOf(w, h) / 2 / EXTENT)
    val e = radius * EXTENT
    val m = radius * (1 - 0.70710677f)       // the 45° point, measured in from both edges
    val k = radius * 0.8f                     // first control: along the edge
    val t = radius * 0.177f                   // second control: back along the 45° tangent
    return Path().apply {
        moveTo(e, 0f)
        // top edge, top-right corner
        lineTo(w - e, 0f)
        cubicTo(w - e + k, 0f, w - m - t, m - t, w - m, m)
        cubicTo(w - m + t, m + t, w, e - k, w, e)
        // right edge, bottom-right corner
        lineTo(w, h - e)
        cubicTo(w, h - e + k, w - m + t, h - m - t, w - m, h - m)
        cubicTo(w - m - t, h - m + t, w - e + k, h, w - e, h)
        // bottom edge, bottom-left corner
        lineTo(e, h)
        cubicTo(e - k, h, m + t, h - m + t, m, h - m)
        cubicTo(m - t, h - m - t, 0f, h - e + k, 0f, h - e)
        // left edge, top-left corner
        lineTo(0f, e)
        cubicTo(0f, e - k, m - t, m + t, m, m)
        cubicTo(m + t, m - t, e - k, 0f, e, 0f)
        close()
    }
}

private const val EXTENT = 1.528f

/** [continuousRoundRect] as a Compose shape. */
class ContinuousShape(private val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(continuousRoundRect(size.width, size.height, with(density) { radius.toPx() }).asComposePath())
}

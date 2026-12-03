package dev.alllexey.itmowidgets.designsystem.components.expressive

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme

/**
 * The app mark's tile on the sign-in screen: with [ItmoTheme.expressive] the twelve-sided cookie of M3 Expressive,
 * otherwise the large rounded square, in `surfaceContainerHigh`, with [content] centred.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ItmoMarkTile(size: Dp, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val shape = if (ItmoTheme.expressive) MaterialShapes.Cookie12Sided.toShape() else ItmoTheme.shapes.extraLarge
    Box(
        modifier.size(size).clip(shape).background(ItmoTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * The app mark, drawn on whatever is behind it: a dot, two arcs and a circle on a 2 x 2 grid in a 108 x 108 box,
 * the geometry of the launcher icon (`ic_launcher_foreground.xml`). The colours are the mark's own, lighter on a
 * dark surface so the blue stays apart from it.
 */
@Composable
fun ItmoMark(modifier: Modifier = Modifier) {
    val onDark = ItmoTheme.colorScheme.surface.luminance() < DARK_SURFACE_LUMINANCE
    val colors = if (onDark) MarkColors.Dark else MarkColors.Light
    Canvas(modifier.aspectRatio(1f)) {
        val unit = size.minDimension / MARK_BOX
        drawCircle(colors.dot, MARK_DISC_RADIUS * unit, Offset(36f * unit, 36f * unit))
        markArc(colors.top, centerX = 63f, centerY = 45f, startAngle = -90f, unit = unit)
        markArc(colors.low, centerX = 45f, centerY = 63f, startAngle = 90f, unit = unit)
        drawCircle(colors.big, MARK_DISC_RADIUS * unit, Offset(72f * unit, 72f * unit))
    }
}

/** A quarter of a ring around ([centerX], [centerY]) of the mark's box, clockwise from [startAngle]. */
private fun DrawScope.markArc(color: Color, centerX: Float, centerY: Float, startAngle: Float, unit: Float) {
    drawArc(
        color = color,
        startAngle = startAngle,
        sweepAngle = 90f,
        useCenter = false,
        topLeft = Offset((centerX - MARK_ARC_RADIUS) * unit, (centerY - MARK_ARC_RADIUS) * unit),
        size = Size(2 * MARK_ARC_RADIUS * unit, 2 * MARK_ARC_RADIUS * unit),
        style = Stroke(MARK_ARC_WIDTH * unit, cap = StrokeCap.Round),
    )
}

private class MarkColors(val dot: Color, val top: Color, val low: Color, val big: Color) {
    companion object {
        val Light = MarkColors(Color(0xFFEE215B), Color(0xFFF7B500), Color(0xFF22B217), Color(0xFF1846C7))
        val Dark = MarkColors(Color(0xFFFF4F7F), Color(0xFFF7B500), Color(0xFF3CCB31), Color(0xFF4C78F0))
    }
}

private const val MARK_BOX = 108f
private const val MARK_DISC_RADIUS = 14f
private const val MARK_ARC_RADIUS = 18f
private const val MARK_ARC_WIDTH = 12f
private const val DARK_SURFACE_LUMINANCE = 0.5f

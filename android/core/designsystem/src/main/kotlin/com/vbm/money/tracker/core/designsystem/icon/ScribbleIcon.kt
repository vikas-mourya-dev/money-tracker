package com.vbm.money.tracker.core.designsystem.icon

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vbm.money.tracker.core.designsystem.theme.Motion
import com.vbm.money.tracker.core.designsystem.theme.MoneyTheme

private const val GRID = 24f

/**
 * Draws a [ScribbleGlyph]. [progress] from 0 to 1 draws the strokes in pen order, which is how
 * the draw-in animation works; at 1 the whole icon shows.
 */
@Composable
fun ScribbleIcon(
    glyph: ScribbleGlyph,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 24.dp,
    strokeWidth: Dp = 1.8.dp,
    progress: Float = 1f,
) {
    val paths = remember(glyph) { glyph.strokes.map { it.toSmoothPath() } }
    val measured = remember(paths) {
        paths.map { p -> PathMeasure().apply { setPath(p, false) }.let { it to it.length } }
    }
    val total = remember(measured) { measured.sumOf { it.second.toDouble() }.toFloat() }
    val semantics = if (contentDescription != null) {
        Modifier.semantics {
            this.contentDescription = contentDescription
            role = Role.Image
        }
    } else {
        Modifier
    }
    Canvas(modifier.size(size).then(semantics)) {
        val unit = this.size.minDimension / GRID
        val stroke = Stroke(width = strokeWidth.toPx() / unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(unit, pivot = Offset.Zero) {
            if (progress >= 1f) {
                paths.forEach { drawPath(it, tint, style = stroke) }
            } else {
                var budget = total * progress.coerceIn(0f, 1f)
                for ((measure, length) in measured) {
                    if (budget <= 0f) break
                    val part = Path()
                    measure.getSegment(0f, minOf(length, budget), part, true)
                    drawPath(part, tint, style = stroke)
                    budget -= length
                }
            }
        }
    }
}

/**
 * A [ScribbleIcon] that redraws itself with a pen stroke each time [trigger] changes, for
 * example when a nav item becomes selected. Skips the animation when motion is reduced.
 */
@Composable
fun DrawInScribbleIcon(
    glyph: ScribbleGlyph,
    contentDescription: String?,
    trigger: Any?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 24.dp,
    strokeWidth: Dp = 1.8.dp,
) {
    val reduced = MoneyTheme.reducedMotion
    val progress = remember { Animatable(1f) }
    LaunchedEffect(trigger, reduced) {
        if (reduced || trigger == null || trigger == false) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(Motion.ICON_DRAW_MS, easing = FastOutSlowInEasing))
        }
    }
    ScribbleIcon(glyph, contentDescription, modifier, tint, size, strokeWidth, progress.value)
}

/** Joins points with quadratic curves through their midpoints, which hides the sampling steps. */
private fun List<Offset>.toSmoothPath(): Path = Path().apply {
    if (isEmpty()) return@apply
    moveTo(first().x, first().y)
    if (size < 3) {
        drop(1).forEach { lineTo(it.x, it.y) }
        return@apply
    }
    for (i in 1 until size - 1) {
        val p = this@toSmoothPath[i]
        val next = this@toSmoothPath[i + 1]
        quadraticTo(p.x, p.y, (p.x + next.x) / 2f, (p.y + next.y) / 2f)
    }
    last().let { lineTo(it.x, it.y) }
}

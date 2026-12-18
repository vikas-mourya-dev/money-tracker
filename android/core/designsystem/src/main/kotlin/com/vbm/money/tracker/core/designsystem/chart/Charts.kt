package com.vbm.money.tracker.core.designsystem.chart

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale
import com.vbm.money.tracker.core.designsystem.component.MoneyFormat
import com.vbm.money.tracker.core.designsystem.theme.Motion
import com.vbm.money.tracker.core.designsystem.theme.MoneyTheme
import com.vbm.money.tracker.core.designsystem.theme.motionTween

/** "₹1.2L", "₹45k", "$900": short money labels for chart axes, in the app's currency. Takes minor units. */
fun formatCompactMoney(minorUnits: Long): String {
    val major = minorUnits / 100.0
    val abs = kotlin.math.abs(major)
    val sign = if (major < 0) "-" else ""
    fun trim(v: Double) = if (v >= 10 || v % 1.0 == 0.0) "%.0f".format(Locale.ROOT, v) else "%.1f".format(Locale.ROOT, v)
    val indian = MoneyFormat.currencyCode == "INR"
    return sign + MoneyFormat.symbol + when {
        indian && abs >= 1_00_00_000 -> trim(abs / 1_00_00_000) + "Cr"
        indian && abs >= 1_00_000 -> trim(abs / 1_00_000) + "L"
        !indian && abs >= 1_000_000 -> trim(abs / 1_000_000) + "M"
        abs >= 1_000 -> trim(abs / 1_000) + "k"
        else -> "%.0f".format(Locale.ROOT, abs)
    }
}

/** Grows from 0 to 1 the first time it is shown, unless animations are off. */
@Composable
private fun rememberDrawIn(key: Any?): Float {
    val reduced = MoneyTheme.reducedMotion
    val progress = remember(key) { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(key) { progress.animateTo(1f, motionTween(Motion.COUNTER_MS, reduced)) }
    return progress.value
}

@Immutable
data class ChartSlice(val value: Long, val color: Color, val label: String)

/**
 * A ring split into [slices], drawn clockwise from the top. [description] is what TalkBack reads;
 * screens should also show the same numbers as a list.
 */
@Composable
fun DonutChart(
    slices: List<ChartSlice>,
    description: String,
    modifier: Modifier = Modifier,
    size: Dp = 168.dp,
    thickness: Dp = 22.dp,
    center: @Composable BoxScope.() -> Unit = {},
) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val progress = rememberDrawIn(slices.map { it.value })
    val total = slices.sumOf { it.value }.coerceAtLeast(1L).toFloat()
    Box(modifier.size(size).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = thickness.toPx()
            val inset = stroke / 2
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            val gap = if (slices.count { it.value > 0 } > 1) 2.5f else 0f
            var start = -90f
            slices.filter { it.value > 0 }.forEach { slice ->
                val sweep = 360f * slice.value / total * progress
                if (sweep > gap) {
                    drawArc(
                        slice.color, start + gap / 2, sweep - gap, false, Offset(inset, inset), arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Butt),
                    )
                }
                start += sweep
            }
        }
        center()
    }
}

@Immutable
data class BarGroup(val label: String, val values: List<Long>)

/**
 * Vertical bars, one group per [groups] entry with one bar per series in [colors]. Labels are
 * thinned out to fit. [highlight] draws that group at full strength and dims the rest.
 */
@Composable
fun BarChart(
    groups: List<BarGroup>,
    colors: List<Color>,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
    highlight: Int? = null,
    average: Long? = null,
) {
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val measurer = rememberTextMeasurer()
    val progress = rememberDrawIn(groups.map { it.values })
    val max = groups.maxOfOrNull { g -> g.values.maxOrNull() ?: 0L }?.coerceAtLeast(1L) ?: 1L
    val maxLabel = formatCompactMoney(max)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .clipToBounds()
            .semantics { contentDescription = description },
    ) {
        if (groups.isEmpty()) return@Canvas
        val labelHeight = measurer.measure("0", labelStyle).size.height.toFloat()
        val topPad = labelHeight + 4.dp.toPx()
        val chartBottom = size.height - labelHeight - 6.dp.toPx()
        val chartHeight = chartBottom - topPad
        val maxText = measurer.measure(maxLabel, labelStyle)
        drawText(maxText, topLeft = Offset(size.width - maxText.size.width, 0f))
        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
        drawLine(grid, Offset(0f, topPad), Offset(size.width, topPad), 1.dp.toPx(), pathEffect = dash)
        drawLine(grid, Offset(0f, chartBottom), Offset(size.width, chartBottom), 1.dp.toPx())

        val slot = size.width / groups.size
        val series = colors.size.coerceAtLeast(1)
        val barWidth = (slot * 0.7f / series).coerceAtMost(28.dp.toPx())
        val groupWidth = barWidth * series + (series - 1) * 2.dp.toPx()
        val radius = CornerRadius(minOf(barWidth / 2, 6.dp.toPx()))
        groups.forEachIndexed { i, group ->
            val dim = highlight != null && highlight != i
            val left = slot * i + (slot - groupWidth) / 2
            group.values.take(series).forEachIndexed { s, value ->
                val h = chartHeight * value / max * progress
                if (h > 0f) {
                    val color = colors[s].copy(alpha = if (dim) 0.55f else 1f)
                    val x = left + s * (barWidth + 2.dp.toPx())
                    drawRoundRect(color, Offset(x, chartBottom - h), Size(barWidth, h), radius)
                    // Square off the bottom corners so bars sit on the baseline.
                    drawRect(color, Offset(x, chartBottom - minOf(h, radius.y)), Size(barWidth, minOf(h, radius.y)))
                }
            }
        }
        if (average != null && average > 0) {
            val y = chartBottom - chartHeight * average / max * progress
            drawLine(colors.first().copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), pathEffect = dash)
        }
        val every = labelStride(groups.size, slot, groups.maxOf { measurer.measure(it.label, labelStyle).size.width }.toFloat())
        groups.forEachIndexed { i, group ->
            if (i % every != 0 && i != highlight) return@forEachIndexed
            val text = measurer.measure(group.label, labelStyle)
            val x = (slot * i + slot / 2 - text.size.width / 2).coerceIn(0f, size.width - text.size.width)
            drawText(text, topLeft = Offset(x, chartBottom + 4.dp.toPx()))
        }
    }
}

internal fun labelStride(count: Int, slot: Float, widest: Float): Int {
    if (count <= 0 || slot <= 0f) return 1
    var stride = 1
    while (slot * stride < widest * 1.4f && stride < count) stride++
    return stride
}

/** A thin rounded bar filled to [fraction], used beside category and source rows. */
@Composable
fun ShareBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val progress = rememberDrawIn(fraction)
    Box(
        modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth((fraction * progress).coerceIn(0f, 1f))
                .clip(CircleShape)
                .background(color),
        )
    }
}

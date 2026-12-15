package com.vbm.money.tracker.core.designsystem.icon

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * A hand-drawn looking icon on a 24 x 24 grid.
 *
 * Icons are described with clean shapes (lines, circles, arcs, rounded boxes) and then
 * "scribbled": points are sampled along each shape and nudged by smooth, seeded noise, open
 * lines overshoot their ends a little and closed shapes overlap where they meet, the way a pen
 * stroke does. The noise is seeded by the icon's name, so an icon looks the same on every launch.
 */
@Immutable
class ScribbleGlyph internal constructor(
    val name: String,
    /** Each stroke is one continuous pen line, as points on the 24-unit grid. */
    val strokes: List<List<Offset>>,
) {
    override fun equals(other: Any?) = other is ScribbleGlyph && other.name == name
    override fun hashCode() = name.hashCode()
    override fun toString() = "ScribbleGlyph($name)"
}

/** How rough the pen is. Tuned by eye at 24 dp; larger values look messier. */
internal object Pen {
    const val WOBBLE = 0.28f
    const val STEP = 0.9f
    const val OVERSHOOT = 0.55f
    const val CLOSE_OVERLAP_DEG = 16f
}

class ScribbleBuilder internal constructor(private val name: String) {
    private val shapes = mutableListOf<List<Offset>>()
    private val closed = mutableListOf<Boolean>()

    /** An open pen line through the given x, y pairs. */
    fun line(vararg xy: Float) {
        require(xy.size >= 4 && xy.size % 2 == 0) { "line needs at least two x,y points" }
        shapes += xy.toList().chunked(2) { Offset(it[0], it[1]) }
        closed += false
    }

    /** A closed outline through the given points (the pen comes back to the start). */
    fun polygon(vararg xy: Float) {
        require(xy.size >= 6 && xy.size % 2 == 0) { "polygon needs at least three x,y points" }
        val pts = xy.toList().chunked(2) { Offset(it[0], it[1]) }
        shapes += pts + pts.first()
        closed += true
    }

    /** A circle, drawn as one stroke that overlaps itself slightly where it closes. */
    fun circle(cx: Float, cy: Float, r: Float, startDeg: Float = -110f) {
        arcPoints(cx, cy, r, startDeg, 360f + Pen.CLOSE_OVERLAP_DEG).let { shapes += it }
        closed += true
    }

    /** An arc. Angles in degrees, 0 = right, 90 = down (screen coordinates). */
    fun arc(cx: Float, cy: Float, r: Float, startDeg: Float, sweepDeg: Float) {
        shapes += arcPoints(cx, cy, r, startDeg, sweepDeg)
        closed += false
    }

    /** A rounded rectangle outline. */
    fun box(left: Float, top: Float, right: Float, bottom: Float, corner: Float = 2f) {
        val c = corner.coerceAtMost(minOf(right - left, bottom - top) / 2f)
        val pts = buildList {
            addAll(arcPoints(right - c, top + c, c, -90f, 90f))
            addAll(arcPoints(right - c, bottom - c, c, 0f, 90f))
            addAll(arcPoints(left + c, bottom - c, c, 90f, 90f))
            addAll(arcPoints(left + c, top + c, c, 180f, 90f))
        }
        // Start part-way along the top edge and run a little past it, like a quick sketch.
        val start = Offset(left + (right - left) * 0.35f, top)
        shapes += listOf(start) + pts + listOf(Offset(start.x + 1.2f, top))
        closed += true
    }

    /** Any curve given as a function of t in 0..1. */
    fun curve(samples: Int = 32, isClosed: Boolean = false, f: (Float) -> Offset) {
        shapes += (0..samples).map { f(it / samples.toFloat()) }
        closed += isClosed
    }

    internal fun build(): ScribbleGlyph {
        val strokes = shapes.mapIndexed { i, pts ->
            scribble(pts, open = !closed[i], seed = name.hashCode() * 31 + i)
        }
        return ScribbleGlyph(name, strokes)
    }
}

fun scribbleGlyph(name: String, block: ScribbleBuilder.() -> Unit): ScribbleGlyph =
    ScribbleBuilder(name).apply(block).build()

private fun arcPoints(cx: Float, cy: Float, r: Float, startDeg: Float, sweepDeg: Float): List<Offset> {
    val n = maxOf(4, (kotlin.math.abs(sweepDeg) / 360f * 2f * PI.toFloat() * r / Pen.STEP).toInt())
    return (0..n).map {
        val a = (startDeg + sweepDeg * it / n) * PI.toFloat() / 180f
        Offset(cx + r * cos(a), cy + r * sin(a))
    }
}

/** Resamples a shape at an even step and wobbles it with two smooth, seeded waves per axis. */
internal fun scribble(points: List<Offset>, open: Boolean, seed: Int): List<Offset> {
    val pts = if (open && points.size >= 2) overshoot(points) else points
    val dense = resample(pts, Pen.STEP)
    val rnd = java.util.Random(seed.toLong())
    fun phase() = rnd.nextFloat() * 2f * PI.toFloat()
    val px1 = phase(); val px2 = phase(); val py1 = phase(); val py2 = phase()
    val f1 = 0.35f + rnd.nextFloat() * 0.2f
    val f2 = 0.9f + rnd.nextFloat() * 0.4f
    var dist = 0f
    return dense.mapIndexed { i, p ->
        if (i > 0) dist += (p - dense[i - 1]).getDistance()
        val dx = Pen.WOBBLE * (0.7f * sin(f1 * dist + px1) + 0.3f * sin(f2 * dist + px2))
        val dy = Pen.WOBBLE * (0.7f * sin(f1 * dist + py1) + 0.3f * sin(f2 * dist + py2))
        Offset(p.x + dx, p.y + dy)
    }
}

private fun overshoot(points: List<Offset>): List<Offset> {
    fun extend(from: Offset, to: Offset): Offset {
        val d = to - from
        val len = hypot(d.x, d.y)
        return if (len == 0f) to else to + d * (Pen.OVERSHOOT / len)
    }
    val first = extend(points[1], points[0])
    val last = extend(points[points.size - 2], points.last())
    return listOf(first) + points.drop(1).dropLast(1) + last
}

private fun resample(points: List<Offset>, step: Float): List<Offset> {
    if (points.size < 2) return points
    val out = mutableListOf(points.first())
    for (i in 1 until points.size) {
        val a = points[i - 1]
        val b = points[i]
        val len = (b - a).getDistance()
        val n = maxOf(1, (len / step).toInt())
        for (k in 1..n) out += a + (b - a) * (k / n.toFloat())
    }
    return out
}

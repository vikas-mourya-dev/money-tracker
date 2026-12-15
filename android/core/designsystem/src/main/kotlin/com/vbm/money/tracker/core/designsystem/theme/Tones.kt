package com.vbm.money.tracker.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Hue (0-360), saturation and lightness (0-1). Enough colour maths to build palettes from a seed. */
internal data class Hsl(val h: Float, val s: Float, val l: Float) {
    fun toColor(alpha: Float = 1f): Color {
        val c = (1f - abs(2f * l - 1f)) * s
        val hp = ((h % 360f) + 360f) % 360f / 60f
        val x = c * (1f - abs(hp % 2f - 1f))
        val (r1, g1, b1) = when (hp.toInt()) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val m = l - c / 2f
        return Color(
            red = (r1 + m).coerceIn(0f, 1f),
            green = (g1 + m).coerceIn(0f, 1f),
            blue = (b1 + m).coerceIn(0f, 1f),
            alpha = alpha,
        )
    }

    fun withL(l: Float) = copy(l = l.coerceIn(0f, 1f))
    fun withS(s: Float) = copy(s = s.coerceIn(0f, 1f))
    fun rotate(degrees: Float) = copy(h = ((h + degrees) % 360f + 360f) % 360f)
}

internal fun Color.toHsl(): Hsl {
    val r = red
    val g = green
    val b = blue
    val maxC = max(r, max(g, b))
    val minC = min(r, min(g, b))
    val l = (maxC + minC) / 2f
    val d = maxC - minC
    if (d == 0f) return Hsl(0f, 0f, l)
    val s = d / (1f - abs(2f * l - 1f))
    val h = when (maxC) {
        r -> 60f * (((g - b) / d) % 6f)
        g -> 60f * ((b - r) / d + 2f)
        else -> 60f * ((r - g) / d + 4f)
    }
    return Hsl((h + 360f) % 360f, s.coerceIn(0f, 1f), l)
}

/** WCAG 2 contrast ratio between two opaque colours (1 to 21). */
fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance() + 0.05f
    val lb = b.luminance() + 0.05f
    return max(la, lb) / min(la, lb)
}

/**
 * Moves [base]'s lightness towards [darker] (or lighter) in small steps until it reaches
 * [minContrast] against [against]. Keeps hue and saturation, so presets keep their character.
 */
internal fun toneForContrast(base: Hsl, against: Color, minContrast: Float, darker: Boolean): Hsl {
    var tone = base
    repeat(100) {
        if (contrastRatio(tone.toColor(), against) >= minContrast) return tone
        tone = tone.withL(tone.l + if (darker) -0.01f else 0.01f)
    }
    return tone
}

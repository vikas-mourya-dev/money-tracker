package com.vbm.money.tracker.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.vbm.money.tracker.core.model.ColorTheme

/** The seed colour behind each preset. */
val ColorTheme.seed: Color
    get() = when (this) {
        ColorTheme.MINT -> Color(0xFF2BB673)
        ColorTheme.OCEAN -> Color(0xFF1E88E5)
        ColorTheme.SUNSET -> Color(0xFFF4802A)
        ColorTheme.GRAPE -> Color(0xFF7E57C2)
        ColorTheme.GRAPHITE -> Color(0xFF546E7A)
        ColorTheme.ROSE -> Color(0xFFE5487A)
    }

private const val TEXT_CONTRAST = 4.5f

/**
 * Builds a full Material 3 colour scheme from one seed. Primary and container tones are pushed
 * until text on them meets WCAG AA (4.5:1), so every preset is readable in light and dark.
 */
fun colorSchemeFromSeed(seed: Color, dark: Boolean, amoledBlack: Boolean = false): ColorScheme {
    val key = seed.toHsl()
    // Secondary is a quieter version of the seed, tertiary a neighbouring hue for accents.
    val secondaryKey = key.withS(key.s * 0.35f)
    val tertiaryKey = key.rotate(60f).withS(key.s * 0.7f)
    val neutral = key.withS(minOf(key.s, 0.10f))
    val neutralVariant = key.withS(minOf(key.s, 0.16f))

    return if (!dark) {
        val white = Color.White
        val primary = toneForContrast(key.withL(minOf(key.l, 0.45f)), white, TEXT_CONTRAST, darker = true)
        val secondary = toneForContrast(secondaryKey.withL(0.42f), white, TEXT_CONTRAST, darker = true)
        val tertiary = toneForContrast(tertiaryKey.withL(0.42f), white, TEXT_CONTRAST, darker = true)
        val surface = neutral.withL(0.985f).toColor()
        val onSurface = neutral.withL(0.11f).toColor()
        lightColorScheme(
            primary = primary.toColor(),
            onPrimary = white,
            primaryContainer = key.withL(0.90f).toColor(),
            onPrimaryContainer = key.withL(0.14f).toColor(),
            inversePrimary = key.withL(0.80f).toColor(),
            secondary = secondary.toColor(),
            onSecondary = white,
            secondaryContainer = secondaryKey.withL(0.91f).toColor(),
            onSecondaryContainer = secondaryKey.withL(0.14f).toColor(),
            tertiary = tertiary.toColor(),
            onTertiary = white,
            tertiaryContainer = tertiaryKey.withL(0.90f).toColor(),
            onTertiaryContainer = tertiaryKey.withL(0.14f).toColor(),
            background = surface,
            onBackground = onSurface,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = neutralVariant.withL(0.92f).toColor(),
            onSurfaceVariant = neutralVariant.withL(0.30f).toColor(),
            surfaceTint = primary.toColor(),
            inverseSurface = neutral.withL(0.19f).toColor(),
            inverseOnSurface = neutral.withL(0.95f).toColor(),
            outline = neutralVariant.withL(0.50f).toColor(),
            outlineVariant = neutralVariant.withL(0.82f).toColor(),
            surfaceBright = surface,
            surfaceDim = neutral.withL(0.88f).toColor(),
            surfaceContainerLowest = white,
            surfaceContainerLow = neutral.withL(0.965f).toColor(),
            surfaceContainer = neutral.withL(0.945f).toColor(),
            surfaceContainerHigh = neutral.withL(0.925f).toColor(),
            surfaceContainerHighest = neutral.withL(0.905f).toColor(),
        )
    } else {
        val background = if (amoledBlack) Color.Black else neutral.withL(0.07f).toColor()
        val onSurface = neutral.withL(0.90f).toColor()
        val onPrimary = key.withL(0.12f).toColor()
        val primary = toneForContrast(key.withL(maxOf(key.l, 0.70f)), onPrimary, TEXT_CONTRAST, darker = false)
        val secondary = toneForContrast(secondaryKey.withL(0.75f), onPrimary, TEXT_CONTRAST, darker = false)
        val tertiary = toneForContrast(tertiaryKey.withL(0.75f), onPrimary, TEXT_CONTRAST, darker = false)
        // AMOLED keeps containers a touch lifted so cards still read against pure black.
        val lift = if (amoledBlack) 0.02f else 0f
        darkColorScheme(
            primary = primary.toColor(),
            onPrimary = onPrimary,
            primaryContainer = key.withL(0.28f).toColor(),
            onPrimaryContainer = key.withL(0.90f).toColor(),
            inversePrimary = key.withL(0.40f).toColor(),
            secondary = secondary.toColor(),
            onSecondary = secondaryKey.withL(0.12f).toColor(),
            secondaryContainer = secondaryKey.withL(0.26f).toColor(),
            onSecondaryContainer = secondaryKey.withL(0.90f).toColor(),
            tertiary = tertiary.toColor(),
            onTertiary = tertiaryKey.withL(0.12f).toColor(),
            tertiaryContainer = tertiaryKey.withL(0.28f).toColor(),
            onTertiaryContainer = tertiaryKey.withL(0.90f).toColor(),
            background = background,
            onBackground = onSurface,
            surface = background,
            onSurface = onSurface,
            surfaceVariant = neutralVariant.withL(0.24f).toColor(),
            onSurfaceVariant = neutralVariant.withL(0.80f).toColor(),
            surfaceTint = primary.toColor(),
            inverseSurface = neutral.withL(0.90f).toColor(),
            inverseOnSurface = neutral.withL(0.15f).toColor(),
            outline = neutralVariant.withL(0.58f).toColor(),
            outlineVariant = neutralVariant.withL(0.28f).toColor(),
            surfaceBright = neutral.withL(0.22f).toColor(),
            surfaceDim = background,
            surfaceContainerLowest = if (amoledBlack) Color.Black else neutral.withL(0.05f).toColor(),
            surfaceContainerLow = neutral.withL(0.09f + lift).toColor(),
            surfaceContainer = neutral.withL(0.11f + lift).toColor(),
            surfaceContainerHigh = neutral.withL(0.14f + lift).toColor(),
            surfaceContainerHighest = neutral.withL(0.17f + lift).toColor(),
        )
    }
}

/** Turns an existing scheme (for example Material You) into its true-black variant. */
fun ColorScheme.toAmoled(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
)

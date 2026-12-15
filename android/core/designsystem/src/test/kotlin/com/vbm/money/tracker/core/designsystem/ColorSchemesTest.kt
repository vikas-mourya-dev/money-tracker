package com.vbm.money.tracker.core.designsystem

import androidx.compose.ui.graphics.Color
import com.vbm.money.tracker.core.designsystem.theme.DarkMoneyColors
import com.vbm.money.tracker.core.designsystem.theme.LightMoneyColors
import com.vbm.money.tracker.core.designsystem.theme.colorSchemeFromSeed
import com.vbm.money.tracker.core.designsystem.theme.contrastRatio
import com.vbm.money.tracker.core.designsystem.theme.seed
import com.vbm.money.tracker.core.model.ColorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every preset, in light, dark and AMOLED, must keep text readable (WCAG AA, 4.5:1). */
class ColorSchemesTest {
    private val variants = ColorTheme.entries.flatMap { theme ->
        listOf(
            "$theme light" to colorSchemeFromSeed(theme.seed, dark = false),
            "$theme dark" to colorSchemeFromSeed(theme.seed, dark = true),
            "$theme amoled" to colorSchemeFromSeed(theme.seed, dark = true, amoledBlack = true),
        )
    }

    private fun assertReadable(label: String, fg: Color, bg: Color) {
        val ratio = contrastRatio(fg, bg)
        assertTrue("$label contrast was $ratio", ratio >= 4.5f)
    }

    @Test
    fun textOnPrimarySecondaryTertiaryIsReadable() {
        variants.forEach { (name, s) ->
            assertReadable("$name onPrimary", s.onPrimary, s.primary)
            assertReadable("$name onSecondary", s.onSecondary, s.secondary)
            assertReadable("$name onTertiary", s.onTertiary, s.tertiary)
        }
    }

    @Test
    fun textOnContainersAndSurfacesIsReadable() {
        variants.forEach { (name, s) ->
            assertReadable("$name onPrimaryContainer", s.onPrimaryContainer, s.primaryContainer)
            assertReadable("$name onSurface", s.onSurface, s.surface)
            assertReadable("$name onSurfaceVariant", s.onSurfaceVariant, s.surface)
            assertReadable("$name onSurface on card", s.onSurface, s.surfaceContainerHigh)
        }
    }

    @Test
    fun amoledIsTrueBlack() {
        ColorTheme.entries.forEach {
            val s = colorSchemeFromSeed(it.seed, dark = true, amoledBlack = true)
            assertEquals(Color.Black, s.background)
            assertEquals(Color.Black, s.surface)
        }
    }

    @Test
    fun moneyColorsReadableOnSurfaces() {
        ColorTheme.entries.forEach {
            val light = colorSchemeFromSeed(it.seed, dark = false)
            val dark = colorSchemeFromSeed(it.seed, dark = true)
            assertReadable("$it income light", LightMoneyColors.income, light.surface)
            assertReadable("$it expense light", LightMoneyColors.expense, light.surface)
            assertReadable("$it income dark", DarkMoneyColors.income, dark.surface)
            assertReadable("$it expense dark", DarkMoneyColors.expense, dark.surface)
        }
    }
}

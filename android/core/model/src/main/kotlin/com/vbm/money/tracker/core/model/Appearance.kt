package com.vbm.money.tracker.core.model

/** Light, dark or follow the system setting. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * The colour presets offered in Settings. Each one is a single seed colour; the design system
 * derives the full light and dark palettes from it.
 */
enum class ColorTheme { MINT, OCEAN, SUNSET, GRAPE, GRAPHITE, ROSE }

/** Everything the user can choose about how the app looks. */
data class Appearance(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorTheme: ColorTheme = ColorTheme.MINT,
    /** Material You colours from the wallpaper (Android 12+). Overrides [colorTheme] when on. */
    val useDynamicColor: Boolean = false,
    /** True black surfaces in dark mode, kinder to OLED screens. */
    val amoledBlack: Boolean = false,
)

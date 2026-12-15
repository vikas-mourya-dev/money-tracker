package com.vbm.money.tracker.core.designsystem.theme

import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.model.ThemeMode

/** Whether the app should draw dark, given the user's choice and the system setting. */
@Composable
@ReadOnlyComposable
fun Appearance.isDark(): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/** True on Android 12+, where Material You wallpaper colours exist. */
val supportsDynamicColor: Boolean
    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S) get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
fun MoneyTrackerTheme(
    appearance: Appearance = Appearance(),
    darkTheme: Boolean = appearance.isDark(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val amoled = darkTheme && appearance.amoledBlack
    val useDynamic = appearance.useDynamicColor && supportsDynamicColor
    val colorScheme = remember(appearance, darkTheme, useDynamic) {
        if (useDynamic) {
            val dynamic = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (amoled) dynamic.toAmoled() else dynamic
        } else {
            colorSchemeFromSeed(appearance.colorTheme.seed, dark = darkTheme, amoledBlack = amoled)
        }
    }
    CompositionLocalProvider(
        LocalMoneyColors provides if (darkTheme) DarkMoneyColors else LightMoneyColors,
        LocalReducedMotion provides rememberSystemReducedMotion(),
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MoneyTypography,
            shapes = MoneyShapes,
            content = content,
        )
    }
}

/** Shortcut for the app-specific tokens: `MoneyTheme.money.income`. */
object MoneyTheme {
    val money: MoneyColors
        @Composable @ReadOnlyComposable get() = LocalMoneyColors.current

    val reducedMotion: Boolean
        @Composable @ReadOnlyComposable get() = LocalReducedMotion.current
}

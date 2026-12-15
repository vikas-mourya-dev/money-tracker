package com.vbm.money.tracker.core.designsystem.theme

import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/** Shared motion values. Every animation reads them so the system "remove animations" setting is respected. */
object Motion {
    const val ICON_DRAW_MS = 250
    const val SHORT_MS = 200
    const val MEDIUM_MS = 350
    const val COUNTER_MS = 600

    fun <T> gentleSpring(): AnimationSpec<T> =
        spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)
}

/** True when the user switched animations off in Android settings. */
val LocalReducedMotion = staticCompositionLocalOf { false }

@Composable
internal fun rememberSystemReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** A tween that turns into an instant change when motion is reduced. */
fun <T> motionTween(durationMs: Int, reduced: Boolean): AnimationSpec<T> =
    if (reduced) snap() else tween(durationMs)

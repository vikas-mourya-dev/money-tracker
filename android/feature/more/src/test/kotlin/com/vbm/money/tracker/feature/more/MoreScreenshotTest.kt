package com.vbm.money.tracker.feature.more

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vbm.money.tracker.core.designsystem.theme.MoneyTrackerTheme
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.model.ColorTheme
import com.vbm.money.tracker.core.model.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h1000dp-xhdpi")
class MoreScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun shot(name: String, appearance: Appearance, dark: Boolean) {
        compose.setContent {
            MoneyTrackerTheme(appearance, darkTheme = dark) {
                Surface { MoreContent(appearance, {}, {}, {}, {}, {}, {}) }
            }
        }
        compose.onRoot().captureRoboImage("screenshots/more/more_$name.png")
    }

    @Test
    fun sunsetLight() = shot("sunset_light", Appearance(ThemeMode.LIGHT, ColorTheme.SUNSET), dark = false)

    @Test
    fun grapeAmoled() = shot("grape_amoled", Appearance(ThemeMode.DARK, ColorTheme.GRAPE, amoledBlack = true), dark = true)
}

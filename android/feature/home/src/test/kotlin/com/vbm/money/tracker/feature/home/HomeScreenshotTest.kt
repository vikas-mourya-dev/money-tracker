package com.vbm.money.tracker.feature.home

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vbm.money.tracker.core.designsystem.theme.MoneyTrackerTheme
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.model.ColorTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h860dp-xhdpi")
class HomeScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun shot(name: String, appearance: Appearance, dark: Boolean) {
        compose.setContent {
            MoneyTrackerTheme(appearance, darkTheme = dark) {
                Surface { HomeScreen(onAddClick = {}, hourOfDay = 9) }
            }
        }
        compose.onRoot().captureRoboImage("screenshots/home/home_$name.png")
    }

    @Test
    fun light() = shot("mint_light", Appearance(colorTheme = ColorTheme.MINT), dark = false)

    @Test
    fun dark() = shot("ocean_dark", Appearance(colorTheme = ColorTheme.OCEAN), dark = true)
}

package com.vbm.money.tracker.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vbm.money.tracker.core.designsystem.component.AmountText
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.MoneyTheme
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
@Config(sdk = [36], qualifiers = "w400dp-h800dp-xhdpi")
class DesignSystemScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @OptIn(ExperimentalLayoutApi::class)
    @Test
    fun iconGallery() {
        compose.setContent {
            MoneyTrackerTheme(Appearance()) {
                Surface {
                    FlowRow(
                        Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ScribbleIcons.all.forEach { glyph ->
                            Column(Modifier.width(64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                ScribbleIcon(glyph, contentDescription = glyph.name, size = 40.dp)
                                Text(glyph.name, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("screenshots/designsystem/icon_gallery.png")
    }

    @Test
    fun colorThemesLight() = themes(dark = false, amoled = false, name = "light")

    @Test
    fun colorThemesDark() = themes(dark = true, amoled = false, name = "dark")

    @Test
    fun colorThemesAmoled() = themes(dark = true, amoled = true, name = "amoled")

    private fun themes(dark: Boolean, amoled: Boolean, name: String) {
        compose.setContent {
            Column {
                ColorTheme.entries.forEach { theme ->
                    MoneyTrackerTheme(Appearance(colorTheme = theme, amoledBlack = amoled), darkTheme = dark) {
                        val c = MaterialTheme.colorScheme
                        Row(
                            Modifier.background(c.background).padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(44.dp).background(c.primary, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center,
                            ) { ScribbleIcon(ScribbleIcons.Wallet, null, tint = c.onPrimary) }
                            Box(Modifier.size(44.dp).background(c.primaryContainer, RoundedCornerShape(12.dp)))
                            Box(Modifier.size(44.dp).background(c.secondary, RoundedCornerShape(12.dp)))
                            Box(Modifier.size(44.dp).background(c.tertiary, RoundedCornerShape(12.dp)))
                            Column(
                                Modifier.background(c.surfaceContainerHigh, RoundedCornerShape(12.dp)).padding(8.dp),
                            ) {
                                Text(theme.name, color = c.onSurface, style = MaterialTheme.typography.labelLarge)
                                AmountText(123456, color = MoneyTheme.money.expense, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("screenshots/designsystem/color_themes_$name.png")
    }
}

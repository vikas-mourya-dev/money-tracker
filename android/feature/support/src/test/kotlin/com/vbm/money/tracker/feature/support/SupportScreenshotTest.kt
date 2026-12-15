package com.vbm.money.tracker.feature.support

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vbm.money.tracker.core.designsystem.theme.MoneyTrackerTheme
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.model.ColorTheme
import com.vbm.money.tracker.core.model.ThemeMode
import com.vbm.money.tracker.core.model.TicketKind
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h1200dp-xhdpi")
class SupportScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun shot(name: String, appearance: Appearance, dark: Boolean, content: @Composable () -> Unit) {
        compose.setContent { MoneyTrackerTheme(appearance, darkTheme = dark) { Surface { content() } } }
        compose.onRoot().captureRoboImage("screenshots/support/$name.png")
    }

    @Test
    fun supportHome() = shot("support_mint_light", Appearance(ThemeMode.LIGHT, ColorTheme.MINT), false) {
        SupportContent(SupportUiState(signedIn = true, appVersion = "1.0.0 (10)"), {}, {}, {}, openQuestion = 1)
    }

    @Test
    fun bugReport() = shot("contact_bug_rose_dark", Appearance(ThemeMode.DARK, ColorTheme.ROSE), true) {
        ContactContent(
            ContactUiState(
                form = ContactForm(
                    kind = TicketKind.BUG,
                    subject = "App closes when I add a source",
                    message = "I open Sources, tap Add, type HDFC and press Save. The app closes instead of saving.",
                ),
                email = "asha@example.com",
                diagnostics = "app=1.0.0 (10)\ndevice=Pixel 9, Android 16 (API 36)\nsignedIn=true\npendingChanges=2",
            ),
            {}, {}, {},
        )
    }

    @Test
    fun sent() = shot("contact_sent_sunset_light", Appearance(ThemeMode.LIGHT, ColorTheme.SUNSET), false) {
        ContactContent(ContactUiState(email = "asha@example.com", sentId = "7f1c2a90-0000"), {}, {}, {})
    }
}

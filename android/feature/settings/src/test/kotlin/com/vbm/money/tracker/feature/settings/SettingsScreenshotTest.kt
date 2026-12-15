package com.vbm.money.tracker.feature.settings

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vbm.money.tracker.core.designsystem.theme.MoneyTrackerTheme
import com.vbm.money.tracker.core.model.AlertSettings
import com.vbm.money.tracker.core.model.AppLockSettings
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.model.ColorTheme
import com.vbm.money.tracker.core.model.Profile
import com.vbm.money.tracker.core.model.SignedInUser
import com.vbm.money.tracker.core.model.SummaryEmails
import com.vbm.money.tracker.core.model.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.UUID

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h1400dp-xhdpi")
class SettingsScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun shot(name: String, appearance: Appearance, dark: Boolean, state: SettingsUiState, abilities: DeviceAbilities = DeviceAbilities()) {
        compose.setContent {
            MoneyTrackerTheme(appearance, darkTheme = dark) { Surface { SettingsContent(state, abilities, SettingsActions()) } }
        }
        compose.onRoot().captureRoboImage("screenshots/settings/$name.png")
    }

    @Test
    fun signedIn() = shot(
        "signed_in_ocean_light",
        Appearance(ThemeMode.LIGHT, ColorTheme.OCEAN),
        dark = false,
        state = SettingsUiState(
            user = SignedInUser(UUID(1, 1), "asha@example.com", "Asha Rao", emailVerified = true),
            account = AccountPart(
                profile = Profile("asha@example.com", "Asha Rao", emailVerified = true, hasPassword = true),
                alerts = AlertSettings(budgetAlerts = true, largeTransactionAbove = 500_000, summaryEmails = SummaryEmails.WEEKLY),
            ),
            appLock = AppLockSettings(enabled = true, afterSeconds = 60),
        ),
    )

    @Test
    fun guestWithoutScreenLock() = shot(
        "guest_grape_dark",
        Appearance(ThemeMode.DARK, ColorTheme.GRAPE),
        dark = true,
        state = SettingsUiState(),
        abilities = DeviceAbilities(canLock = false, notificationsAllowed = false),
    )
}

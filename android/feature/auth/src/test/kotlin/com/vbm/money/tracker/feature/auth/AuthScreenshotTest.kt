package com.vbm.money.tracker.feature.auth

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vbm.money.tracker.core.data.GuestDataSummary
import com.vbm.money.tracker.core.data.ImportReport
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
@Config(sdk = [36], qualifiers = "w400dp-h900dp-xhdpi")
class AuthScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun shot(name: String, appearance: Appearance, dark: Boolean, content: @Composable () -> Unit) {
        compose.setContent { MoneyTrackerTheme(appearance, darkTheme = dark) { Surface { content() } } }
        compose.onRoot().captureRoboImage("screenshots/auth/$name.png")
    }

    private fun auth(state: AuthUiState) = @Composable {
        AuthContent(state, {}, {}, {}, {}, {}, {}, {}, {}, { true })
    }

    @Test
    fun signInLight() = shot("sign_in_ocean_light", Appearance(ThemeMode.LIGHT, ColorTheme.OCEAN), false,
        auth(AuthUiState(AuthForm(email = "asha@example.com", password = "secret-pass"), googleAvailable = true, serverAddress = "http://192.168.1.20:8080/money-tracker/")),
    )

    @Test
    fun signUpDarkWithError() = shot("sign_up_grape_dark_error", Appearance(ThemeMode.DARK, ColorTheme.GRAPE), true,
        auth(
            AuthUiState(
                AuthForm(mode = AuthMode.SIGN_UP, fullName = "Asha", email = "asha@", password = "short",
                    problem = AuthProblem.Server("An account with this email already exists.")),
                googleAvailable = false,
                serverAddress = null,
            ),
        ),
    )

    @Test
    fun forgotPasswordCode() = shot("forgot_password_code_ocean_light", Appearance(ThemeMode.LIGHT, ColorTheme.OCEAN), false) {
        ForgotPasswordForm(
            ForgotState(codeSent = true, email = "asha@example.com", code = "4829", password = "newpass1", confirm = "newpass", resendIn = 42),
            {}, {}, {}, {}, {}, {}, {},
        )
    }

    @Test
    fun guestDataChoose() = shot("guest_data_choose_sunset_light", Appearance(ThemeMode.LIGHT, ColorTheme.SUNSET), false) {
        GuestDataContent(GuestDataUiState(email = "asha@example.com", summary = GuestDataSummary(3, 2, 148)), {}, {}, {})
    }

    @Test
    fun guestDataDone() = shot("guest_data_done_mint_dark", Appearance(ThemeMode.DARK, ColorTheme.MINT), true) {
        GuestDataContent(
            GuestDataUiState(
                email = "asha@example.com",
                summary = GuestDataSummary(3, 2, 148),
                step = GuestDataStep.DONE,
                report = ImportReport(moved = 150, alreadyThere = 2, renamed = listOf("Cash (phone)"), refused = 1),
            ),
            {}, {}, {},
        )
    }
}

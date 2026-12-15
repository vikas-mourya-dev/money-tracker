package com.vbm.money.tracker.feature.more

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vbm.money.tracker.core.data.SyncStatusInfo
import com.vbm.money.tracker.core.designsystem.theme.MoneyTrackerTheme
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.model.ColorTheme
import com.vbm.money.tracker.core.model.SignedInUser
import com.vbm.money.tracker.core.model.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.UUID

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h1000dp-xhdpi")
class MoreScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun shot(name: String, appearance: Appearance, dark: Boolean, account: AccountUi = AccountUi()) {
        compose.setContent {
            MoneyTrackerTheme(appearance, darkTheme = dark) {
                Surface { MoreContent(appearance, account, AccountActions(), {}, {}, {}, {}, {}, {}) }
            }
        }
        compose.onRoot().captureRoboImage("screenshots/more/more_$name.png")
    }

    @Test
    fun sunsetLight() = shot("sunset_light", Appearance(ThemeMode.LIGHT, ColorTheme.SUNSET), dark = false)

    @Test
    fun signedInOceanDark() = shot(
        "signed_in_ocean_dark",
        Appearance(ThemeMode.DARK, ColorTheme.OCEAN),
        dark = true,
        account = AccountUi(
            user = SignedInUser(UUID(1, 1), "asha@example.com", "Asha Rao", emailVerified = false),
            sync = SyncStatusInfo(signedIn = true, lastSyncedAt = System.currentTimeMillis() - 5 * 60_000, pending = 2,
                problems = 0, running = false, lastError = null),
            serverAddress = "http://192.168.1.20:8080/money-tracker/",
        ),
    )

    @Test
    fun grapeAmoled() = shot("grape_amoled", Appearance(ThemeMode.DARK, ColorTheme.GRAPE, amoledBlack = true), dark = true)
}

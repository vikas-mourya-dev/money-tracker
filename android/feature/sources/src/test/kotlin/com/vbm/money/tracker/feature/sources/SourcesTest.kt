package com.vbm.money.tracker.feature.sources

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vbm.money.tracker.core.designsystem.theme.MoneyTrackerTheme
import com.vbm.money.tracker.core.model.Account
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.model.ColorTheme
import com.vbm.money.tracker.core.model.MoneyDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.UUID

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h800dp-xhdpi")
class SourcesTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun parsesRupees() {
        assertEquals(125050L, parseRupees("1,250.50"))
        assertEquals(-50000L, parseRupees("-500"))
        assertNull(parseRupees(""))
        assertEquals("1250.5", formatRupees(125050))
    }

    @Test
    fun screenshot() {
        fun id(n: Int) = UUID(0, n.toLong())
        val state = SourcesUiState(
            active = listOf(
                Account(id(1), "Cash", AccountType.CASH, "INR", 0, 250_000, null, null, false),
                Account(id(2), "HDFC savings", AccountType.BANK, "INR", 0, 4_215_050, null, "#1E88E5", false),
                Account(id(3), "Credit card", AccountType.CARD, "INR", 0, -1_250_000, null, "#8E24AA", false),
            ),
            archived = listOf(Account(id(4), "Old wallet", AccountType.WALLET, "INR", 0, 0, null, null, true)),
            defaults = MoneyDefaults(id(1), id(2)),
        )
        compose.setContent {
            MoneyTrackerTheme(Appearance(colorTheme = ColorTheme.OCEAN), darkTheme = false) {
                Surface { SourcesContent(state, {}, {}, {}, {}, {}, { _, _ -> }) }
            }
        }
        compose.onRoot().captureRoboImage("screenshots/sources/sources_ocean_light.png")
    }
}

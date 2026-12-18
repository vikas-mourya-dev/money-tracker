package com.vbm.money.tracker.feature.categories

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vbm.money.tracker.core.designsystem.theme.MoneyTrackerTheme
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.model.Category
import com.vbm.money.tracker.core.model.CategoryType
import com.vbm.money.tracker.core.model.ColorTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.UUID

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h1000dp-xhdpi")
class CategoriesScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun screenshot() {
        fun c(n: Int, name: String, icon: String, color: String, system: Boolean) =
            Category(UUID(0, n.toLong()), name, CategoryType.EXPENSE, icon, color, system, null, false)
        val state = CategoriesUiState(
            categories = listOf(
                c(1, "Pet care", "heart-pulse", "#FB8C00", false),
                c(2, "Chai", "utensils", "#6D4C41", false),
                c(3, "Food and dining", "utensils", "#E53935", true).copy(pinned = true, pinOrder = 2),
                c(4, "Groceries", "shopping-cart", "#D81B60", true),
                c(5, "Rent", "home", "#8E24AA", true),
                c(6, "Bills and utilities", "bolt", "#5E35B1", true),
                c(7, "Fuel", "gas-pump", "#1E88E5", true).copy(pinned = true, pinOrder = 1),
                c(8, "Education", "graduation-cap", "#00897B", true).copy(hidden = true),
            ),
        )
        compose.setContent {
            MoneyTrackerTheme(Appearance(colorTheme = ColorTheme.GRAPE), darkTheme = true) {
                Surface { CategoriesContent(state, {}, {}, {}, {}, { _, _ -> }) }
            }
        }
        compose.onRoot().captureRoboImage("screenshots/categories/categories_grape_dark.png")
    }
}

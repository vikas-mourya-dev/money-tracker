package com.vbm.money.tracker.feature.transactions

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vbm.money.tracker.core.designsystem.theme.MoneyTrackerTheme
import com.vbm.money.tracker.core.model.Account
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.model.Category
import com.vbm.money.tracker.core.model.CategoryType
import com.vbm.money.tracker.core.model.ColorTheme
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.model.TransactionType
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.util.UUID

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h900dp-xhdpi")
class AddSheetScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun id(n: Int) = UUID(0, n.toLong())
    private val accounts = listOf(
        Account(id(1), "Cash", AccountType.CASH, "INR", 0, 250_000, null, null, false),
        Account(id(2), "HDFC", AccountType.BANK, "INR", 0, 4_000_000, null, null, false),
        Account(id(3), "Paytm", AccountType.WALLET, "INR", 0, 50_000, null, null, false),
    )
    private val transferCategories = listOf(
        Category(id(20), "Savings", CategoryType.TRANSFER, "bank", "#00897B", true, null, false),
        Category(id(21), "Investment", CategoryType.TRANSFER, "investment", "#3949AB", true, null, false),
        Category(id(22), "Credit card bill", CategoryType.TRANSFER, "card", "#8E24AA", true, null, false),
        Category(id(23), "Cash withdrawal", CategoryType.TRANSFER, "cash", "#6D4C41", true, null, false),
    )

    private val categories = listOf(
        Category(id(10), "Food and dining", CategoryType.EXPENSE, "utensils", "#E53935", true, null, false),
        Category(id(11), "Groceries", CategoryType.EXPENSE, "shopping-cart", "#D81B60", true, null, false),
        Category(id(12), "Transport", CategoryType.EXPENSE, "bus", "#3949AB", true, null, false, pinned = true, pinOrder = 1),
        Category(id(13), "Shopping", CategoryType.EXPENSE, "shopping-bag", "#039BE5", true, null, false),
        Category(id(14), "Bills", CategoryType.EXPENSE, "bolt", "#5E35B1", true, null, false),
        Category(id(15), "Rent", CategoryType.EXPENSE, "home", "#8E24AA", true, null, false),
        Category(id(16), "Fuel", CategoryType.EXPENSE, "gas-pump", "#1E88E5", true, null, false),
        Category(id(18), "Subscriptions", CategoryType.EXPENSE, "repeat", "#6D4C41", true, null, false),
        Category(id(19), "Entertainment", CategoryType.EXPENSE, "film", "#FB8C00", true, null, false),
        Category(id(17), "Health", CategoryType.EXPENSE, "heart-pulse", "#00ACC1", true, null, false, hidden = true),
        Category(
            com.vbm.money.tracker.core.data.CategoryRepository.fallbackId(CategoryType.EXPENSE)!!, "Other expense",
            CategoryType.EXPENSE, "ellipsis", "#9E9E9E", true, null, false,
        ),
    )

    private fun shot(name: String, form: AddForm, dark: Boolean) {
        compose.setContent {
            MoneyTrackerTheme(Appearance(colorTheme = ColorTheme.MINT), darkTheme = dark) {
                Surface {
                    AddTransactionForm(
                        state = AddUiState(form, accounts, if (form.type == TransactionType.TRANSFER) transferCategories else categories, true),
                        onType = {}, onAmount = {}, onCategory = {}, onSource = {},
                        onDestination = {}, onDate = {}, onNote = {}, onSave = {}, focusAmount = false,
                    )
                }
            }
        }
        compose.onRoot().captureRoboImage("screenshots/transactions/add_$name.png")
    }

    @Test
    fun expenseWithSum() = shot(
        "expense_light",
        AddForm(amountText = "120+45.5", categoryId = id(10), sourceId = id(1), date = LocalDate.of(2026, 12, 15), note = "Lunch"),
        dark = false,
    )

    @Test
    fun newExpenseNoNoteNoCategory() = shot(
        "new_expense_light",
        AddForm(amountText = "250", sourceId = id(1), date = LocalDate.of(2026, 12, 15)),
        dark = false,
    )

    @Test
    fun transferDark() = shot(
        "transfer_dark",
        AddForm(type = TransactionType.TRANSFER, amountText = "2000", sourceId = id(2), destinationId = id(1), date = LocalDate.of(2026, 12, 15)),
        dark = true,
    )
}

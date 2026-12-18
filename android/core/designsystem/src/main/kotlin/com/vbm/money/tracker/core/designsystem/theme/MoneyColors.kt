package com.vbm.money.tracker.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Money colours stay the same whatever colour theme is picked, so green always means money in
 * and red always means money out.
 */
@Immutable
data class MoneyColors(
    val income: Color,
    val expense: Color,
    val transfer: Color,
    val incomeContainer: Color,
    val expenseContainer: Color,
    /** A budget near its limit: amber, between fine and over. */
    val warning: Color = Color(0xFFB26A00),
)

val LightMoneyColors = MoneyColors(
    income = Color(0xFF1B7F3B),
    expense = Color(0xFFC62828),
    transfer = Color(0xFF3D5AFE),
    incomeContainer = Color(0xFFDDF3E3),
    expenseContainer = Color(0xFFFDE1E0),
)

val DarkMoneyColors = MoneyColors(
    income = Color(0xFF6FD08C),
    expense = Color(0xFFFF8A80),
    transfer = Color(0xFF9FA8FF),
    incomeContainer = Color(0xFF173B22),
    expenseContainer = Color(0xFF4A1C1A),
    warning = Color(0xFFFFB74D),
)

val LocalMoneyColors = staticCompositionLocalOf { LightMoneyColors }

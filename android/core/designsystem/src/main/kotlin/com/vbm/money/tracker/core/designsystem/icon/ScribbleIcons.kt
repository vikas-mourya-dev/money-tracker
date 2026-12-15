package com.vbm.money.tracker.core.designsystem.icon

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * The first scribble icon set (M0): navigation, money source types and the most used categories.
 * Each icon is drawn on a 24 x 24 grid with about 2 units of padding.
 */
object ScribbleIcons {
    // ---- Navigation and actions ----
    val Home = scribbleGlyph("home") {
        line(3f, 11f, 12f, 3.5f, 21f, 11f)
        line(5.5f, 9.5f, 5.5f, 20f, 18.5f, 20f, 18.5f, 9.5f)
        line(10f, 20f, 10f, 14.5f, 14f, 14.5f, 14f, 20f)
    }
    val Dashboard = scribbleGlyph("dashboard") {
        circle(12f, 12f, 8.5f)
        line(12f, 12f, 12f, 3.8f)
        line(12f, 12f, 19.4f, 15.6f)
    }
    val Add = scribbleGlyph("add") {
        line(12f, 5f, 12f, 19f)
        line(5f, 12f, 19f, 12f)
    }
    val Reports = scribbleGlyph("reports") {
        line(3.5f, 20.5f, 20.5f, 20.5f)
        line(7f, 19.5f, 7f, 13f)
        line(12f, 19.5f, 12f, 6f)
        line(17f, 19.5f, 17f, 10f)
    }
    val More = scribbleGlyph("more") {
        circle(5.5f, 12f, 1.4f)
        circle(12f, 12f, 1.4f)
        circle(18.5f, 12f, 1.4f)
    }
    val Settings = scribbleGlyph("settings") {
        line(4f, 7f, 20f, 7f)
        line(4f, 12f, 20f, 12f)
        line(4f, 17f, 20f, 17f)
        circle(9f, 7f, 1.9f)
        circle(15f, 12f, 1.9f)
        circle(7.5f, 17f, 1.9f)
    }
    val Support = scribbleGlyph("support") {
        circle(12f, 12f, 8.5f)
        circle(12f, 12f, 3.5f)
        line(14.5f, 9.5f, 18f, 6f)
        line(9.5f, 9.5f, 6f, 6f)
        line(9.5f, 14.5f, 6f, 18f)
        line(14.5f, 14.5f, 18f, 18f)
    }
    val Check = scribbleGlyph("check") {
        line(5f, 12.5f, 10f, 17.5f, 19.5f, 6.5f)
    }

    // ---- Money source types (backend: CASH, BANK, CARD, WALLET, LOAN, INVESTMENT) ----
    val Cash = scribbleGlyph("cash") {
        box(2.5f, 6.5f, 21.5f, 17.5f, 2f)
        circle(12f, 12f, 3f)
        line(5.5f, 9.5f, 6.8f, 9.5f)
        line(17.2f, 14.5f, 18.5f, 14.5f)
    }
    val Bank = scribbleGlyph("bank") {
        polygon(3f, 9f, 12f, 4f, 21f, 9f)
        line(6f, 11.5f, 6f, 17f)
        line(10f, 11.5f, 10f, 17f)
        line(14f, 11.5f, 14f, 17f)
        line(18f, 11.5f, 18f, 17f)
        line(3f, 20f, 21f, 20f)
    }
    val Card = scribbleGlyph("card") {
        box(2.5f, 5.5f, 21.5f, 18.5f, 2.5f)
        line(2.5f, 10f, 21.5f, 10f)
        line(6f, 15f, 10f, 15f)
    }
    val Wallet = scribbleGlyph("wallet") {
        box(3f, 6.5f, 20.5f, 19.5f, 2.5f)
        box(14.5f, 10.5f, 21f, 15.5f, 1.5f)
        circle(17.2f, 13f, 0.6f)
        line(5f, 6.5f, 15.5f, 3.5f, 16.8f, 6.5f)
    }
    val Investment = scribbleGlyph("investment") {
        line(3f, 17f, 9f, 11f, 13f, 14.5f, 20.5f, 7f)
        line(15.5f, 6.5f, 21f, 6.5f, 21f, 12f)
    }

    // ---- Categories (keys match the backend's seeded category icons) ----
    val Food = scribbleGlyph("food") {
        line(3.5f, 11.5f, 20.5f, 11.5f)
        arc(12f, 11.5f, 8.5f, 0f, 180f)
        line(9f, 8.5f, 9.8f, 6.3f, 9f, 4f)
        line(14f, 8.5f, 14.8f, 6.3f, 14f, 4f)
    }
    val Groceries = scribbleGlyph("groceries") {
        line(2.5f, 4f, 5.5f, 4f, 8f, 15.5f, 18.5f, 15.5f, 20.5f, 7.5f, 6.5f, 7.5f)
        circle(9f, 19.5f, 1.3f)
        circle(17f, 19.5f, 1.3f)
    }
    val Transport = scribbleGlyph("transport") {
        box(5f, 3.5f, 19f, 18f, 3f)
        line(5f, 11f, 19f, 11f)
        line(8f, 6.5f, 16f, 6.5f)
        line(7.5f, 18f, 7.5f, 20.5f)
        line(16.5f, 18f, 16.5f, 20.5f)
        circle(8.3f, 14.5f, 0.7f)
        circle(15.7f, 14.5f, 0.7f)
    }
    val Shopping = scribbleGlyph("shopping") {
        polygon(5f, 8f, 19f, 8f, 20f, 20.5f, 4f, 20.5f)
        arc(12f, 8f, 3.5f, 180f, 180f)
    }
    val Health = scribbleGlyph("health") {
        // The classic heart curve, scaled into the 24 grid.
        curve(samples = 48, isClosed = true) { t ->
            val a = t * 2f * PI.toFloat()
            val x = 16f * sin(a).pow(3)
            val y = 13f * cos(a) - 5f * cos(2 * a) - 2f * cos(3 * a) - cos(4 * a)
            Offset(12f + x * 0.52f, 11.5f - y * 0.52f)
        }
    }
    val Gift = scribbleGlyph("gift") {
        box(4f, 10.5f, 20f, 20.5f, 1.5f)
        box(3f, 7f, 21f, 10.5f, 1.2f)
        line(12f, 7f, 12f, 20.5f)
        polygon(12f, 7f, 8.6f, 3.6f, 6.9f, 5.6f)
        polygon(12f, 7f, 15.4f, 3.6f, 17.1f, 5.6f)
    }
    val Travel = scribbleGlyph("travel") {
        box(3.5f, 7.5f, 20.5f, 19.5f, 2.5f)
        line(9f, 7.5f, 9f, 4.5f, 15f, 4.5f, 15f, 7.5f)
        line(8f, 7.5f, 8f, 19.5f)
        line(16f, 7.5f, 16f, 19.5f)
    }
    val Bills = scribbleGlyph("bills") {
        polygon(13.5f, 2.5f, 5.5f, 13.5f, 11.5f, 13.5f, 10f, 21.5f, 18.5f, 10f, 12.5f, 10f)
    }

    /** Every icon in the set, for previews and tests. */
    val all: List<ScribbleGlyph> = listOf(
        Home, Dashboard, Add, Reports, More, Settings, Support, Check,
        Cash, Bank, Card, Wallet, Investment,
        Food, Groceries, Transport, Shopping, Health, Gift, Travel, Bills,
    )

    /**
     * Looks up an icon by the key the backend stores on categories and sources
     * (see V3__seed_default_categories.sql). Keys without a drawing yet fall back to [More].
     */
    fun forKey(key: String?): ScribbleGlyph = when (key?.lowercase()) {
        "home" -> Home
        "utensils" -> Food
        "shopping-cart" -> Groceries
        "bus" -> Transport
        "shopping-bag" -> Shopping
        "heart-pulse" -> Health
        "gift" -> Gift
        "plane" -> Travel
        "bolt" -> Bills
        "landmark", "bank", "loan" -> Bank
        "cash" -> Cash
        "card" -> Card
        "wallet" -> Wallet
        "investment" -> Investment
        "plus-circle" -> Add
        else -> More
    }
}

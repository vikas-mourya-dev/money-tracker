package com.vbm.money.tracker.core.designsystem.icon

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * The scribble icon set: navigation, money source types and every category the backend seeds.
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
    val Lock = scribbleGlyph("lock") {
        line(5.5f, 11f, 18.5f, 11f, 18.5f, 20.5f, 5.5f, 20.5f, 5.5f, 11f)
        line(8.5f, 11f, 8.5f, 7.5f, 10f, 4.5f, 12f, 4f, 14f, 4.5f, 15.5f, 7.5f, 15.5f, 11f)
        line(12f, 14.5f, 12f, 17f)
    }
    val Bell = scribbleGlyph("bell") {
        line(5f, 17f, 6.5f, 15f, 6.5f, 10.5f, 8f, 6.5f, 12f, 4.5f, 16f, 6.5f, 17.5f, 10.5f, 17.5f, 15f, 19f, 17f, 5f, 17f)
        line(10f, 19.5f, 12f, 20.8f, 14f, 19.5f)
    }
    val Pin = scribbleGlyph("pin") {
        line(9f, 3.5f, 15f, 3.5f)
        line(10f, 3.8f, 10f, 9.5f, 7f, 13.5f, 17f, 13.5f, 14f, 9.5f, 14f, 3.8f)
        line(12f, 13.8f, 12f, 20.5f)
    }
    val Eye = scribbleGlyph("eye") {
        line(2.5f, 12f, 6f, 7.5f, 12f, 5.5f, 18f, 7.5f, 21.5f, 12f, 18f, 16.5f, 12f, 18.5f, 6f, 16.5f, 2.5f, 12f)
        line(12f, 9f, 14.6f, 10.2f, 15f, 12f, 14.6f, 13.8f, 12f, 15f, 9.4f, 13.8f, 9f, 12f, 9.4f, 10.2f, 12f, 9f)
    }
    val EyeOff = scribbleGlyph("eye-off") {
        line(2.5f, 12f, 6f, 7.5f, 12f, 5.5f, 18f, 7.5f, 21.5f, 12f, 18f, 16.5f, 12f, 18.5f, 6f, 16.5f, 2.5f, 12f)
        line(4f, 4f, 20f, 20f)
    }
    val ArrowUp = scribbleGlyph("arrow-up") {
        line(12f, 19.5f, 12f, 5f)
        line(6.5f, 10.5f, 12f, 4.8f, 17.5f, 10.5f)
    }
    val ArrowDown = scribbleGlyph("arrow-down") {
        line(12f, 4.5f, 12f, 19f)
        line(6.5f, 13.5f, 12f, 19.2f, 17.5f, 13.5f)
    }
    val Mail = scribbleGlyph("mail") {
        line(3.5f, 6f, 20.5f, 6f, 20.5f, 18f, 3.5f, 18f, 3.5f, 6f)
        line(3.8f, 6.5f, 12f, 13f, 20.2f, 6.5f)
    }
    val Download = scribbleGlyph("download") {
        line(12f, 3.5f, 12f, 15f)
        line(7.5f, 10.5f, 12f, 15f, 16.5f, 10.5f)
        line(4.5f, 16f, 4.5f, 20f, 19.5f, 20f, 19.5f, 16f)
    }
    val Trash = scribbleGlyph("trash") {
        line(4f, 6.5f, 20f, 6.5f)
        line(9.5f, 6.5f, 9.5f, 4f, 14.5f, 4f, 14.5f, 6.5f)
        line(6f, 6.5f, 7f, 20.5f, 17f, 20.5f, 18f, 6.5f)
        line(10f, 10f, 10.3f, 17f)
        line(14f, 10f, 13.7f, 17f)
    }
    val Info = scribbleGlyph("info") {
        circle(12f, 12f, 8.5f)
        line(12f, 11f, 12f, 16.5f)
        circle(12f, 7.8f, 0.6f)
    }
    val Bug = scribbleGlyph("bug") {
        circle(12f, 13.5f, 5f)
        line(9.5f, 8.5f, 10.5f, 6.5f, 13.5f, 6.5f, 14.5f, 8.5f)
        line(12f, 9f, 12f, 18.5f)
        line(7f, 13.5f, 3.5f, 13.5f)
        line(17f, 13.5f, 20.5f, 13.5f)
        line(7.8f, 10f, 4.5f, 8f)
        line(16.2f, 10f, 19.5f, 8f)
        line(7.8f, 17f, 4.5f, 19f)
        line(16.2f, 17f, 19.5f, 19f)
    }
    val Person = scribbleGlyph("person") {
        circle(12f, 8f, 4f)
        line(4.5f, 20.5f, 5.5f, 16.5f, 8.5f, 14f, 12f, 13.5f, 15.5f, 14f, 18.5f, 16.5f, 19.5f, 20.5f)
    }
    val Search = scribbleGlyph("search") {
        circle(10.5f, 10.5f, 6.5f)
        line(15.3f, 15.3f, 20.5f, 20.5f)
    }
    val Back = scribbleGlyph("back") {
        line(19.5f, 12f, 4.5f, 12f)
        line(10.5f, 5.5f, 4.5f, 12f, 10.5f, 18.5f)
    }
    val Check = scribbleGlyph("check") {
        line(5f, 12.5f, 10f, 17.5f, 19.5f, 6.5f)
    }
    val ChevronLeft = scribbleGlyph("chevron-left") {
        line(14.5f, 5.5f, 8f, 12f, 14.5f, 18.5f)
    }
    val ChevronRight = scribbleGlyph("chevron-right") {
        line(9.5f, 5.5f, 16f, 12f, 9.5f, 18.5f)
    }
    val Share = scribbleGlyph("share") {
        line(12f, 15f, 12f, 3.5f)
        line(7.5f, 8f, 12f, 3.5f, 16.5f, 8f)
        line(8f, 11f, 5f, 11f, 5f, 20.5f, 19f, 20.5f, 19f, 11f, 16f, 11f)
    }
    val Calendar = scribbleGlyph("calendar") {
        box(3.5f, 5.5f, 20.5f, 20.5f, 2f)
        line(3.5f, 10f, 20.5f, 10f)
        line(8f, 3.5f, 8f, 7f)
        line(16f, 3.5f, 16f, 7f)
        circle(8.5f, 14.5f, 0.9f)
        circle(12f, 14.5f, 0.9f)
        circle(15.5f, 14.5f, 0.9f)
    }
    val Note = scribbleGlyph("note") {
        line(14.5f, 20.5f, 5.5f, 20.5f, 5.5f, 3.5f, 18.5f, 3.5f, 18.5f, 16.5f, 14.5f, 20.5f, 14.5f, 16.5f, 18.5f, 16.5f)
        line(8.5f, 8f, 15.5f, 8f)
        line(8.5f, 12f, 15.5f, 12f)
    }
    val Idea = scribbleGlyph("idea") {
        arc(12f, 9.5f, 6f, 140f, 260f)
        line(8.2f, 13.5f, 9.5f, 17f, 14.5f, 17f, 15.8f, 13.5f)
        line(10f, 20f, 14f, 20f)
    }
    val TrendUp = scribbleGlyph("trend-up") {
        line(3.5f, 17.5f, 9.5f, 11.5f, 13f, 15f, 20.5f, 7f)
        line(15f, 7f, 20.5f, 7f, 20.5f, 12.5f)
    }
    val TrendDown = scribbleGlyph("trend-down") {
        line(3.5f, 7f, 9.5f, 13f, 13f, 9.5f, 20.5f, 17.5f)
        line(15f, 17.5f, 20.5f, 17.5f, 20.5f, 12f)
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

    // ---- More category icons (the rest of the backend's seeded keys) ----
    val Briefcase = scribbleGlyph("briefcase") {
        box(3f, 8f, 21f, 19.5f, 2f)
        line(9f, 8f, 9f, 5f, 15f, 5f, 15f, 8f)
        line(3f, 13f, 21f, 13f)
    }
    val Store = scribbleGlyph("store") {
        line(3f, 9f, 4.5f, 4.5f, 19.5f, 4.5f, 21f, 9f)
        arc(6f, 9f, 3f, 0f, 180f)
        arc(12f, 9f, 3f, 0f, 180f)
        arc(18f, 9f, 3f, 0f, 180f)
        line(4.5f, 12f, 4.5f, 20f, 19.5f, 20f, 19.5f, 12f)
        line(10f, 20f, 10f, 15.5f, 14f, 15.5f, 14f, 20f)
    }
    val Percent = scribbleGlyph("percent") {
        line(18.5f, 5.5f, 5.5f, 18.5f)
        circle(7f, 7f, 2.2f)
        circle(17f, 17f, 2.2f)
    }
    val Refund = scribbleGlyph("refund") {
        arc(13f, 13f, 6.5f, 180f, 260f)
        line(3.5f, 9f, 6.5f, 13f, 9.5f, 9.5f)
    }
    val Fuel = scribbleGlyph("fuel") {
        box(4.5f, 4f, 14f, 20.5f, 1.5f)
        box(6.5f, 6.5f, 12f, 10.5f, 1f)
        line(14f, 9f, 17.5f, 11f, 17.5f, 17f, 19.5f, 17f, 19.5f, 8f, 17f, 5.5f)
    }
    val Education = scribbleGlyph("education") {
        polygon(2.5f, 9.5f, 12f, 5f, 21.5f, 9.5f, 12f, 14f)
        line(6.5f, 11.5f, 6.5f, 16f, 12f, 18.5f, 17.5f, 16f, 17.5f, 11.5f)
        line(21.5f, 9.5f, 21.5f, 15f)
    }
    val Film = scribbleGlyph("film") {
        box(3.5f, 9f, 20.5f, 20f, 1.5f)
        polygon(3.5f, 9f, 3f, 5.5f, 19.5f, 3.5f, 20f, 7f)
        line(8.5f, 5f, 10f, 8f)
        line(14f, 4.3f, 15.5f, 7.3f)
    }
    val Repeat = scribbleGlyph("repeat") {
        line(4f, 11f, 4f, 7.5f, 19f, 7.5f)
        line(16f, 4.5f, 19.5f, 7.5f, 16f, 10.5f)
        line(20f, 13f, 20f, 16.5f, 5f, 16.5f)
        line(8f, 13.5f, 4.5f, 16.5f, 8f, 19.5f)
    }
    val Shield = scribbleGlyph("shield") {
        polygon(12f, 3f, 19.5f, 6f, 19f, 13f, 12f, 21f, 5f, 13f, 4.5f, 6f)
        line(8.5f, 12f, 11f, 14.5f, 15.5f, 9.5f)
    }
    val Donation = scribbleGlyph("donation") {
        curve(samples = 40, isClosed = true) { t ->
            val a = t * 2f * PI.toFloat()
            val x = 16f * sin(a).pow(3)
            val y = 13f * cos(a) - 5f * cos(2 * a) - 2f * cos(3 * a) - cos(4 * a)
            Offset(13f + x * 0.3f, 8f - y * 0.3f)
        }
        line(2.5f, 15f, 6f, 15f, 10f, 17.5f, 15f, 17.5f)
        line(6f, 20.5f, 11f, 20.5f, 20.5f, 15.5f, 19f, 14f, 14f, 16.5f)
    }

    /** Every icon in the set, for previews and tests. */
    val all: List<ScribbleGlyph> = listOf(
        Home, Dashboard, Add, Reports, More, Settings, Support, Search, Back, Check,
        Lock, Bell, Mail, Download, Trash, Info, Bug, Person, Pin, Eye, EyeOff, ArrowUp, ArrowDown,
        ChevronLeft, ChevronRight, Share, Calendar, Note, Idea, TrendUp, TrendDown,
        Cash, Bank, Card, Wallet, Investment,
        Food, Groceries, Transport, Shopping, Health, Gift, Travel, Bills,
        Briefcase, Store, Percent, Refund, Fuel, Education, Film, Repeat, Shield, Donation,
    )

    /** Icons offered when the user makes their own category: key to drawing. */
    val pickable: List<Pair<String, ScribbleGlyph>> = listOf(
        "utensils" to Food, "shopping-cart" to Groceries, "home" to Home, "bolt" to Bills,
        "bus" to Transport, "gas-pump" to Fuel, "shopping-bag" to Shopping, "heart-pulse" to Health,
        "graduation-cap" to Education, "film" to Film, "plane" to Travel, "repeat" to Repeat,
        "landmark" to Bank, "shield" to Shield, "hand-heart" to Donation, "gift" to Gift,
        "briefcase" to Briefcase, "store" to Store, "percent" to Percent, "undo" to Refund,
        "cash" to Cash, "card" to Card, "wallet" to Wallet, "investment" to Investment,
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
        "landmark", "bank", "loan", "piggy-bank" -> Bank
        "cash" -> Cash
        "card", "credit-card" -> Card
        "wallet" -> Wallet
        "investment", "chart-line" -> Investment
        "users", "person" -> Person
        "home-heart" -> Home
        "plus-circle" -> Add
        "briefcase" -> Briefcase
        "store" -> Store
        "percent" -> Percent
        "undo" -> Refund
        "gas-pump" -> Fuel
        "graduation-cap" -> Education
        "film" -> Film
        "repeat" -> Repeat
        "shield" -> Shield
        "hand-heart" -> Donation
        else -> More
    }
}

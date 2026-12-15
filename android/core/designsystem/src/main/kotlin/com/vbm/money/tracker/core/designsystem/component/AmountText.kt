package com.vbm.money.tracker.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.vbm.money.tracker.core.designsystem.theme.Motion
import com.vbm.money.tracker.core.designsystem.theme.MoneyTheme
import com.vbm.money.tracker.core.designsystem.theme.tabular
import java.math.BigDecimal
import java.util.Currency
import java.util.Locale

/**
 * Formats an amount held in minor units (paise for INR) for display, for example
 * 12345678 -> "₹1,23,456.78". Money is never held as a float in the app; this is display only.
 *
 * Grouping is done here rather than by java.text, because the JVM does not do the Indian
 * lakh/crore grouping (1,23,456) while Android's ICU does; doing it ourselves gives the same
 * result on devices and in unit tests.
 */
fun formatMoney(minorUnits: Long, currencyCode: String = "INR", locale: Locale = Locale.forLanguageTag("en-IN")): String {
    val currency = Currency.getInstance(currencyCode)
    val digits = currency.defaultFractionDigits.coerceAtLeast(0)
    val abs = BigDecimal.valueOf(minorUnits, digits).abs().toPlainString()
    val whole = abs.substringBefore('.')
    val fraction = if (digits > 0) "." + abs.substringAfter('.') else ""
    val grouped = if (currencyCode == "INR") groupIndian(whole) else whole.reversed().chunked(3).joinToString(",").reversed()
    val sign = if (minorUnits < 0) "-" else ""
    return sign + currency.getSymbol(locale) + grouped + fraction
}

/** 1234567 -> 12,34,567: the last three digits, then pairs. */
private fun groupIndian(whole: String): String {
    if (whole.length <= 3) return whole
    val head = whole.dropLast(3)
    return head.reversed().chunked(2).joinToString(",").reversed() + "," + whole.takeLast(3)
}

/** An amount in tabular figures that counts up or down to its new value when it changes. */
@Composable
fun AmountText(
    minorUnits: Long,
    modifier: Modifier = Modifier,
    currencyCode: String = "INR",
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) {
    val reduced = MoneyTheme.reducedMotion
    val shown = remember { Animatable(minorUnits.toFloat()) }
    LaunchedEffect(minorUnits, reduced) {
        if (reduced) {
            shown.snapTo(minorUnits.toFloat())
        } else {
            shown.animateTo(minorUnits.toFloat(), tween(Motion.COUNTER_MS, easing = FastOutSlowInEasing))
        }
    }
    val value = if (shown.isRunning) shown.value.toLong() else minorUnits
    Text(
        text = formatMoney(value, currencyCode),
        modifier = modifier,
        style = style.tabular(),
        color = color,
    )
}

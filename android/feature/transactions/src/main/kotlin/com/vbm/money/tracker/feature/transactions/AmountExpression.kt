package com.vbm.money.tracker.feature.transactions

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * The amount keypad builds a small sum like "120+45.5-10". This evaluates it left to right into
 * minor units (paise). Returns null while the text can't be read as an amount yet.
 */
object AmountExpression {
    const val MAX_LENGTH = 24
    private val operators = setOf('+', '-')

    fun evaluate(text: String): Long? {
        if (text.isBlank()) return null
        var total = BigDecimal.ZERO
        var sign = 1
        val number = StringBuilder()
        fun flush(): Boolean {
            if (number.isEmpty()) return true
            val value = number.toString().toBigDecimalOrNull() ?: return false
            total += if (sign > 0) value else value.negate()
            number.clear()
            return true
        }
        for (ch in text) {
            when {
                ch.isDigit() || ch == '.' -> number.append(ch)
                ch in operators -> {
                    if (!flush()) return null
                    sign = if (ch == '+') 1 else -1
                }
                else -> return null
            }
        }
        if (!flush()) return null
        return total.setScale(2, RoundingMode.HALF_UP).movePointRight(2).toLong()
    }

    /** Applies one keypad press, refusing input that can never become a valid amount. */
    fun press(text: String, key: Char): String {
        if (text.length >= MAX_LENGTH) return text
        val last = text.lastOrNull()
        val currentNumber = text.takeLastWhile { it !in operators }
        return when {
            key in operators -> when {
                text.isEmpty() -> text
                last in operators -> text.dropLast(1) + key
                last == '.' -> text.dropLast(1) + key
                else -> text + key
            }
            key == '.' -> when {
                '.' in currentNumber -> text
                currentNumber.isEmpty() -> text + "0."
                else -> text + key
            }
            key.isDigit() -> when {
                // At most two digits after the decimal point.
                currentNumber.substringAfter('.', "").length >= 2 && '.' in currentNumber -> text
                currentNumber == "0" -> text.dropLast(1) + key
                else -> text + key
            }
            else -> text
        }
    }

    fun backspace(text: String): String = text.dropLast(1)

    /** Shows "120+45" as typed and the result once there is an operator. */
    fun hasOperator(text: String) = text.drop(1).any { it in operators }

    /** Text the keypad starts from when editing a saved amount: 12345 -> "123.45", 12300 -> "123". */
    fun fromMinor(amount: Long): String {
        val value = BigDecimal.valueOf(amount, 2).stripTrailingZeros()
        return value.toPlainString()
    }
}

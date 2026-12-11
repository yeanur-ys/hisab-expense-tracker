package com.hisab.app.domain

import java.math.BigDecimal
import java.math.RoundingMode

/** Quantities (tons, hours, trips, shifts) allow up to 3 decimals: 2.5 hours, 12.375 tons. */
object Quantity {
    const val DECIMALS = 3

    /** "120", "2.5", "12.375". */
    fun format(value: Double): String =
        BigDecimal.valueOf(value).setScale(DECIMALS, RoundingMode.HALF_UP).stripTrailingZeros().let {
            if (it.scale() < 0) it.setScale(0) else it
        }.toPlainString()

    /** "1,200" → 1200.0. Null when it isn't a positive-or-zero number. */
    fun parse(input: String): Double? {
        val cleaned = input.replace(",", "").replace(" ", "").trim()
        if (cleaned.isEmpty() || cleaned == ".") return null
        return try {
            BigDecimal(cleaned).setScale(DECIMALS, RoundingMode.HALF_UP).toDouble().takeIf { it >= 0.0 }
        } catch (e: NumberFormatException) {
            null
        }
    }

    /** Allows typing in progress: digits with an optional dot and up to three decimals. */
    fun isValidInput(text: String): Boolean = Regex("^\\d{0,9}(\\.\\d{0,3})?$").matches(text)
}

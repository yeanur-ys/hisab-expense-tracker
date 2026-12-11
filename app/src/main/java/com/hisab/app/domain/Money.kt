package com.hisab.app.domain

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

/** All amounts are Longs in minor units: 100 = 1.00. */
object Money {

    /** "৳1,25,000" or "৳1,25,000.50". Decimals are only shown when present. */
    fun format(minor: Long, currency: Currency, withSymbol: Boolean = true): String {
        val negative = minor < 0
        val absolute = abs(minor)
        val whole = absolute / 100
        val fraction = absolute % 100
        val grouped = if (currency.indianGrouping) groupIndian(whole) else groupWestern(whole)
        val decimals = if (fraction == 0L) "" else "." + fraction.toString().padStart(2, '0')
        val sign = if (negative) "-" else ""
        val symbol = if (withSymbol) currency.symbol else ""
        return sign + symbol + grouped + decimals
    }

    /** Short form for tight spaces such as calendar cells: 950, 1.2k, 3.4L, 1.1Cr, 2.5M. */
    fun compact(minor: Long, currency: Currency): String {
        val value = abs(minor) / 100.0
        val sign = if (minor < 0) "-" else ""
        val text = when {
            value < 1_000 -> value.toLong().toString()
            currency.indianGrouping && value >= 10_000_000 -> trim(value / 10_000_000) + "Cr"
            currency.indianGrouping && value >= 100_000 -> trim(value / 100_000) + "L"
            value >= 1_000_000 -> trim(value / 1_000_000) + "M"
            else -> trim(value / 1_000) + "k"
        }
        return sign + text
    }

    /** Plain machine-friendly form used in CSV files: "1250.50". */
    fun plain(minor: Long): String = BigDecimal.valueOf(minor, 2).toPlainString()

    /** Form shown inside an input box when editing: "1250.5", "1250". */
    fun toInput(minor: Long): String =
        BigDecimal.valueOf(minor, 2).stripTrailingZeros().let {
            if (it.scale() < 0) it.setScale(0) else it
        }.toPlainString()

    /** Parses user input like "1,250.5". Returns null when it isn't a valid number. */
    fun parse(input: String): Long? {
        val cleaned = input.replace(",", "").replace(" ", "").trim()
        if (cleaned.isEmpty()) return null
        return try {
            BigDecimal(cleaned).movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact()
        } catch (e: NumberFormatException) {
            null
        } catch (e: ArithmeticException) {
            null
        }
    }

    /** Allows typing in progress: digits with an optional dot and up to two decimals. */
    fun isValidInput(text: String, allowNegative: Boolean = false): Boolean {
        val pattern = if (allowNegative) Regex("^-?\\d{0,12}(\\.\\d{0,2})?$") else Regex("^\\d{0,12}(\\.\\d{0,2})?$")
        return pattern.matches(text)
    }

    /**
     * Quantity × rate, rounded to the paisa. [rate] is in minor units.
     * Returns null if the result is too large to store.
     */
    fun multiply(quantity: Double, rate: Long): Long? = try {
        BigDecimal.valueOf(quantity).multiply(BigDecimal.valueOf(rate))
            .setScale(0, RoundingMode.HALF_UP).longValueExact()
    } catch (e: ArithmeticException) {
        null
    }

    internal fun groupIndian(n: Long): String {
        val s = n.toString()
        if (s.length <= 3) return s
        val last3 = s.takeLast(3)
        var rest = s.dropLast(3)
        val parts = ArrayDeque<String>()
        while (rest.length > 2) {
            parts.addFirst(rest.takeLast(2))
            rest = rest.dropLast(2)
        }
        if (rest.isNotEmpty()) parts.addFirst(rest)
        return parts.joinToString(",") + "," + last3
    }

    internal fun groupWestern(n: Long): String =
        n.toString().reversed().chunked(3).joinToString(",").reversed()

    private fun trim(v: Double): String {
        val rounded = Math.round(v * 10) / 10.0
        return if (rounded % 1.0 == 0.0) rounded.toLong().toString() else rounded.toString()
    }
}

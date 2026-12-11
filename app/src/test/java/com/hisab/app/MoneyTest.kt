package com.hisab.app

import com.hisab.app.domain.Currencies
import com.hisab.app.domain.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyTest {
    private val bdt = Currencies.byCode("BDT")
    private val usd = Currencies.byCode("USD")

    @Test fun formatsTakaWithLakhGrouping() {
        assertEquals("৳1,00,000", Money.format(10_000_000, bdt))
        assertEquals("৳12,34,567.89", Money.format(123_456_789, bdt))
        assertEquals("৳999", Money.format(99_900, bdt))
        assertEquals("-৳1,500.50", Money.format(-150_050, bdt))
    }

    @Test fun formatsDollarsWithThousandsGrouping() {
        assertEquals("$1,234,567.89", Money.format(123_456_789, usd))
        assertEquals("$0.05", Money.format(5, usd))
    }

    @Test fun parsesUserInput() {
        assertEquals(123_450L, Money.parse("1,234.5"))
        assertEquals(100L, Money.parse("1"))
        assertEquals(1_235L, Money.parse("12.345"))
        assertNull(Money.parse(""))
        assertNull(Money.parse("abc"))
    }

    @Test fun roundTripsEditText() {
        assertEquals("1250.5", Money.toInput(125_050))
        assertEquals("1000", Money.toInput(100_000))
        assertEquals("1250.50", Money.plain(125_050))
    }

    @Test fun validatesTyping() {
        assertTrue(Money.isValidInput(""))
        assertTrue(Money.isValidInput("12."))
        assertTrue(Money.isValidInput("12.34"))
        assertFalse(Money.isValidInput("12.345"))
        assertFalse(Money.isValidInput("-5"))
        assertTrue(Money.isValidInput("-5", allowNegative = true))
    }

    @Test fun compactsLargeNumbers() {
        assertEquals("950", Money.compact(95_000, bdt))
        assertEquals("1.2k", Money.compact(120_000, bdt))
        assertEquals("1.5L", Money.compact(15_000_000, bdt))
        assertEquals("2.5M", Money.compact(250_000_000, usd))
    }
}

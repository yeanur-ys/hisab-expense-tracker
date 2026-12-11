package com.hisab.app

import com.hisab.app.domain.Calculator
import com.hisab.app.domain.Money
import com.hisab.app.domain.Quantity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculatorTest {
    private fun eval(expr: String) = Calculator.evaluate(expr)?.let { Calculator.display(it) }

    /** Types keys one by one, the way the keypad does. */
    private fun type(keys: String) = keys.fold("") { acc, c -> Calculator.press(acc, c) }

    @Test fun basicArithmetic() {
        assertEquals("102000", eval("120×850"))
        assertEquals("14", eval("2+3×4"))
        assertEquals("90", eval("100−5×2"))
        assertEquals("2.5", eval("10÷4"))
        assertEquals("-2", eval("−5+3"))
    }

    @Test fun percentLikeAPhoneCalculator() {
        assertEquals("220", eval("200+10%"))
        assertEquals("180", eval("200−10%"))
        assertEquals("20", eval("200×10%"))
        assertEquals("0.5", eval("50%"))
    }

    @Test fun incompleteOrInvalid() {
        assertNull(eval(""))
        assertEquals("120", eval("120×"))
        assertNull(eval("5÷0"))
    }

    @Test fun keypadInput() {
        assertEquals("12+3", type("12++3"))      // repeated operator is ignored
        assertEquals("12×3", type("12+×3"))      // later operator replaces the earlier one
        assertEquals("0.5", type(".5"))
        assertEquals("1.25", type("1.2.5"))      // second dot ignored
        assertEquals("", type("×"))              // can't start with ×
        assertEquals("−4", type("−4"))           // can start negative
        assertEquals("12", Calculator.backspace("123"))
    }

    @Test fun moneyMultiply() {
        assertEquals(10_200_000L, Money.multiply(120.0, 85_000))   // 120 × ৳850 = ৳1,02,000
        assertEquals(2_250L, Money.multiply(2.5, 900))             // 2.5 h × ৳9 = ৳22.50
        assertEquals(1_235L, Money.multiply(1.0, 1_235))
        assertEquals(416L, Money.multiply(0.333, 1_250))           // 416.25 rounds to the paisa
        assertEquals(417L, Money.multiply(0.334, 1_248))           // 416.832 rounds up
        assertNull(Money.multiply(1e15, Long.MAX_VALUE / 2))
    }

    @Test fun quantityInput() {
        assertEquals("120", Quantity.format(120.0))
        assertEquals("2.5", Quantity.format(2.5))
        assertEquals("12.375", Quantity.format(12.375))
        assertEquals(1200.0, Quantity.parse("1,200")!!, 0.0)
        assertNull(Quantity.parse("abc"))
        assertTrue(Quantity.isValidInput("12.375"))
        assertFalse(Quantity.isValidInput("12.3755"))
    }
}

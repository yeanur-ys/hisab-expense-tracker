package com.hisab.app.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * The calculator on the Add / Edit screen.
 * Holds the expression as typed ("120×850", "500+10%") and evaluates it with normal precedence:
 * × and ÷ before + and −.
 *
 * Percent works like a phone calculator:
 *   200 + 10%  = 220   (10% of what came before)
 *   200 × 10%  = 20    (10% as 0.10)
 *   50%        = 0.5
 */
object Calculator {
    const val PLUS = '+'
    const val MINUS = '−'
    const val TIMES = '×'
    const val DIVIDE = '÷'
    const val PERCENT = '%'
    private val operators = setOf(PLUS, MINUS, TIMES, DIVIDE)
    private val mc = MathContext(20, RoundingMode.HALF_UP)

    fun isOperator(c: Char) = c in operators

    /** Applies one key press to [expr] and returns the new expression. */
    fun press(expr: String, key: Char): String {
        val last = expr.lastOrNull()
        return when {
            key.isDigit() -> if (last == PERCENT) expr + TIMES + key else expr + key
            key == '.' -> {
                val current = expr.takeLastWhile { it.isDigit() || it == '.' }
                when {
                    current.contains('.') -> expr
                    last == PERCENT -> expr + TIMES + "0."
                    current.isEmpty() -> expr + "0."
                    else -> expr + key
                }
            }
            key == PERCENT -> if (last != null && (last.isDigit() || last == '.')) expr + key else expr
            isOperator(key) -> when {
                expr.isEmpty() -> if (key == MINUS) expr + key else expr
                last != null && isOperator(last) -> if (expr.length == 1) expr else expr.dropLast(1) + key
                last == '.' -> expr.dropLast(1) + key
                else -> expr + key
            }
            else -> expr
        }
    }

    fun backspace(expr: String): String = expr.dropLast(1)

    /** Result of the expression, or null if it can't be worked out yet (empty, ends in an operator, ÷ 0). */
    fun evaluate(expr: String): BigDecimal? {
        val tokens = tokenize(expr.trimEnd { isOperator(it) || it == '.' }) ?: return null
        if (tokens.isEmpty()) return null

        var sum = BigDecimal.ZERO
        var term: BigDecimal? = null
        var addSign = 1
        var pendingFactorOp: Char? = null
        var termIsSingle = true

        fun flushTerm() {
            val t = term ?: return
            sum = if (addSign > 0) sum.add(t, mc) else sum.subtract(t, mc)
            term = null
        }

        for (token in tokens) {
            when (token) {
                is Token.Op -> when (token.op) {
                    PLUS, MINUS -> {
                        flushTerm()
                        addSign = if (token.op == PLUS) 1 else -1
                        pendingFactorOp = null
                        termIsSingle = true
                    }
                    else -> {
                        pendingFactorOp = token.op
                        termIsSingle = false
                    }
                }
                is Token.Num -> {
                    var value = token.value
                    if (token.percent) {
                        // "a + b%" means b percent of a; anywhere else b% is b / 100.
                        val ofRunningSum = termIsSingle && term == null && pendingFactorOp == null && sum.signum() != 0
                        value = if (ofRunningSum) sum.multiply(value, mc).divide(BigDecimal(100), mc) else value.divide(BigDecimal(100), mc)
                    }
                    val current = term
                    term = when {
                        current == null -> value
                        pendingFactorOp == TIMES -> current.multiply(value, mc)
                        pendingFactorOp == DIVIDE -> {
                            if (value.signum() == 0) return null
                            current.divide(value, mc)
                        }
                        else -> value
                    }
                    pendingFactorOp = null
                }
            }
        }
        flushTerm()
        return sum.stripTrailingZeros()
    }

    /** Readable form of a result: "1,02,000" style grouping is left to the caller; this is "102000.5". */
    fun display(value: BigDecimal, decimals: Int = 6): String =
        value.setScale(decimals, RoundingMode.HALF_UP).stripTrailingZeros().let {
            if (it.scale() < 0) it.setScale(0) else it
        }.toPlainString()

    private sealed interface Token {
        data class Num(val value: BigDecimal, val percent: Boolean) : Token
        data class Op(val op: Char) : Token
    }

    private fun tokenize(expr: String): List<Token>? {
        val out = mutableListOf<Token>()
        var i = 0
        while (i < expr.length) {
            val c = expr[i]
            when {
                c.isDigit() || c == '.' || (c == MINUS && (out.isEmpty() || out.last() is Token.Op)) -> {
                    val start = i
                    if (c == MINUS) i++
                    while (i < expr.length && (expr[i].isDigit() || expr[i] == '.')) i++
                    val text = expr.substring(start, i).replace(MINUS, '-')
                    val number = text.toBigDecimalOrNull() ?: return null
                    val percent = i < expr.length && expr[i] == PERCENT
                    if (percent) i++
                    out += Token.Num(number, percent)
                }
                isOperator(c) -> {
                    out += Token.Op(c)
                    i++
                }
                else -> return null
            }
        }
        return out
    }
}

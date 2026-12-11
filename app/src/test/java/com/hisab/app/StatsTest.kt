package com.hisab.app

import com.hisab.app.data.db.Account
import com.hisab.app.data.db.Budget
import com.hisab.app.data.db.Entry
import com.hisab.app.data.db.EntryType
import com.hisab.app.domain.Stats
import com.hisab.app.domain.toMillis
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth

class StatsTest {
    private val cash = Account(id = 1, name = "Cash", color = 0, openingBalance = 50_000)
    private val bank = Account(id = 2, name = "Bank", color = 0, openingBalance = 0)
    private val day = LocalDateTime.of(2026, 11, 15, 10, 0).toMillis()

    private val entries = listOf(
        Entry(id = 1, type = EntryType.INCOME, amount = 1_000_000, categoryId = 10, accountId = 2, date = day),
        Entry(id = 2, type = EntryType.EXPENSE, amount = 20_000, categoryId = 20, accountId = 1, date = day),
        Entry(id = 3, type = EntryType.EXPENSE, amount = 30_000, categoryId = 21, accountId = 1, date = day),
        Entry(id = 4, type = EntryType.EXPENSE, amount = 5_000, categoryId = 20, accountId = 1, date = day),
        Entry(id = 5, type = EntryType.TRANSFER, amount = 100_000, accountId = 2, toAccountId = 1, date = day),
    )

    @Test fun totalsIgnoreTransfers() {
        val t = Stats.totals(entries)
        assertEquals(1_000_000L, t.income)
        assertEquals(55_000L, t.expense)
        assertEquals(945_000L, t.net)
    }

    @Test fun balancesIncludeOpeningAndTransfers() {
        val b = Stats.balances(listOf(cash, bank), entries)
        assertEquals(50_000L - 55_000L + 100_000L, b[1])
        assertEquals(1_000_000L - 100_000L, b[2])
    }

    @Test fun categoriesSortedLargestFirst() {
        val slices = Stats.byCategory(entries, EntryType.EXPENSE)
        assertEquals(listOf(21L, 20L), slices.map { it.categoryId })
        assertEquals(30_000L, slices[0].amount)
        assertEquals(25_000L, slices[1].amount)
    }

    @Test fun monthFilterUsesBoundaries() {
        val inside = Stats.inMonth(entries, YearMonth.of(2026, 11))
        val outside = Stats.inMonth(entries, YearMonth.of(2026, 10))
        assertEquals(5, inside.size)
        assertEquals(0, outside.size)
    }

    @Test fun dailyTotalsPlaceAmountsOnTheRightDay() {
        val daily = Stats.dailyTotals(entries, EntryType.EXPENSE, YearMonth.of(2026, 11))
        assertEquals(30, daily.size)
        assertEquals(55_000L, daily[14])
    }

    @Test fun budgetUsage() {
        val budgets = listOf(Budget(id = 1, categoryId = null, amount = 100_000), Budget(id = 2, categoryId = 20, amount = 20_000))
        val status = Stats.budgetStatus(budgets, entries)
        assertEquals(55_000L, status[0].spent)
        assertEquals(45_000L, status[0].remaining)
        assertEquals(25_000L, status[1].spent)
        assertEquals(-5_000L, status[1].remaining)
        assertEquals(1.25f, status[1].fraction, 0.001f)
    }
}

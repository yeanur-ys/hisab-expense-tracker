package com.hisab.app

import com.hisab.app.backup.XlsxWriter
import com.hisab.app.data.db.Account
import com.hisab.app.data.db.Category
import com.hisab.app.data.db.Entry
import com.hisab.app.data.db.EntryType
import com.hisab.app.domain.RangeFilter
import com.hisab.app.domain.RangeMode
import com.hisab.app.domain.Stats
import com.hisab.app.domain.toMillis
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class ReportTest {
    private val cash = Account(id = 1, name = "Cash", color = 0, openingBalance = 10_000)
    private val bkash = Account(id = 2, name = "bKash", color = 0, openingBalance = 0)
    private val food = Category(id = 10, name = "Food", type = EntryType.EXPENSE, icon = "food", color = 0)
    private val rent = Category(id = 11, name = "Rent", type = EntryType.EXPENSE, icon = "rent", color = 0)
    private val salary = Category(id = 20, name = "Salary", type = EntryType.INCOME, icon = "work", color = 0)

    private fun day(m: Int, d: Int) = LocalDate.of(2026, m, d).atTime(12, 0).toMillis()

    private val entries = listOf(
        // November: before the December range
        Entry(id = 1, type = EntryType.INCOME, amount = 50_000, categoryId = 20, accountId = 1, date = day(11, 20)),
        // December
        Entry(id = 2, type = EntryType.EXPENSE, amount = 2_000, categoryId = 10, accountId = 1, date = day(12, 1)),
        Entry(id = 3, type = EntryType.TRANSFER, amount = 5_000, accountId = 1, toAccountId = 2, date = day(12, 2)),
        Entry(id = 4, type = EntryType.INCOME, amount = 10_200_000, quantity = 120.0, rate = 85_000, categoryId = 20, accountId = 2, date = day(12, 3)),
        // January: after the range
        Entry(id = 5, type = EntryType.EXPENSE, amount = 999, categoryId = 10, accountId = 1, date = day(12, 1).plus(40L * 86_400_000)),
    )
    private val december = RangeFilter(RangeMode.MONTHLY, LocalDate.of(2026, 12, 15))

    @Test fun accountStatementForARange() {
        val b = december.bounds(DayOfWeek.SATURDAY)
        val s = Stats.accountSummaries(listOf(cash, bkash), entries, b).associateBy { it.account.id }
        // Cash: opening 100 + Nov income 500 = 600; Dec out: 20 food + 50 transfer.
        assertEquals(60_000L, s[1]!!.opening)
        assertEquals(0L, s[1]!!.inflow)
        assertEquals(7_000L, s[1]!!.outflow)
        assertEquals(53_000L, s[1]!!.closing)
        // bKash: in 50 transfer + 1,02,000 contract.
        assertEquals(0L, s[2]!!.opening)
        assertEquals(10_205_000L, s[2]!!.closing)
    }

    @Test fun ledgerRunningBalanceNewestFirst() {
        val lines = Stats.ledger(cash, entries, december.bounds(DayOfWeek.SATURDAY))
        assertEquals(listOf(3L, 2L), lines.map { it.entry.id })
        assertEquals(listOf(53_000L, 58_000L), lines.map { it.balanceAfter })
        assertEquals(-5_000L, lines[0].delta)
    }

    @Test fun trendPicksSensibleSteps() {
        val month = Stats.trend(entries, EntryType.EXPENSE, LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1))
        assertEquals(31, month.buckets.size)
        assertEquals(2_000L, month.buckets[0].amount)
        val year = Stats.trend(entries, EntryType.INCOME, LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1))
        assertEquals(12, year.buckets.size)
        assertEquals(10_200_000L, year.buckets[11].amount)
    }

    @Test fun xlsxHelpers() {
        assertEquals("A", XlsxWriter.columnName(0))
        assertEquals("Z", XlsxWriter.columnName(25))
        assertEquals("AA", XlsxWriter.columnName(26))
        assertEquals("a &amp; b &lt;c&gt;", XlsxWriter.escape("a & b <c>\u0001"))
    }
}

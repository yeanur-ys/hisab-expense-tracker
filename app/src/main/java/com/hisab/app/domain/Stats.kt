package com.hisab.app.domain

import com.hisab.app.data.db.Account
import com.hisab.app.data.db.Budget
import com.hisab.app.data.db.Entry
import com.hisab.app.data.db.EntryType
import java.time.LocalDate
import java.time.YearMonth

data class Totals(val income: Long = 0, val expense: Long = 0) {
    val net: Long get() = income - expense
}

data class Slice(val categoryId: Long?, val amount: Long)

/**
 * One payment method (account) over a date range, like a bank statement:
 * balance before the range, money in and out during it, balance at the end.
 */
data class AccountSummary(val account: Account, val opening: Long, val inflow: Long, val outflow: Long) {
    val net: Long get() = inflow - outflow
    val closing: Long get() = opening + inflow - outflow
}

/** A transaction as seen from one account, with that account's balance right after it. */
data class LedgerLine(val entry: Entry, val delta: Long, val balanceAfter: Long)

/** One bar in a trend chart. */
data class TrendBucket(val start: LocalDate, val amount: Long)

enum class TrendStep { DAY, MONTH, YEAR }

data class Trend(val step: TrendStep, val buckets: List<TrendBucket>)

data class BudgetStatus(val budget: Budget, val spent: Long) {
    val remaining: Long get() = budget.amount - spent
    val fraction: Float get() = if (budget.amount <= 0) 0f else spent.toFloat() / budget.amount
}

/** Pure calculations, kept free of Android so they're easy to test. */
object Stats {

    fun inRange(entries: List<Entry>, start: Long, end: Long): List<Entry> =
        entries.filter { it.date >= start && it.date < end }

    fun inMonth(entries: List<Entry>, month: YearMonth): List<Entry> =
        inRange(entries, month.startMillis(), month.endMillis())

    fun inYear(entries: List<Entry>, year: Int): List<Entry> =
        inRange(entries, LocalDate.of(year, 1, 1).startMillis(), LocalDate.of(year + 1, 1, 1).startMillis())

    /** Income and expense totals. Transfers move money between your own accounts, so they're ignored. */
    fun totals(entries: Iterable<Entry>): Totals {
        var income = 0L
        var expense = 0L
        for (e in entries) {
            when (e.type) {
                EntryType.INCOME -> income += e.amount
                EntryType.EXPENSE -> expense += e.amount
                EntryType.TRANSFER -> Unit
            }
        }
        return Totals(income, expense)
    }

    /** Current balance of every account: opening balance plus everything that happened since. */
    fun balances(accounts: List<Account>, entries: List<Entry>): Map<Long, Long> {
        val map = accounts.associate { it.id to it.openingBalance }.toMutableMap()
        fun add(id: Long?, delta: Long) {
            if (id != null) map[id]?.let { map[id] = it + delta }
        }
        for (e in entries) {
            when (e.type) {
                EntryType.INCOME -> add(e.accountId, e.amount)
                EntryType.EXPENSE -> add(e.accountId, -e.amount)
                EntryType.TRANSFER -> {
                    add(e.accountId, -e.amount)
                    add(e.toAccountId, e.amount)
                }
            }
        }
        return map
    }

    /** Totals per category, largest first. */
    fun byCategory(entries: List<Entry>, type: EntryType): List<Slice> =
        entries.filter { it.type == type }
            .groupBy { it.categoryId }
            .map { (id, list) -> Slice(id, list.sumOf { it.amount }) }
            .sortedByDescending { it.amount }

    /** One value per day of the month (index 0 = day 1). */
    fun dailyTotals(entries: List<Entry>, type: EntryType, month: YearMonth): LongArray {
        val result = LongArray(month.lengthOfMonth())
        for (e in entries) {
            if (e.type != type) continue
            val d = e.date.toLocalDate()
            if (YearMonth.from(d) == month) result[d.dayOfMonth - 1] += e.amount
        }
        return result
    }

    /** One value per month of the year (index 0 = January). */
    fun monthlyTotals(entries: List<Entry>, type: EntryType, year: Int): LongArray {
        val result = LongArray(12)
        for (e in entries) {
            if (e.type != type) continue
            val d = e.date.toLocalDate()
            if (d.year == year) result[d.monthValue - 1] += e.amount
        }
        return result
    }

    /** How an entry changes [accountId]'s balance: + for money in, − for money out, 0 if unrelated. */
    fun deltaFor(entry: Entry, accountId: Long): Long = when (entry.type) {
        EntryType.INCOME -> if (entry.accountId == accountId) entry.amount else 0L
        EntryType.EXPENSE -> if (entry.accountId == accountId) -entry.amount else 0L
        EntryType.TRANSFER -> when (accountId) {
            entry.accountId -> -entry.amount
            entry.toAccountId -> entry.amount
            else -> 0L
        }
    }

    /**
     * Statement for every account over [bounds] (null = all time).
     * Opening = the account's starting balance plus everything before the range.
     * Transactions after the range are ignored, so closing is the balance on the range's last day.
     */
    fun accountSummaries(accounts: List<Account>, allEntries: List<Entry>, bounds: DayBounds?): List<AccountSummary> {
        val start = bounds?.startMillis ?: Long.MIN_VALUE
        val end = bounds?.endMillis ?: Long.MAX_VALUE
        return accounts.map { a ->
            var opening = a.openingBalance
            var inflow = 0L
            var outflow = 0L
            for (e in allEntries) {
                if (e.date >= end) continue
                val d = deltaFor(e, a.id)
                if (d == 0L) continue
                if (e.date < start) {
                    opening += d
                } else if (d > 0) {
                    inflow += d
                } else {
                    outflow -= d
                }
            }
            AccountSummary(a, opening, inflow, outflow)
        }
    }

    /** The account's transactions within [bounds], newest first, each with the running balance after it. */
    fun ledger(account: Account, allEntries: List<Entry>, bounds: DayBounds?): List<LedgerLine> {
        val start = bounds?.startMillis ?: Long.MIN_VALUE
        val end = bounds?.endMillis ?: Long.MAX_VALUE
        var balance = account.openingBalance
        val lines = ArrayList<LedgerLine>()
        for (e in allEntries.sortedWith(compareBy({ it.date }, { it.id }))) {
            if (e.date >= end) break
            val d = deltaFor(e, account.id)
            if (d == 0L) continue
            balance += d
            if (e.date >= start) lines += LedgerLine(e, d, balance)
        }
        return lines.asReversed()
    }

    /**
     * Totals of [type] grouped into bars that suit the range: days for up to about two months,
     * months for up to three years, otherwise years.
     */
    fun trend(entries: List<Entry>, type: EntryType, start: LocalDate, endExclusive: LocalDate): Trend {
        val days = java.time.temporal.ChronoUnit.DAYS.between(start, endExclusive)
        val months = java.time.temporal.ChronoUnit.MONTHS.between(YearMonth.from(start), YearMonth.from(endExclusive.minusDays(1))) + 1
        val step = when {
            days <= 62 -> TrendStep.DAY
            months <= 36 -> TrendStep.MONTH
            else -> TrendStep.YEAR
        }
        fun keyOf(d: LocalDate): LocalDate = when (step) {
            TrendStep.DAY -> d
            TrendStep.MONTH -> d.withDayOfMonth(1)
            TrendStep.YEAR -> d.withDayOfYear(1)
        }
        val buckets = LinkedHashMap<LocalDate, Long>()
        var cursor = keyOf(start)
        while (cursor.isBefore(endExclusive)) {
            buckets[cursor] = 0L
            cursor = when (step) {
                TrendStep.DAY -> cursor.plusDays(1)
                TrendStep.MONTH -> cursor.plusMonths(1)
                TrendStep.YEAR -> cursor.plusYears(1)
            }
        }
        for (e in entries) {
            if (e.type != type) continue
            val k = keyOf(e.date.toLocalDate())
            buckets[k]?.let { buckets[k] = it + e.amount }
        }
        return Trend(step, buckets.map { (d, v) -> TrendBucket(d, v) })
    }

    fun budgetStatus(budgets: List<Budget>, monthEntries: List<Entry>): List<BudgetStatus> {
        val expenses = monthEntries.filter { it.type == EntryType.EXPENSE }
        val total = expenses.sumOf { it.amount }
        val perCategory = expenses.groupBy { it.categoryId }.mapValues { (_, l) -> l.sumOf { it.amount } }
        return budgets.map { b ->
            val spent = if (b.categoryId == null) total else perCategory[b.categoryId] ?: 0L
            BudgetStatus(b, spent)
        }
    }
}

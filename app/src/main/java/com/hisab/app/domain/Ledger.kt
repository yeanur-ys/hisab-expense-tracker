package com.hisab.app.domain

import com.hisab.app.data.db.Account
import com.hisab.app.data.db.Category
import com.hisab.app.data.db.Entry
import com.hisab.app.data.db.EntryType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Which transactions an export covers. */
sealed interface LedgerScope {
    /** Everything, or only income / only expense. */
    data class All(val type: EntryType? = null) : LedgerScope

    /** One payment method. Transfers in count as received, transfers out as paid. */
    data class OfAccount(val accountId: Long) : LedgerScope

    /** One category. */
    data class OfCategory(val categoryId: Long) : LedgerScope
}

/** One line of the statement. [received] and [paid] are 0 when empty. */
data class LedgerRow(val entry: Entry, val received: Long, val paid: Long, val balance: Long)

/**
 * The export layout: a title, the date range, "Previous Balance", one row per transaction
 * with a running balance, then the totals.
 */
data class LedgerReport(
    /** Payment method or category name, "Income"/"Expense", or null for everything. */
    val title: String?,
    val bounds: DayBounds?,
    /** "26-Oct-2026 To 01-Nov-2026" */
    val rangeText: String,
    val generated: LocalDate,
    /** Balance before the first day of the range. */
    val previousBalance: Long,
    /** Oldest first. */
    val rows: List<LedgerRow>,
) {
    val totalReceived: Long get() = rows.sumOf { it.received }
    val totalPaid: Long get() = rows.sumOf { it.paid }
    /** Received − paid within the range. */
    val net: Long get() = totalReceived - totalPaid
    /** Previous balance + net: the balance at the end of the range. */
    val closing: Long get() = previousBalance + net
}

object Ledgers {

    /** 26-Oct-2026, always with English month names, like the sample report. */
    val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH)

    /**
     * How [entry] moves the balance in [scope]: positive = received, negative = paid,
     * 0 = shown but no effect (a transfer between your own accounts), null = not part of this scope.
     */
    fun effect(scope: LedgerScope, entry: Entry): Long? = when (scope) {
        is LedgerScope.All -> when {
            scope.type != null && entry.type != scope.type -> null
            entry.type == EntryType.INCOME -> entry.amount
            entry.type == EntryType.EXPENSE -> -entry.amount
            else -> 0L
        }
        is LedgerScope.OfAccount -> Stats.deltaFor(entry, scope.accountId).takeIf { it != 0L }
        is LedgerScope.OfCategory -> when {
            entry.type == EntryType.TRANSFER || entry.categoryId != scope.categoryId -> null
            entry.type == EntryType.INCOME -> entry.amount
            else -> -entry.amount
        }
    }

    fun build(
        scope: LedgerScope,
        filter: RangeFilter,
        weekStart: DayOfWeek,
        allEntries: List<Entry>,
        accounts: List<Account>,
        categories: Map<Long, Category>,
        today: LocalDate = LocalDate.now(),
    ): LedgerReport {
        val bounds = filter.bounds(weekStart)
        val start = bounds?.startMillis ?: Long.MIN_VALUE
        val inRange = DateFilter.filterTransactionsByRange(allEntries, filter, weekStart).map { it.id }.toSet()

        // Money that existed before any transaction: account opening balances.
        var balance = when (scope) {
            is LedgerScope.All -> if (scope.type == null) accounts.sumOf { it.openingBalance } else 0L
            is LedgerScope.OfAccount -> accounts.firstOrNull { it.id == scope.accountId }?.openingBalance ?: 0L
            is LedgerScope.OfCategory -> 0L
        }
        val ordered = allEntries.sortedWith(compareBy({ it.date }, { it.id }))
        for (e in ordered) {
            if (e.date >= start) break
            balance += effect(scope, e) ?: continue
        }
        val previous = balance

        val rows = ArrayList<LedgerRow>()
        for (e in ordered) {
            if (e.id !in inRange) continue
            val d = effect(scope, e) ?: continue
            balance += d
            rows += LedgerRow(e, received = maxOf(d, 0L), paid = maxOf(-d, 0L), balance = balance)
        }

        val title = when (scope) {
            is LedgerScope.All -> when (scope.type) {
                EntryType.INCOME -> "Income"
                EntryType.EXPENSE -> "Expense"
                else -> null
            }
            is LedgerScope.OfAccount -> accounts.firstOrNull { it.id == scope.accountId }?.name
            is LedgerScope.OfCategory -> categories[scope.categoryId]?.name
        }
        val rangeText = when {
            bounds != null -> "${bounds.start.format(dateFormat)} To ${bounds.lastDay.format(dateFormat)}"
            else -> {
                val first = ordered.firstOrNull { effect(scope, it) != null }?.date?.toLocalDate()
                if (first == null) "All time" else "${first.format(dateFormat)} To ${maxOf(today, ordered.last().date.toLocalDate()).format(dateFormat)}"
            }
        }
        return LedgerReport(title, bounds, rangeText, today, previous, rows)
    }

    /** Text for the Account column. */
    fun accountText(entry: Entry, accounts: Map<Long, Account>): String = when (entry.type) {
        EntryType.TRANSFER -> "${accounts[entry.accountId]?.name ?: "?"} → ${entry.toAccountId?.let { accounts[it]?.name } ?: "?"}"
        else -> accounts[entry.accountId]?.name ?: ""
    }

    /** Text for the Category column. */
    fun categoryText(entry: Entry, categories: Map<Long, Category>): String = when (entry.type) {
        EntryType.TRANSFER -> "Transfer"
        else -> entry.categoryId?.let { categories[it]?.name } ?: "Uncategorized"
    }

    /**
     * Text for the Notes column, one item per line:
     * the quantity × rate working ("120 × 850 = 1,02,000"), the amount of a transfer that
     * doesn't change this balance, then the note itself.
     */
    fun notesText(row: LedgerRow, currency: Currency): String {
        val e = row.entry
        fun amount(v: Long) = Money.format(v, currency, withSymbol = false)
        return listOfNotNull(
            if (e.isUnitBased) "${Quantity.format(e.quantity)} × ${amount(e.rate)} = ${amount(e.amount)}" else null,
            if (e.type == EntryType.TRANSFER && row.received == 0L && row.paid == 0L) "Transfer ${amount(e.amount)}" else null,
            e.note.trim().ifEmpty { null },
        ).joinToString("\n")
    }

    /** "hisab-cash-2026-10-26-to-2026-11-01" */
    fun fileName(report: LedgerReport): String {
        val name = report.title?.lowercase()?.replace(Regex("[^\\p{L}\\p{N}]+"), "-")?.trim('-')?.ifEmpty { null }
        val range = report.bounds?.let { "${it.start.format(Formats.fileStamp)}-to-${it.lastDay.format(Formats.fileStamp)}" }
            ?: "all-time-${report.generated.format(Formats.fileStamp)}"
        return listOfNotNull("hisab", name, range).joinToString("-")
    }
}

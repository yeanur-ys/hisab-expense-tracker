package com.hisab.app.backup

import com.hisab.app.data.db.Account
import com.hisab.app.data.db.Category
import com.hisab.app.domain.Currency
import com.hisab.app.domain.LedgerReport
import com.hisab.app.domain.Ledgers
import com.hisab.app.domain.Money
import com.hisab.app.domain.toLocalDate

/** The statement as plain CSV: same columns and totals as the PDF, readable by any spreadsheet. */
object CsvExporter {

    fun build(
        report: LedgerReport,
        categories: Map<Long, Category>,
        accounts: Map<Long, Account>,
        currency: Currency,
    ): String {
        // The byte-order mark makes Excel read the file as UTF-8 (needed for ৳ and Bangla text).
        val sb = StringBuilder("﻿")
        fun line(vararg cells: String) {
            sb.append(cells.joinToString(",") { escape(it) }).append("\r\n")
        }
        fun amount(v: Long) = Money.plain(v)

        line("Income Expense", "", "", "", "", "", report.generated.format(Ledgers.dateFormat))
        line(report.rangeText)
        report.title?.let { line(it) }
        line()
        line("Date", "Account", "Category", "Notes", "Received", "Paid", "Balance")
        line("Previous Balance", "", "", "", "", "", amount(report.previousBalance))
        for (r in report.rows) {
            val e = r.entry
            line(
                e.date.toLocalDate().format(Ledgers.dateFormat),
                Ledgers.accountText(e, accounts),
                Ledgers.categoryText(e, categories),
                Ledgers.notesText(r, currency),
                if (r.received > 0) amount(r.received) else "",
                if (r.paid > 0) amount(r.paid) else "",
                amount(r.balance),
            )
        }
        line()
        line("Total Received", amount(report.totalReceived))
        line("Total Paid", amount(report.totalPaid))
        line("Balance", amount(report.net))
        line("Previous Balance", amount(report.previousBalance))
        line("Balance", amount(report.closing))
        return sb.toString()
    }

    fun escape(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
}

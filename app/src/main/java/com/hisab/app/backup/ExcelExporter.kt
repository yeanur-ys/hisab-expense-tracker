package com.hisab.app.backup

import com.hisab.app.backup.XlsxWriter.Align
import com.hisab.app.backup.XlsxWriter.Cell
import com.hisab.app.backup.XlsxWriter.Style
import com.hisab.app.data.db.Account
import com.hisab.app.data.db.Category
import com.hisab.app.domain.Currency
import com.hisab.app.domain.LedgerReport
import com.hisab.app.domain.Ledgers
import com.hisab.app.domain.Money
import com.hisab.app.domain.toLocalDate
import java.io.OutputStream

/** Excel version of the statement, laid out exactly like the PDF. */
object ExcelExporter {

    private const val GREEN = "FF2E7D32"
    private const val RED = "FFC62828"
    private const val RECEIVED_FILL = "FFDFF1F1"
    private const val PAID_FILL = "FFFDE8EA"

    private val cell = Style(border = true, align = Align.CENTER, wrap = true)
    private val headerInk = cell.copy()
    private val headerGreen = cell.copy(color = GREEN)
    private val headerRed = cell.copy(color = RED)

    fun write(
        out: OutputStream,
        report: LedgerReport,
        categories: Map<Long, Category>,
        accounts: Map<Long, Account>,
        currency: Currency,
    ) {
        XlsxWriter.write(out, listOf(sheet(report, categories, accounts, currency)))
    }

    /** Whole amounts show without decimals, like the PDF; others keep their paisa. */
    private fun amount(minor: Long, style: Style): Cell =
        Cell.Number(Money.plain(minor), style.copy(numberFormat = if (minor % 100 == 0L) "#,##0" else "#,##0.00"))

    internal fun sheet(
        report: LedgerReport,
        categories: Map<Long, Category>,
        accounts: Map<Long, Account>,
        currency: Currency,
    ): XlsxWriter.Sheet {
        val s = XlsxWriter.Sheet("Income Expense", listOf(14.0, 20.0, 18.0, 32.0, 13.0, 13.0, 14.0))
        fun titleRow(text: String, size: Double) {
            s.merges += "A${s.nextRow}:G${s.nextRow}"
            s.row(Cell.Text(text, Style(size = size, align = Align.CENTER)))
        }

        // Header block
        s.row(*Array(6) { Cell.Empty }, Cell.Text(report.generated.format(Ledgers.dateFormat), Style(align = Align.RIGHT)))
        titleRow("Income Expense", 16.0)
        titleRow(report.rangeText, 12.0)
        report.title?.let { titleRow(it, 14.0) }
        s.blank()

        // Table
        s.row(
            Cell.Text("Date", headerInk), Cell.Text("Account", headerInk), Cell.Text("Category", headerInk),
            Cell.Text("Notes", headerInk), Cell.Text("Received", headerGreen), Cell.Text("Paid", headerRed),
            Cell.Text("Balance", headerInk),
        )
        s.merges += "A${s.nextRow}:F${s.nextRow}"
        s.row(
            Cell.Text("Previous Balance", cell.copy(size = 12.0)),
            *Array(5) { Cell.Blank(cell) },
            amount(report.previousBalance, cell.copy(size = 12.0)),
        )
        for (r in report.rows) {
            val e = r.entry
            s.row(
                Cell.Text(e.date.toLocalDate().format(Ledgers.dateFormat), cell),
                Cell.Text(Ledgers.accountText(e, accounts), cell),
                Cell.Text(Ledgers.categoryText(e, categories), cell),
                Cell.Text(Ledgers.notesText(r, currency), cell),
                if (r.received > 0) amount(r.received, cell.copy(fill = RECEIVED_FILL)) else Cell.Blank(cell.copy(fill = RECEIVED_FILL)),
                if (r.paid > 0) amount(r.paid, cell.copy(fill = PAID_FILL)) else Cell.Blank(cell.copy(fill = PAID_FILL)),
                amount(r.balance, cell.copy(color = if (r.balance < 0) RED else GREEN)),
            )
        }
        s.blank()
        s.blank()

        // Totals, in columns C–D like a small centered table
        val label = Style(border = true, align = Align.CENTER, size = 12.0)
        val value = label.copy()
        listOf(
            Triple("Total Received", label.copy(color = GREEN), amount(report.totalReceived, value.copy(fill = RECEIVED_FILL))),
            Triple("Total Paid", label.copy(color = RED), amount(report.totalPaid, value.copy(fill = PAID_FILL))),
            Triple("Balance", label, amount(report.net, value)),
            Triple("Previous Balance", label, amount(report.previousBalance, value)),
            Triple("Balance", label, amount(report.closing, value)),
        ).forEach { (name, style, cellValue) ->
            s.row(Cell.Empty, Cell.Empty, Cell.Text(name, style), cellValue)
        }
        return s
    }
}

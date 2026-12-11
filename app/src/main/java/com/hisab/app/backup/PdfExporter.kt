package com.hisab.app.backup

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.hisab.app.data.db.Account
import com.hisab.app.data.db.Category
import com.hisab.app.domain.Currency
import com.hisab.app.domain.LedgerReport
import com.hisab.app.domain.Ledgers
import com.hisab.app.domain.Money
import com.hisab.app.domain.toLocalDate
import java.io.OutputStream

/**
 * A4 statement in the layout of the user's existing "Income Expense" reports:
 *
 *   [icon]                                   28-Nov-2026
 *                   Income Expense
 *             26-Oct-2026 To 01-Nov-2026
 *                    <title>
 *   Date | Account | Category | Notes | Received | Paid | Balance
 *   Previous Balance ....................................  48,162
 *   rows with a running balance …
 *
 *             Total Received | Total Paid | Balance | Previous Balance | Balance
 *
 * Bangla text in accounts, categories and notes is drawn with the system fonts.
 */
object PdfExporter {

    private const val PAGE_W = 595f
    private const val PAGE_H = 842f
    private const val MARGIN = 28f
    private const val PAD = 6f

    private const val INK = 0xFF1F2328.toInt()
    private const val GRID = 0xFF3C4043.toInt()
    private const val GREEN = 0xFF2E7D32.toInt()
    private const val RED = 0xFFC62828.toInt()
    private const val RECEIVED_FILL = 0xFFDFF1F1.toInt()
    private const val PAID_FILL = 0xFFFDE8EA.toInt()

    /** Column widths, left to right: Date, Account, Category, Notes, Received, Paid, Balance. */
    private val widths = floatArrayOf(72f, 84f, 80f, 120f, 62f, 60f, 61f)

    fun write(
        out: OutputStream,
        report: LedgerReport,
        categories: Map<Long, Category>,
        accounts: Map<Long, Account>,
        currency: Currency,
        icon: Drawable? = null,
    ) {
        val cell = text(9.5f, INK)
        val amount = text(11f, INK)
        val headerInk = text(9.5f, INK)
        val headerGreen = text(9.5f, GREEN)
        val headerRed = text(9.5f, RED)
        val balanceGreen = text(11f, GREEN)
        val balanceRed = text(11f, RED)
        val previousLabel = text(12f, INK)
        val grid = Paint().apply { color = GRID; style = Paint.Style.STROKE; strokeWidth = 0.8f }
        val fill = Paint().apply { style = Paint.Style.FILL }

        fun money(v: Long) = Money.format(v, currency, withSymbol = false)

        val left = (PAGE_W - widths.sum()) / 2f
        val xs = FloatArray(widths.size + 1).also { a ->
            a[0] = left
            for (i in widths.indices) a[i + 1] = a[i] + widths[i]
        }
        val right = xs.last()

        val doc = PdfDocument()
        var pageNumber = 0
        var page: PdfDocument.Page? = null
        lateinit var canvas: Canvas
        var y = 0f

        fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNumber++
            val p = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W.toInt(), PAGE_H.toInt(), pageNumber).create())
            page = p
            canvas = p.canvas
            y = MARGIN
        }

        /** Draws one table row. cells[i] = text, paint, optional fill; returns false if it didn't fit. */
        fun row(cells: List<Triple<String, TextPaint, Int?>>, spans: IntArray? = null, minHeight: Float = 30f, force: Boolean = false): Boolean {
            val spanList = spans ?: IntArray(cells.size) { 1 }
            var col = 0
            val layouts = cells.mapIndexed { i, (value, paint, _) ->
                val w = (col until col + spanList[i]).sumOf { widths[it].toDouble() }.toFloat()
                col += spanList[i]
                layout(value, paint, (w - 2 * PAD).toInt().coerceAtLeast(10))
            }
            val height = maxOf(minHeight, (layouts.maxOfOrNull { it.height } ?: 0) + 2 * PAD + 4f)
            if (!force && y + height > PAGE_H - MARGIN) return false
            col = 0
            cells.forEachIndexed { i, (_, _, bg) ->
                val x0 = xs[col]
                val x1 = xs[col + spanList[i]]
                col += spanList[i]
                if (bg != null) {
                    fill.color = bg
                    canvas.drawRect(x0, y, x1, y + height, fill)
                }
                canvas.drawRect(x0, y, x1, y + height, grid)
                val l = layouts[i]
                canvas.save()
                canvas.translate(x0 + PAD, y + PAD + 2f)
                l.draw(canvas)
                canvas.restore()
            }
            y += height
            return true
        }

        val header = listOf(
            Triple("Date", headerInk, null),
            Triple("Account", headerInk, null),
            Triple("Category", headerInk, null),
            Triple("Notes", headerInk, null),
            Triple("Received", headerGreen, null),
            Triple("Paid", headerRed, null),
            Triple("Balance", headerInk, null),
        )

        fun ensure(cells: List<Triple<String, TextPaint, Int?>>, spans: IntArray? = null) {
            if (!row(cells, spans)) {
                newPage()
                row(header, minHeight = 28f)
                row(cells, spans, force = true)
            }
        }

        // ---- Page header ----
        newPage()
        icon?.let {
            it.setBounds(MARGIN.toInt() + 8, (MARGIN + 6).toInt(), MARGIN.toInt() + 8 + 30, (MARGIN + 6).toInt() + 30)
            it.draw(canvas)
        }
        canvas.drawText(report.generated.format(Ledgers.dateFormat), right, MARGIN + 52f, paint(12f, INK, Paint.Align.RIGHT))
        y = MARGIN + 92f
        canvas.drawText("Income Expense", PAGE_W / 2f, y, paint(21f, INK, Paint.Align.CENTER))
        y += 42f
        canvas.drawText(report.rangeText, PAGE_W / 2f, y, paint(14f, INK, Paint.Align.CENTER))
        y += 18f
        report.title?.let { title ->
            y += 22f
            val l = layout(title, text(17f, INK), (right - left).toInt())
            canvas.save()
            canvas.translate(left, y - 17f)
            l.draw(canvas)
            canvas.restore()
            y += l.height - 6f
        }
        y += 14f

        // ---- Table ----
        row(header, minHeight = 28f)
        ensure(
            listOf(
                Triple("Previous Balance", previousLabel, null),
                Triple(money(report.previousBalance), if (report.previousBalance < 0) balanceRed else amount, null),
            ),
            spans = intArrayOf(6, 1),
        )
        for (r in report.rows) {
            val e = r.entry
            ensure(
                listOf(
                    Triple(e.date.toLocalDateString(), cell, null),
                    Triple(Ledgers.accountText(e, accounts), cell, null),
                    Triple(Ledgers.categoryText(e, categories), cell, null),
                    Triple(Ledgers.notesText(r, currency), cell, null),
                    Triple(if (r.received > 0) money(r.received) else "", amount, RECEIVED_FILL),
                    Triple(if (r.paid > 0) money(r.paid) else "", amount, PAID_FILL),
                    Triple(money(r.balance), if (r.balance < 0) balanceRed else balanceGreen, null),
                ),
            )
        }
        if (report.rows.isEmpty()) {
            ensure(listOf(Triple("No transactions in this period", cell, null)), spans = intArrayOf(7))
        }

        // ---- Totals ----
        val labelW = 150f
        val valueW = 150f
        val tx0 = (PAGE_W - labelW - valueW) / 2f
        val rowH = 32f
        val totals = listOf(
            Triple("Total Received", text(13f, GREEN), money(report.totalReceived) to RECEIVED_FILL),
            Triple("Total Paid", text(13f, RED), money(report.totalPaid) to PAID_FILL),
            Triple("Balance", text(13f, INK), money(report.net) to null),
            Triple("Previous Balance", text(13f, INK), money(report.previousBalance) to null),
            Triple("Balance", text(13f, INK), money(report.closing) to null),
        )
        y += 36f
        if (y + rowH * totals.size > PAGE_H - MARGIN) newPage()
        val valuePaint = text(13f, INK)
        totals.forEach { (label, labelPaint, value) ->
            val (valueText, bg) = value
            if (bg != null) {
                fill.color = bg
                canvas.drawRect(tx0 + labelW, y, tx0 + labelW + valueW, y + rowH, fill)
            }
            canvas.drawRect(RectF(tx0, y, tx0 + labelW, y + rowH), grid)
            canvas.drawRect(RectF(tx0 + labelW, y, tx0 + labelW + valueW, y + rowH), grid)
            drawCentered(canvas, label, labelPaint, tx0, labelW, y, rowH)
            drawCentered(canvas, valueText, valuePaint, tx0 + labelW, valueW, y, rowH)
            y += rowH
        }

        page?.let { doc.finishPage(it) }
        doc.writeTo(out)
        doc.close()
    }

    private fun Long.toLocalDateString(): String = toLocalDate().format(Ledgers.dateFormat)

    private fun text(size: Float, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = Typeface.DEFAULT
    }

    private fun paint(size: Float, color: Int, align: Paint.Align) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        textAlign = align
        typeface = Typeface.DEFAULT
    }

    /** Centered, wrapped text block. */
    private fun layout(value: String, paint: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(value, 0, value.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(1.5f, 1f)
            .setIncludePad(false)
            .setMaxLines(40)
            .build()

    private fun drawCentered(canvas: Canvas, value: String, paint: TextPaint, x: Float, w: Float, y: Float, h: Float) {
        val l = layout(value, paint, (w - 2 * PAD).toInt())
        canvas.save()
        canvas.translate(x + PAD, y + (h - l.height) / 2f)
        l.draw(canvas)
        canvas.restore()
    }
}

package com.hisab.app

import com.hisab.app.backup.CsvExporter
import com.hisab.app.backup.ExcelExporter
import com.hisab.app.backup.XlsxWriter
import com.hisab.app.backup.drive.DriveClient
import com.hisab.app.data.db.Account
import com.hisab.app.data.db.Category
import com.hisab.app.data.db.Entry
import com.hisab.app.data.db.EntryType
import com.hisab.app.domain.Currencies
import com.hisab.app.domain.LedgerScope
import com.hisab.app.domain.Ledgers
import com.hisab.app.domain.RangeFilter
import com.hisab.app.domain.toMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.zip.ZipInputStream

/** The statement layout used by every export (PDF, Excel, CSV). */
class LedgerTest {
    private val cash = Account(id = 1, name = "পিওর অর্গানিক কর্পোরেশন", color = 0, openingBalance = 0)
    private val bkash = Account(id = 2, name = "bKash", color = 0, openingBalance = 100_000)
    private val eicher = Category(id = 10, name = "Eicher 13-2501", type = EntryType.INCOME, icon = "work", color = 0)
    private val personal = Category(id = 20, name = "Personal Cost", type = EntryType.EXPENSE, icon = "other", color = 0)
    private val accounts = listOf(cash, bkash)
    private val categories = mapOf(10L to eicher, 20L to personal)
    private val sat = DayOfWeek.SATURDAY

    private fun day(m: Int, d: Int) = LocalDate.of(2026, m, d).atTime(12, 0).toMillis()

    // Mirrors the sample report: previous balance 48,162, then 26 Oct – 1 Nov.
    private val entries = listOf(
        Entry(id = 1, type = EntryType.INCOME, amount = 4_816_200, categoryId = 10, accountId = 1, date = day(10, 1)),
        Entry(id = 2, type = EntryType.INCOME, amount = 388_700, categoryId = 10, accountId = 1, date = day(10, 26), note = "খোরাকি ১৩০০"),
        Entry(id = 3, type = EntryType.INCOME, amount = 698_600, quantity = 25.0, rate = 27_944, categoryId = 10, accountId = 1, date = day(10, 27)),
        Entry(id = 4, type = EntryType.EXPENSE, amount = 100_000, categoryId = 20, accountId = 1, date = day(11, 1), note = "emon bkash 1000"),
        Entry(id = 5, type = EntryType.TRANSFER, amount = 50_000, accountId = 1, toAccountId = 2, date = day(11, 1)),
        Entry(id = 6, type = EntryType.EXPENSE, amount = 999, categoryId = 20, accountId = 1, date = day(11, 5)), // after the range
    )
    private val range = RangeFilter.custom(LocalDate.of(2026, 10, 26), LocalDate.of(2026, 11, 1))

    @Test fun everythingLikeTheSample() {
        val r = Ledgers.build(LedgerScope.All(), range, sat, entries, accounts, categories, today = LocalDate.of(2026, 11, 28))
        // Opening balances (bKash 1,000) + October 1 income 48,162.
        assertEquals(4_916_200L, r.previousBalance)
        assertEquals(listOf(2L, 3L, 4L, 5L), r.rows.map { it.entry.id })
        assertEquals(listOf(388_700L, 698_600L, 0L, 0L), r.rows.map { it.received })
        assertEquals(listOf(0L, 0L, 100_000L, 0L), r.rows.map { it.paid })
        assertEquals(listOf(5_304_900L, 6_003_500L, 5_903_500L, 5_903_500L), r.rows.map { it.balance })
        assertEquals(1_087_300L, r.totalReceived)
        assertEquals(100_000L, r.totalPaid)
        assertEquals(987_300L, r.net)
        assertEquals(5_903_500L, r.closing)
        assertEquals("26-Oct-2026 To 01-Nov-2026", r.rangeText)
        assertEquals(null, r.title)
        assertEquals("28-Nov-2026", r.generated.format(Ledgers.dateFormat))
    }

    @Test fun onePaymentMethodCountsTransfers() {
        val r = Ledgers.build(LedgerScope.OfAccount(2), range, sat, entries, accounts, categories)
        assertEquals("bKash", r.title)
        assertEquals(100_000L, r.previousBalance)
        assertEquals(listOf(5L), r.rows.map { it.entry.id })
        assertEquals(50_000L, r.rows[0].received)
        assertEquals(150_000L, r.closing)
    }

    @Test fun oneCategory() {
        val r = Ledgers.build(LedgerScope.OfCategory(10), range, sat, entries, accounts, categories)
        assertEquals("Eicher 13-2501", r.title)
        assertEquals(4_816_200L, r.previousBalance)
        assertEquals(listOf(2L, 3L), r.rows.map { it.entry.id })
    }

    @Test fun onlyExpenses() {
        val r = Ledgers.build(LedgerScope.All(EntryType.EXPENSE), range, sat, entries, accounts, categories)
        assertEquals("Expense", r.title)
        assertEquals(0L, r.previousBalance)
        assertEquals(listOf(4L), r.rows.map { it.entry.id })
        assertEquals(-100_000L, r.closing)
    }

    @Test fun notesShowWorkingAndTransfers() {
        val r = Ledgers.build(LedgerScope.All(), range, sat, entries, accounts, categories)
        val bdt = Currencies.byCode("BDT")
        assertEquals("25 × 279.44 = 6,986", Ledgers.notesText(r.rows[1], bdt))
        assertEquals("খোরাকি ১৩০০", Ledgers.notesText(r.rows[0], bdt))
        assertEquals("Transfer 500", Ledgers.notesText(r.rows[3], bdt))
        assertEquals("পিওর অর্গানিক কর্পোরেশন → bKash", Ledgers.accountText(r.rows[3].entry, accounts.associateBy { it.id }))
        assertEquals("hisab-2026-10-26-to-2026-11-01", Ledgers.fileName(r))
        val cat = Ledgers.build(LedgerScope.OfCategory(10), range, sat, entries, accounts, categories)
        assertEquals("hisab-eicher-13-2501-2026-10-26-to-2026-11-01", Ledgers.fileName(cat))
    }

    @Test fun excelHasTheSameLayout() {
        val r = Ledgers.build(LedgerScope.OfCategory(10), range, sat, entries, accounts, categories, today = LocalDate.of(2026, 11, 28))
        val out = ByteArrayOutputStream()
        ExcelExporter.write(out, r, categories, accounts.associateBy { it.id }, Currencies.default)
        val files = unzip(out.toByteArray())
        val sheet = files.getValue("xl/worksheets/sheet1.xml")
        listOf("Income Expense", "26-Oct-2026 To 01-Nov-2026", "Eicher 13-2501", "Previous Balance", "Received", "Paid",
            "Total Received", "Total Paid", "28-Nov-2026", "খোরাকি ১৩০০").forEach {
            assertTrue("missing $it", sheet.contains(it))
        }
        assertTrue(sheet.contains("<mergeCell ref=\"A7:F7\"/>"))          // Previous Balance spans six columns
        assertTrue(sheet.contains("<v>48162.00</v>"))
        val styles = files.getValue("xl/styles.xml")
        assertTrue(styles.contains("FFDFF1F1") && styles.contains("FFFDE8EA")) // received / paid fills
        assertTrue(styles.contains("formatCode=\"#,##0\""))
    }

    @Test fun csvHasTheSameLayout() {
        val r = Ledgers.build(LedgerScope.All(), range, sat, entries, accounts, categories)
        val csv = CsvExporter.build(r, categories, accounts.associateBy { it.id }, Currencies.default)
        assertTrue(csv.startsWith("﻿Income Expense"))
        assertTrue(csv.contains("Date,Account,Category,Notes,Received,Paid,Balance"))
        assertTrue(csv.contains("Previous Balance,,,,,,49162.00"))
        assertTrue(csv.contains("Total Received,10873.00"))
    }

    @Test fun xlsxHelpers() {
        assertEquals("A", XlsxWriter.columnName(0))
        assertEquals("AA", XlsxWriter.columnName(26))
        assertEquals("a &amp; b &lt;c&gt;", XlsxWriter.escape("a & b <c>\u0001"))
    }

    @Test fun driveResponsesAndUploads() {
        val files = DriveClient.parseFiles(
            """{"files":[{"id":"abc","name":"hisab-backup-2026-12-02.json","modifiedTime":"2026-12-02T08:30:00.000Z","size":"2048"}]}""",
        )
        assertEquals("abc", files.single().id)
        assertEquals(2048L, files.single().size)
        assertEquals("2026-12-02T08:30:00Z", files.single().modified.toString())
        assertEquals("Invalid Credentials", DriveClient.errorMessage("""{"error":{"code":401,"message":"Invalid Credentials"}}"""))
        assertEquals("it\\'s", DriveClient.quote("it's"))
        val body = DriveClient.multipart("b", """{"name":"x"}""", "DATA".toByteArray()).decodeToString()
        assertEquals("--b\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n{\"name\":\"x\"}\r\n--b\r\nContent-Type: application/json\r\n\r\nDATA\r\n--b--\r\n", body)
    }

    private fun unzip(bytes: ByteArray): Map<String, String> {
        val files = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                files[e.name] = zip.readBytes().decodeToString()
            }
        }
        return files
    }
}

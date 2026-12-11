package com.hisab.app

import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hisab.app.backup.ExcelExporter
import com.hisab.app.backup.PdfExporter
import com.hisab.app.data.db.Account
import com.hisab.app.data.db.Category
import com.hisab.app.data.db.Entry
import com.hisab.app.data.db.EntryType
import com.hisab.app.domain.Currencies
import com.hisab.app.domain.LedgerScope
import com.hisab.app.domain.Ledgers
import com.hisab.app.domain.RangeFilter
import com.hisab.app.domain.toMillis
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/**
 * Writes a sample statement PDF and Excel file into the debug app's files folder so the layout
 * can be looked at: adb shell run-as com.hisab.app.debug cat files/sample.pdf > sample.pdf
 */
@RunWith(AndroidJUnit4::class)
class PdfLayoutCheck {
    @Test fun writeSampleStatement() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val account = Account(id = 1, name = "পিওর অর্গানিক কর্পোরেশন", color = 0)
        val eicher = Category(id = 10, name = "Eicher 13-2501", type = EntryType.INCOME, icon = "work", color = 0)
        val abbu = Category(id = 11, name = "Abbu Expense", type = EntryType.EXPENSE, icon = "family", color = 0)
        val maint = Category(id = 12, name = "Maintenance 13-2501", type = EntryType.EXPENSE, icon = "build", color = 0)
        val personal = Category(id = 13, name = "Personal Cost", type = EntryType.EXPENSE, icon = "other", color = 0)
        fun day(m: Int, d: Int) = LocalDate.of(2026, m, d).atTime(12, 0).toMillis()
        var id = 0L
        fun income(m: Int, d: Int, amount: Long, note: String = "", qty: Double = 1.0, rate: Long = amount) =
            Entry(id = ++id, type = EntryType.INCOME, amount = amount * 100, quantity = qty, rate = rate * 100, categoryId = 10, accountId = 1, date = day(m, d), note = note)
        fun expense(m: Int, d: Int, amount: Long, cat: Long, note: String) =
            Entry(id = ++id, type = EntryType.EXPENSE, amount = amount * 100, rate = amount * 100, categoryId = cat, accountId = 1, date = day(m, d), note = note)

        val entries = listOf(
            income(10, 1, 48_162),
            income(10, 26, 3_887, "২৫১১৯০*৪০=১০০৪৭\nতেল ৩৬ =৪৮৬০\nখোরাকি ১৩০০"),
            income(10, 27, 6_986, "মাগুরা\n২৫৯৩০*৫৪০=১৪০০২\nতেল ৪৮= ৬৪৮০\nপয়েন্ট ২০৩০\nখোরাকি ১৭০০\nক্যাশ বাচে ৩৭৯২\n\nলোকাল\n১৮৯৭৩০*৪০=৭৫৮৯\nতেল ২৭=৩৬৪৫"),
            income(10, 28, 7_883, "মাগুরা\n৩১৩৯৫*৫৩০=১৬৬৩৯\nতেল৪৮= ৬৪৮০\nপয়েন্ট ২০৩০\nখোরাকি ১৯০০\n\n\nলোকাল১০৩৭৪০*৪০=৪১৪৯\nতেল ১৫=২০২৫"),
            income(10, 29, 4_180, "লোকাল\n২২৪৯২৫*৩৮= ৮৫৪৭\nতেল ২৭,৫= ৩৭১২\nথামকো ১০০০\nতেল ৩= ৪০৫\nকমিশন ১২৫০\nখোরাকি="),
            income(10, 30, 5_687, "লোকাল\n১৩২৪০০*৩৫=৪৬৩৪\nদিনচুক্তি ৩৫০০\nতেল ১২৫=১৬৮৭\nখোরাকি ৭৬০"),
            expense(10, 30, 1_000, 11, "আব্বু নিলো"),
            expense(10, 30, 1_200, 12, "নাইট ২০০\nপুলিশ ১০০০"),
            income(10, 31, 2_736),
            expense(11, 1, 1_000, 13, "emon bkash 1000"),
            income(11, 1, 4_468, "120 Ton contract", qty = 120.0, rate = 0).let { it.copy(rate = 3_723, amount = 446_760) },
        )
        val categories = listOf(eicher, abbu, maint, personal).associateBy { it.id }
        val report = Ledgers.build(
            LedgerScope.All(),
            RangeFilter.custom(LocalDate.of(2026, 10, 26), LocalDate.of(2026, 11, 1)),
            java.time.DayOfWeek.SATURDAY,
            entries,
            listOf(account),
            categories,
            today = LocalDate.of(2026, 11, 28),
        ).copy(title = "Eicher 13-2501")

        val pdf = File(context.filesDir, "sample.pdf")
        pdf.outputStream().use {
            PdfExporter.write(it, report, categories, mapOf(1L to account), Currencies.default, ContextCompat.getDrawable(context, R.mipmap.ic_launcher))
        }
        val xlsx = File(context.filesDir, "sample.xlsx")
        xlsx.outputStream().use { ExcelExporter.write(it, report, categories, mapOf(1L to account), Currencies.default) }
        assertTrue(pdf.length() > 1000 && xlsx.length() > 1000)
    }
}

package com.hisab.app

import com.hisab.app.backup.BackupData
import com.hisab.app.backup.BackupJson
import com.hisab.app.backup.CsvExporter
import com.hisab.app.data.db.Account
import com.hisab.app.data.db.Budget
import com.hisab.app.data.db.Category
import com.hisab.app.data.db.Entry
import com.hisab.app.data.db.EntryType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private val data = BackupData(
        exportedAt = 1_700_000_000_000,
        currency = "BDT",
        accounts = listOf(Account(id = 1, name = "Cash", color = -1, openingBalance = 1_000)),
        categories = listOf(Category(id = 5, name = "Food, snacks", type = EntryType.EXPENSE, icon = "food", color = -2)),
        entries = listOf(
            Entry(id = 9, type = EntryType.EXPENSE, amount = 12_550, rate = 12_550, categoryId = 5, accountId = 1, date = 1_700_000_000_000, note = "Lunch \"biryani\""),
        ),
        budgets = listOf(Budget(id = 3, categoryId = 5, amount = 500_000)),
    )

    @Test fun jsonRoundTrip() {
        val decoded = BackupJson.decode(BackupJson.encode(data))
        assertEquals(data, decoded)
    }

    @Test fun ignoresUnknownFieldsFromNewerVersions() {
        val json = BackupJson.encode(data).replaceFirst("{", "{\"someFutureField\": 42,")
        assertEquals(data, BackupJson.decode(json))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsRandomFiles() {
        BackupJson.decode("hello world")
    }

    @Test fun dropsEntriesForMissingAccounts() {
        val broken = data.copy(entries = data.entries + data.entries[0].copy(id = 10, accountId = 99))
        assertEquals(1, BackupJson.decode(BackupJson.encode(broken)).entries.size)
    }

    @Test fun oldBackupsWithoutQuantityGetRateFromAmount() {
        val json = BackupJson.encode(data).replace(Regex("\"quantity\":\\s*[0-9.]+,?"), "").replace(Regex("\"rate\":\\s*[0-9]+,?"), "")
        val e = BackupJson.decode(json).entries.single()
        assertEquals(1.0, e.quantity, 0.0)
        assertEquals(e.amount, e.rate)
    }

    @Test fun unitBasedEntriesSurviveRoundTrip() {
        val unit = data.copy(entries = listOf(data.entries[0].copy(amount = 10_200_000, quantity = 120.0, rate = 85_000)))
        assertEquals(unit.entries, BackupJson.decode(BackupJson.encode(unit)).entries)
    }

    @Test fun csvEscapesCommasAndQuotes() {
        assertEquals("\"Food, snacks\"", CsvExporter.escape("Food, snacks"))
        assertEquals("\"Lunch \"\"biryani\"\"\"", CsvExporter.escape("Lunch \"biryani\""))
        assertEquals("plain", CsvExporter.escape("plain"))
    }
}

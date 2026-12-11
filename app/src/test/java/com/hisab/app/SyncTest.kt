package com.hisab.app

import com.hisab.app.backup.BackupData
import com.hisab.app.data.Repository
import com.hisab.app.data.db.Account
import com.hisab.app.data.db.Entry
import com.hisab.app.data.db.EntryType
import com.hisab.app.data.db.Uids
import com.hisab.app.data.sync.SyncAccount
import com.hisab.app.data.sync.SyncCategory
import com.hisab.app.data.sync.SyncEntry
import com.hisab.app.data.sync.SyncFile
import com.hisab.app.data.sync.SyncJson
import com.hisab.app.data.sync.SyncMerge
import com.hisab.app.data.sync.SyncState
import com.hisab.app.data.sync.SyncTombstone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncTest {
    private val now = 1_800_000_000_000
    private val cash = SyncAccount("a:cash", "Cash", "cash", 1, 0, 0, 0)
    private val bkash = SyncAccount("a:bkash", "bKash", "phone", 2, 0, 1, 0)
    private val food = SyncCategory("c:expense:food", "Food", EntryType.EXPENSE, "food", 3, 0, 0)

    private fun entry(uid: String, amount: Long, updatedAt: Long, account: String = "a:cash", category: String? = "c:expense:food") =
        SyncEntry(uid, EntryType.EXPENSE, amount, 1.0, amount, category, account, null, now - 5_000, "", null, updatedAt)

    private fun state(vararg entries: SyncEntry, tombstones: List<SyncTombstone> = emptyList(), accounts: List<SyncAccount> = listOf(cash, bkash)) =
        SyncState(accounts = accounts, categories = listOf(food), entries = entries.toList(), tombstones = tombstones).sorted()

    @Test fun newOnEitherPhoneIsKept() {
        val merged = SyncMerge.merge(state(entry("x", 100, now - 10)), state(entry("y", 200, now - 20)), now)
        assertEquals(listOf("x", "y"), merged.entries.map { it.uid })
    }

    @Test fun newerEditWins() {
        val phoneA = state(entry("x", 100, now - 100))
        val phoneB = state(entry("x", 999, now - 50))
        assertEquals(999L, SyncMerge.merge(phoneA, phoneB, now).entries.single().amount)
        assertEquals(999L, SyncMerge.merge(phoneB, phoneA, now).entries.single().amount)
    }

    @Test fun bothPhonesReachTheSameResult() {
        val phoneA = state(entry("x", 100, now - 100), entry("z", 5, now - 100), tombstones = listOf(SyncTombstone("w", now - 10)))
        val phoneB = state(entry("x", 100, now - 100), entry("w", 7, now - 300), entry("y", 1, now - 1))
        val ab = SyncMerge.merge(phoneA, phoneB, now)
        assertEquals(ab, SyncMerge.merge(phoneB, phoneA, now))
        assertEquals("merging again changes nothing", ab, SyncMerge.merge(ab, ab, now))
        assertEquals(ab, SyncMerge.merge(ab, phoneB, now))
    }

    @Test fun exactTieIsSettledTheSameWayOnBothPhones() {
        val a = state(entry("x", 100, now - 100))
        val b = state(entry("x", 200, now - 100))
        assertEquals(SyncMerge.merge(a, b, now), SyncMerge.merge(b, a, now))
    }

    @Test fun deletedForGoodStaysDeleted() {
        val phoneA = state(tombstones = listOf(SyncTombstone("x", now - 10)))
        val phoneB = state(entry("x", 100, now - 100))
        val merged = SyncMerge.merge(phoneA, phoneB, now)
        assertTrue(merged.entries.isEmpty())
        assertEquals(listOf(SyncTombstone("x", now - 10)), merged.tombstones)
    }

    @Test fun editedAfterTheDeleteComesBack() {
        val phoneA = state(tombstones = listOf(SyncTombstone("x", now - 100)))
        val phoneB = state(entry("x", 100, now - 10))
        val merged = SyncMerge.merge(phoneA, phoneB, now)
        assertEquals(listOf("x"), merged.entries.map { it.uid })
        assertTrue("tombstone of a live record is dropped", merged.tombstones.isEmpty())
    }

    @Test fun recentlyDeletedTravelsAsAnEdit() {
        val trashed = entry("x", 100, now - 10).copy(deletedAt = now - 10)
        val merged = SyncMerge.merge(state(trashed), state(entry("x", 100, now - 500)), now)
        assertEquals(now - 10, merged.entries.single().deletedAt)
    }

    @Test fun deletedAccountTakesItsNewTransactionsAlong() {
        val phoneA = state(accounts = listOf(cash), tombstones = listOf(SyncTombstone("a:bkash", now - 10)))
        val phoneB = state(entry("x", 100, now - 50, account = "a:bkash"))
        val merged = SyncMerge.merge(phoneA, phoneB, now)
        assertEquals(listOf("a:cash"), merged.accounts.map { it.uid })
        assertTrue(merged.entries.isEmpty())
    }

    @Test fun deletedCategoryLeavesTransactionsUncategorized() {
        val phoneA = SyncState(accounts = listOf(cash), tombstones = listOf(SyncTombstone(food.uid, now - 10)))
        val phoneB = state(entry("x", 100, now - 50))
        assertNull(SyncMerge.merge(phoneA, phoneB, now).entries.single().category)
    }

    @Test fun veryOldTombstonesAreForgotten() {
        val old = now - (SyncMerge.TOMBSTONE_DAYS + 1) * 24 * 60 * 60 * 1000
        val merged = SyncMerge.merge(state(tombstones = listOf(SyncTombstone("gone", old))), state(), now)
        assertTrue(merged.tombstones.isEmpty())
    }

    @Test fun syncFileRoundTrip() {
        val file = SyncFile(generation = "g1", savedAt = now, currency = "BDT", state = state(entry("x", 100, now)))
        assertEquals(file, SyncJson.decode(SyncJson.encode(file)))
    }

    @Test fun sameNameMeansSameAccountOnEveryPhone() {
        assertEquals(Uids.account("Cash"), Uids.account(" cash "))
        assertNotEquals(Uids.category(EntryType.EXPENSE, "Other"), Uids.category(EntryType.INCOME, "Other"))
        val taken = mutableSetOf<String>()
        assertEquals(listOf("a:cash", "a:cash:2"), listOf(Uids.unique("a:cash", taken), Uids.unique("a:cash", taken)))
    }

    @Test fun defaultDataHasUniqueIds() {
        val uids = com.hisab.app.data.DefaultData.accounts.map { it.uid } + com.hisab.app.data.DefaultData.categories.map { it.uid }
        assertTrue(uids.none { it.isBlank() })
        assertEquals(uids.size, uids.toSet().size)
    }

    @Test fun oldBackupRestoredOnTwoPhonesGivesTheSameIds() {
        val backup = BackupData(
            accounts = listOf(Account(id = 1, name = "Cash", color = 0)),
            categories = emptyList(),
            entries = listOf(
                Entry(id = 4, type = EntryType.EXPENSE, amount = 500, rate = 500, accountId = 1, date = now, note = "tea"),
                Entry(id = 9, type = EntryType.EXPENSE, amount = 500, rate = 500, accountId = 1, date = now, note = "tea"),
            ),
        )
        val first = Repository.withUids(backup)
        val second = Repository.withUids(backup.copy(accounts = listOf(Account(id = 7, name = "Cash", color = 0)), entries = backup.entries.map { it.copy(accountId = 7) }))
        assertEquals(first.entries.map { it.uid }, second.entries.map { it.uid })
        assertEquals("identical twins stay two transactions", 2, first.entries.map { it.uid }.toSet().size)
        assertEquals("a:cash", first.accounts.single().uid)
    }
}

package com.hisab.app

import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hisab.app.data.DefaultData
import com.hisab.app.data.Repository
import com.hisab.app.data.db.AppDatabase
import com.hisab.app.data.db.Entry
import com.hisab.app.data.db.EntryType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Two in-memory databases play two phones; the "Drive file" is just the last state handed over. */
@RunWith(AndroidJUnit4::class)
class SyncDbCheck {
    private var clock = 1_800_000_000_000L

    private fun phone(): Pair<AppDatabase, Repository> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .addCallback(object : RoomDatabase.Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) = DefaultData.seed(db)
            })
            .build()
        return db to Repository(db) { clock++ }
    }

    /** One phone's sync: merge the shared state in, then the result becomes the shared state. */
    private suspend fun sync(repo: Repository, shared: com.hisab.app.data.sync.SyncState?) =
        if (shared == null) repo.exportSync() else repo.applySync(shared, replace = false).first

    @Test fun twoPhonesConverge() = runBlocking {
        val (dbA, a) = phone()
        val (dbB, b) = phone()
        val cashA = dbA.accounts().getAll().first { it.name == "Cash" }
        val cashB = dbB.accounts().getAll().first { it.name == "Cash" }
        val foodB = dbB.categories().getAll().first { it.name == "Food & Dining" }

        a.saveEntry(Entry(type = EntryType.INCOME, amount = 50_000, rate = 50_000, accountId = cashA.id, date = clock, note = "from A"))
        b.saveEntry(Entry(type = EntryType.EXPENSE, amount = 2_000, rate = 2_000, accountId = cashB.id, categoryId = foodB.id, date = clock, note = "from B"))

        var shared = sync(a, null)
        shared = sync(b, shared)
        shared = sync(a, shared)
        assertEquals(a.exportSync(), b.exportSync())
        assertEquals("default accounts matched by name, not duplicated", 4, dbA.accounts().getAll().size)
        assertEquals(setOf("from A", "from B"), dbA.entries().getAll().map { it.note }.toSet())
        val onA = dbA.entries().getAll().first { it.note == "from B" }
        assertEquals("category reference mapped to A's own id", "Food & Dining", dbA.categories().getAll().first { it.id == onA.categoryId }.name)

        // Edit on B, delete for good on A, rename an account on A
        val fromAOnB = dbB.entries().getAll().first { it.note == "from A" }
        b.saveEntry(fromAOnB.copy(amount = 60_000, rate = 60_000))
        val fromBOnA = dbA.entries().getAll().first { it.note == "from B" }
        a.deleteEntryForever(fromBOnA.id)
        a.saveAccount(cashA.copy(name = "Wallet"))

        shared = sync(b, shared)
        shared = sync(a, shared)
        sync(b, shared)
        assertEquals(a.exportSync(), b.exportSync())
        assertEquals(listOf(60_000L), dbB.entries().getAll().map { it.amount })
        assertTrue(dbB.accounts().getAll().any { it.name == "Wallet" })

        // Recently deleted travels too, and restoring does
        val left = dbA.entries().getAll().single()
        a.deleteEntry(left.id)
        shared = sync(a, shared)
        sync(b, shared)
        assertTrue(dbB.entries().getAll().isEmpty())
        assertEquals(1, dbB.entries().getEverything().size)
        dbA.close(); dbB.close()
    }
}

package com.hisab.app.data

import androidx.room.withTransaction
import com.hisab.app.backup.BackupData
import com.hisab.app.data.db.Account
import com.hisab.app.data.db.AppDatabase
import com.hisab.app.data.db.Budget
import com.hisab.app.data.db.Category
import com.hisab.app.data.db.Entry
import com.hisab.app.data.db.TRASH_DAYS
import com.hisab.app.data.db.Tombstone
import com.hisab.app.data.db.Uids
import com.hisab.app.data.sync.SyncAccount
import com.hisab.app.data.sync.SyncBudget
import com.hisab.app.data.sync.SyncCategory
import com.hisab.app.data.sync.SyncEntry
import com.hisab.app.data.sync.SyncMerge
import com.hisab.app.data.sync.SyncState
import com.hisab.app.data.sync.SyncTombstone

/**
 * All reads and writes of the database.
 * Every change stamps the record's updatedAt, and every permanent delete leaves a [Tombstone],
 * so sync can carry both to your other phones.
 */
class Repository(private val db: AppDatabase, private val clock: () -> Long = System::currentTimeMillis) {

    val accounts = db.accounts().observeAll()
    val categories = db.categories().observeAll()
    val entries = db.entries().observeAll()
    val budgets = db.budgets().observeAll()
    val deletedEntries = db.entries().observeDeleted()

    // Transactions

    suspend fun saveEntry(entry: Entry) = db.withTransaction {
        val uid = entry.uid.ifBlank { existing(entry.id) { db.entries().uidOf(it) } ?: Uids.random() }
        db.entries().upsert(entry.copy(uid = uid, updatedAt = clock()))
        db.tombstones().delete(uid)
    }

    /** Moves a transaction to Recently deleted. */
    suspend fun deleteEntry(id: Long) = db.entries().moveToTrash(id, clock())
    suspend fun restoreEntry(id: Long) = db.entries().restore(id, clock())

    suspend fun deleteEntryForever(id: Long) = db.withTransaction {
        bury(listOfNotNull(db.entries().uidOf(id)))
        db.entries().delete(id)
    }

    suspend fun emptyTrash() = db.withTransaction {
        bury(db.entries().trashUids())
        db.entries().emptyTrash()
    }

    /** Removes for good everything deleted more than [TRASH_DAYS] days ago. Returns how many. */
    suspend fun purgeOldDeleted(now: Long = clock()): Int = db.withTransaction {
        val cutoff = now - TRASH_DAYS * 24L * 60 * 60 * 1000
        bury(db.entries().trashUidsBefore(cutoff))
        db.entries().purgeDeletedBefore(cutoff)
    }

    // Accounts, categories, budgets

    suspend fun saveAccount(account: Account) = db.withTransaction {
        val uid = account.uid.ifBlank {
            existing(account.id) { db.accounts().uidOf(it) }
                ?: Uids.unique(Uids.account(account.name), db.accounts().getAll().map { it.uid }.toMutableSet())
        }
        db.accounts().upsert(account.copy(uid = uid, updatedAt = clock()))
        db.tombstones().delete(uid)
    }

    /** Removes the account and every transaction that touches it. */
    suspend fun deleteAccount(id: Long) = db.withTransaction {
        bury(db.entries().uidsForAccount(id) + listOfNotNull(db.accounts().uidOf(id)))
        db.entries().deleteForAccount(id)
        db.accounts().delete(id)
    }

    suspend fun saveCategory(category: Category) = db.withTransaction {
        val uid = category.uid.ifBlank {
            existing(category.id) { db.categories().uidOf(it) }
                ?: Uids.unique(Uids.category(category.type, category.name), db.categories().getAll().map { it.uid }.toMutableSet())
        }
        db.categories().upsert(category.copy(uid = uid, updatedAt = clock()))
        db.tombstones().delete(uid)
    }

    /** Removes the category; its transactions stay, marked as uncategorized. */
    suspend fun deleteCategory(id: Long) = db.withTransaction {
        bury(db.budgets().uidsForCategory(id) + listOfNotNull(db.categories().uidOf(id)))
        db.entries().clearCategory(id, clock())
        db.budgets().deleteForCategory(id)
        db.categories().delete(id)
    }

    suspend fun saveBudget(budget: Budget) = db.withTransaction {
        val uid = budget.uid.ifBlank {
            existing(budget.id) { db.budgets().uidOf(it) }
                ?: Uids.unique(
                    Uids.budget(budget.categoryId?.let { db.categories().uidOf(it) }),
                    db.budgets().getAll().map { it.uid }.toMutableSet(),
                )
        }
        db.budgets().upsert(budget.copy(uid = uid, updatedAt = clock()))
        db.tombstones().delete(uid)
    }

    suspend fun deleteBudget(id: Long) = db.withTransaction {
        bury(listOfNotNull(db.budgets().uidOf(id)))
        db.budgets().delete(id)
    }

    // Backup files

    suspend fun snapshot(): BackupData = BackupData(
        accounts = db.accounts().getAll(),
        categories = db.categories().getAll(),
        entries = db.entries().getAll(),
        budgets = db.budgets().getAll(),
    )

    suspend fun replaceAll(data: BackupData) = db.withTransaction {
        val withIds = withUids(data)
        clearAll()
        db.accounts().insertAll(withIds.accounts)
        db.categories().insertAll(withIds.categories)
        db.entries().insertAll(withIds.entries)
        db.budgets().insertAll(withIds.budgets)
    }

    suspend fun resetToDefaults() = db.withTransaction {
        clearAll()
        db.accounts().insertAll(DefaultData.accounts)
        db.categories().insertAll(DefaultData.categories)
    }

    // Sync

    /** This phone's data in the shared sync form. */
    suspend fun exportSync(): SyncState = db.withTransaction { readSync() }

    /**
     * Brings this phone in line with [remote] in one database transaction, so an edit made while
     * the sync was downloading isn't lost. With [replace], [remote] wins outright (another phone
     * restored a backup or erased everything); otherwise the two are merged.
     * Returns the resulting state and whether anything on this phone changed.
     */
    suspend fun applySync(remote: SyncState, replace: Boolean): Pair<SyncState, Boolean> = db.withTransaction {
        val local = readSync()
        val result = if (replace) SyncMerge.consistent(remote).sorted() else SyncMerge.merge(local, remote, clock())
        val changed = result != local
        if (changed) writeSync(result)
        result to changed
    }

    private suspend fun readSync(): SyncState {
        val accounts = db.accounts().getAll()
        val categories = db.categories().getAll()
        val accountUid = accounts.associate { it.id to it.uid }
        val categoryUid = categories.associate { it.id to it.uid }
        return SyncState(
            accounts = accounts.map { SyncAccount(it.uid, it.name, it.icon, it.color, it.openingBalance, it.sortOrder, it.updatedAt) },
            categories = categories.map { SyncCategory(it.uid, it.name, it.type, it.icon, it.color, it.sortOrder, it.updatedAt) },
            entries = db.entries().getEverything().mapNotNull { e ->
                val account = accountUid[e.accountId] ?: return@mapNotNull null
                val to = e.toAccountId?.let { accountUid[it] ?: return@mapNotNull null }
                SyncEntry(
                    e.uid, e.type, e.amount, e.quantity, e.rate, e.categoryId?.let(categoryUid::get),
                    account, to, e.date, e.note, e.deletedAt, e.updatedAt,
                )
            },
            budgets = db.budgets().getAll().map { SyncBudget(it.uid, it.categoryId?.let(categoryUid::get), it.amount, it.updatedAt) },
            tombstones = db.tombstones().getAll().map { SyncTombstone(it.uid, it.deletedAt) },
        ).sorted()
    }

    /** Makes the database hold exactly [state], keeping each record's local id where it already exists. */
    private suspend fun writeSync(state: SyncState) {
        val localAccounts = db.accounts().getAll().associateBy { it.uid }
        state.accounts.forEach { a ->
            val current = localAccounts[a.uid]
            val row = Account(current?.id ?: 0, a.name, a.icon, a.color, a.openingBalance, a.sortOrder, a.uid, a.updatedAt)
            if (row != current) db.accounts().upsert(row)
        }
        val accountUids = state.accounts.map { it.uid }.toSet()
        localAccounts.values.filter { it.uid !in accountUids }.forEach { db.accounts().delete(it.id) }
        val accountId = db.accounts().getAll().associate { it.uid to it.id }

        val localCategories = db.categories().getAll().associateBy { it.uid }
        state.categories.forEach { c ->
            val current = localCategories[c.uid]
            val row = Category(current?.id ?: 0, c.name, c.type, c.icon, c.color, c.sortOrder, c.uid, c.updatedAt)
            if (row != current) db.categories().upsert(row)
        }
        val categoryUids = state.categories.map { it.uid }.toSet()
        localCategories.values.filter { it.uid !in categoryUids }.forEach { db.categories().delete(it.id) }
        val categoryId = db.categories().getAll().associate { it.uid to it.id }

        val localEntries = db.entries().getEverything().associateBy { it.uid }
        state.entries.forEach { e ->
            val current = localEntries[e.uid]
            val row = Entry(
                id = current?.id ?: 0,
                type = e.type,
                amount = e.amount,
                quantity = e.quantity,
                rate = e.rate,
                categoryId = e.category?.let(categoryId::get),
                accountId = accountId.getValue(e.account),
                toAccountId = e.toAccount?.let(accountId::getValue),
                date = e.date,
                note = e.note,
                deletedAt = e.deletedAt,
                uid = e.uid,
                updatedAt = e.updatedAt,
            )
            if (row != current) db.entries().upsert(row)
        }
        val entryUids = state.entries.map { it.uid }.toSet()
        localEntries.values.filter { it.uid !in entryUids }.forEach { db.entries().delete(it.id) }

        val localBudgets = db.budgets().getAll().associateBy { it.uid }
        state.budgets.forEach { b ->
            val current = localBudgets[b.uid]
            val row = Budget(current?.id ?: 0, b.category?.let(categoryId::get), b.amount, b.uid, b.updatedAt)
            if (row != current) db.budgets().upsert(row)
        }
        val budgetUids = state.budgets.map { it.uid }.toSet()
        localBudgets.values.filter { it.uid !in budgetUids }.forEach { db.budgets().delete(it.id) }

        db.tombstones().clear()
        db.tombstones().insertAll(state.tombstones.map { Tombstone(it.uid, it.deletedAt) })
    }

    // Helpers

    private suspend fun existing(id: Long, lookup: suspend (Long) -> String?): String? =
        if (id == 0L) null else lookup(id)?.takeIf { it.isNotBlank() }

    private suspend fun bury(uids: List<String>) {
        val at = clock()
        db.tombstones().insertAll(uids.filter { it.isNotBlank() }.map { Tombstone(it, at) })
    }

    private suspend fun clearAll() {
        db.entries().clear()
        db.budgets().clear()
        db.categories().clear()
        db.accounts().clear()
        db.tombstones().clear()
    }

    companion object {
        /** Fills in uids for backups made before sync existed, the same way the database upgrade does. */
        fun withUids(data: BackupData): BackupData {
            val accountTaken = mutableSetOf<String>()
            val accounts = data.accounts.map { it.copy(uid = Uids.unique(it.uid.ifBlank { Uids.account(it.name) }, accountTaken)) }
            val categoryTaken = mutableSetOf<String>()
            val categories = data.categories.map {
                it.copy(uid = Uids.unique(it.uid.ifBlank { Uids.category(it.type, it.name) }, categoryTaken))
            }
            val accountName = data.accounts.associate { it.id to it.name }
            val categoryUid = categories.associate { it.id to it.uid }
            val entryTaken = mutableSetOf<String>()
            val entries = data.entries.map { e ->
                val base = e.uid.ifBlank {
                    Uids.legacyEntry(e.type.name, e.amount, e.date, accountName[e.accountId], e.toAccountId?.let(accountName::get), e.note)
                }
                e.copy(uid = Uids.unique(base, entryTaken))
            }
            val budgetTaken = mutableSetOf<String>()
            val budgets = data.budgets.map { b ->
                b.copy(uid = Uids.unique(b.uid.ifBlank { Uids.budget(b.categoryId?.let(categoryUid::get)) }, budgetTaken))
            }
            return data.copy(accounts = accounts, categories = categories, entries = entries, budgets = budgets)
        }
    }
}

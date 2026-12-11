package com.hisab.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY sortOrder, id")
    fun observeAll(): Flow<List<Account>>

    @Query("SELECT * FROM accounts ORDER BY sortOrder, id")
    suspend fun getAll(): List<Account>

    @Upsert
    suspend fun upsert(account: Account)

    @Insert
    suspend fun insertAll(items: List<Account>)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT uid FROM accounts WHERE id = :id")
    suspend fun uidOf(id: Long): String?

    @Query("DELETE FROM accounts")
    suspend fun clear()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY sortOrder, id")
    fun observeAll(): Flow<List<Category>>

    @Query("SELECT * FROM categories ORDER BY sortOrder, id")
    suspend fun getAll(): List<Category>

    @Upsert
    suspend fun upsert(category: Category)

    @Insert
    suspend fun insertAll(items: List<Category>)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT uid FROM categories WHERE id = :id")
    suspend fun uidOf(id: Long): String?

    @Query("DELETE FROM categories")
    suspend fun clear()
}

@Dao
interface EntryDao {
    /** Live transactions (not in Recently deleted). */
    @Query("SELECT * FROM entries WHERE deletedAt IS NULL ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<Entry>>

    @Query("SELECT * FROM entries WHERE deletedAt IS NULL ORDER BY date DESC, id DESC")
    suspend fun getAll(): List<Entry>

    /** Recently deleted, most recently deleted first. */
    @Query("SELECT * FROM entries WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC, id DESC")
    fun observeDeleted(): Flow<List<Entry>>

    @Upsert
    suspend fun upsert(entry: Entry)

    @Insert
    suspend fun insertAll(items: List<Entry>)

    /** Every transaction, including Recently deleted. */
    @Query("SELECT * FROM entries ORDER BY id")
    suspend fun getEverything(): List<Entry>

    @Query("SELECT uid FROM entries WHERE id = :id")
    suspend fun uidOf(id: Long): String?

    @Query("UPDATE entries SET deletedAt = :at, updatedAt = :at WHERE id = :id")
    suspend fun moveToTrash(id: Long, at: Long)

    @Query("UPDATE entries SET deletedAt = NULL, updatedAt = :at WHERE id = :id")
    suspend fun restore(id: Long, at: Long)

    @Query("SELECT uid FROM entries WHERE deletedAt IS NOT NULL")
    suspend fun trashUids(): List<String>

    @Query("SELECT uid FROM entries WHERE deletedAt IS NOT NULL AND deletedAt < :cutoff")
    suspend fun trashUidsBefore(cutoff: Long): List<String>

    @Query("SELECT uid FROM entries WHERE accountId = :accountId OR toAccountId = :accountId")
    suspend fun uidsForAccount(accountId: Long): List<String>

    /** Permanent. */
    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM entries WHERE deletedAt IS NOT NULL AND deletedAt < :cutoff")
    suspend fun purgeDeletedBefore(cutoff: Long): Int

    @Query("DELETE FROM entries WHERE deletedAt IS NOT NULL")
    suspend fun emptyTrash()

    @Query("DELETE FROM entries WHERE accountId = :accountId OR toAccountId = :accountId")
    suspend fun deleteForAccount(accountId: Long)

    @Query("UPDATE entries SET categoryId = NULL, updatedAt = :at WHERE categoryId = :categoryId")
    suspend fun clearCategory(categoryId: Long, at: Long)

    @Query("DELETE FROM entries")
    suspend fun clear()
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY id")
    fun observeAll(): Flow<List<Budget>>

    @Query("SELECT * FROM budgets ORDER BY id")
    suspend fun getAll(): List<Budget>

    @Upsert
    suspend fun upsert(budget: Budget)

    @Insert
    suspend fun insertAll(items: List<Budget>)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM budgets WHERE categoryId = :categoryId")
    suspend fun deleteForCategory(categoryId: Long)

    @Query("SELECT uid FROM budgets WHERE id = :id")
    suspend fun uidOf(id: Long): String?

    @Query("SELECT uid FROM budgets WHERE categoryId = :categoryId")
    suspend fun uidsForCategory(categoryId: Long): List<String>

    @Query("DELETE FROM budgets")
    suspend fun clear()
}

@Dao
interface TombstoneDao {
    @Query("SELECT * FROM tombstones ORDER BY uid")
    suspend fun getAll(): List<Tombstone>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<Tombstone>)

    @Query("DELETE FROM tombstones WHERE uid = :uid")
    suspend fun delete(uid: String)

    @Query("DELETE FROM tombstones")
    suspend fun clear()
}

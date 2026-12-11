package com.hisab.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.hisab.app.data.DefaultData

/**
 * If you ever change an entity, bump [version] and add a Migration,
 * otherwise existing data on your phone can't be opened.
 */
@Database(
    entities = [Account::class, Category::class, Entry::class, Budget::class, Tombstone::class],
    version = 4,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accounts(): AccountDao
    abstract fun categories(): CategoryDao
    abstract fun entries(): EntryDao
    abstract fun budgets(): BudgetDao
    abstract fun tombstones(): TombstoneDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "hisab.db")
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        DefaultData.seed(db)
                    }
                })
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()

        /**
         * Version 2 adds unit billing (quantity × rate).
         * Existing transactions become quantity 1 at a rate equal to their amount, so nothing changes for them.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN quantity REAL NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE entries ADD COLUMN rate INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE entries SET rate = amount")
            }
        }

        /** Version 3 adds Recently deleted: a deletion time per transaction (null = not deleted). */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN deletedAt INTEGER")
            }
        }
    

        /**
         * Version 4 adds sync between phones: an id that's the same on every phone ([Uids]) and a
         * last-changed time for every record, plus a list of things deleted for good.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (table in listOf("accounts", "categories", "entries", "budgets")) {
                    db.execSQL("ALTER TABLE $table ADD COLUMN uid TEXT NOT NULL DEFAULT ''")
                    db.execSQL("ALTER TABLE $table ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                }
                db.execSQL("CREATE TABLE IF NOT EXISTS tombstones (uid TEXT NOT NULL, deletedAt INTEGER NOT NULL, PRIMARY KEY(uid))")

                fun fill(table: String, rows: List<Pair<Long, String>>) {
                    val taken = mutableSetOf<String>()
                    rows.forEach { (id, base) ->
                        db.execSQL("UPDATE $table SET uid = ? WHERE id = ?", arrayOf<Any>(Uids.unique(base, taken), id))
                    }
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_${table}_uid ON $table (uid)")
                }
                fun <T> rows(sql: String, read: (android.database.Cursor) -> T): List<T> =
                    db.query(sql).use { c -> buildList { while (c.moveToNext()) add(read(c)) } }

                val accountNames = rows("SELECT id, name FROM accounts ORDER BY id") { it.getLong(0) to it.getString(1) }
                fill("accounts", accountNames.map { (id, name) -> id to Uids.account(name) })
                val accountName = accountNames.toMap()

                fill("categories", rows("SELECT id, type, name FROM categories ORDER BY id") {
                    it.getLong(0) to Uids.category(EntryType.valueOf(it.getString(1)), it.getString(2))
                })
                val categoryUid = rows("SELECT id, uid FROM categories") { it.getLong(0) to it.getString(1) }.toMap()

                fill("entries", rows("SELECT id, type, amount, date, accountId, toAccountId, note FROM entries ORDER BY id") {
                    val to = if (it.isNull(5)) null else accountName[it.getLong(5)]
                    it.getLong(0) to Uids.legacyEntry(it.getString(1), it.getLong(2), it.getLong(3), accountName[it.getLong(4)], to, it.getString(6))
                })
                fill("budgets", rows("SELECT id, categoryId FROM budgets ORDER BY id") {
                    it.getLong(0) to Uids.budget(if (it.isNull(1)) null else categoryUid[it.getLong(1)])
                })
            }
        }
    }
}

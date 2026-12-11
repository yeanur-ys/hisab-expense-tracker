package com.hisab.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

enum class EntryType { EXPENSE, INCOME, TRANSFER }

val EntryType.label: String
    get() = when (this) {
        EntryType.EXPENSE -> "Expense"
        EntryType.INCOME -> "Income"
        EntryType.TRANSFER -> "Transfer"
    }

/** A place money lives: cash in hand, a bank account, a mobile wallet. */
@Serializable
@Entity(tableName = "accounts", indices = [Index(value = ["uid"], unique = true)])
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val icon: String = "wallet",
    val color: Int,
    /** Balance before the first recorded transaction, in minor units (paisa). */
    val openingBalance: Long = 0,
    val sortOrder: Int = 0,
    /** Same on every phone; see [Uids]. Filled in when saved. */
    @ColumnInfo(defaultValue = "") val uid: String = "",
    /** Last change (epoch millis), so sync knows which phone's edit is newer. */
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0,
)

@Serializable
@Entity(tableName = "categories", indices = [Index(value = ["uid"], unique = true)])
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** EXPENSE or INCOME. */
    val type: EntryType,
    val icon: String,
    val color: Int,
    val sortOrder: Int = 0,
    @ColumnInfo(defaultValue = "") val uid: String = "",
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0,
)

/**
 * One income, expense or transfer.
 * Amounts are always positive and stored in minor units (1 Taka = 100), so totals never drift.
 *
 * Unit billing: [amount] is the total and always equals [quantity] × [rate], rounded to the paisa.
 * A flat amount is simply quantity 1 at that rate.
 */
@Serializable
@Entity(
    tableName = "entries",
    indices = [
        Index("date"), Index("categoryId"), Index("accountId"), Index("toAccountId"),
        Index(value = ["uid"], unique = true),
    ],
)
data class Entry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: EntryType,
    /** Total in minor units: quantity × rate. Every total and balance in the app adds this up. */
    val amount: Long,
    /** Units of work: tons, hours, trips, shifts. 1 for a flat amount. */
    @ColumnInfo(defaultValue = "1")
    val quantity: Double = 1.0,
    /** Price per unit in minor units. 0 only in very old backups; see [normalized]. */
    @ColumnInfo(defaultValue = "0")
    val rate: Long = 0,
    val categoryId: Long? = null,
    val accountId: Long,
    /** Destination account, only for transfers. */
    val toAccountId: Long? = null,
    /** Epoch milliseconds. */
    val date: Long,
    val note: String = "",
    /**
     * When it was deleted (epoch millis), or null for a normal transaction.
     * Deleted transactions sit in Recently deleted and are removed for good after [TRASH_DAYS] days.
     */
    val deletedAt: Long? = null,
    @ColumnInfo(defaultValue = "") val uid: String = "",
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0,
) {
    /** True when this was entered as quantity × rate rather than a flat amount. */
    val isUnitBased: Boolean get() = quantity != 1.0

    /** Fills in quantity and rate for records saved before unit billing existed. */
    fun normalized(): Entry = if (rate <= 0L || quantity <= 0.0) copy(quantity = 1.0, rate = amount) else this
}

/** How long a deleted transaction can still be restored. */
const val TRASH_DAYS = 30

/** A monthly spending limit. categoryId == null means the overall monthly budget. */
@Serializable
@Entity(tableName = "budgets", indices = [Index(value = ["uid"], unique = true)])
data class Budget(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryId: Long? = null,
    val amount: Long,
    @ColumnInfo(defaultValue = "") val uid: String = "",
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0,
)

/**
 * Remembers that something was deleted for good, so the deletion reaches your other phones
 * instead of the other phone's copy bringing it back.
 */
@Entity(tableName = "tombstones")
data class Tombstone(
    @PrimaryKey val uid: String,
    val deletedAt: Long,
)

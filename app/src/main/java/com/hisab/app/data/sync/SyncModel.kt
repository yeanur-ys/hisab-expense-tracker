package com.hisab.app.data.sync

import com.hisab.app.data.db.EntryType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Anything sync merges: matched across phones by [uid], newest [updatedAt] wins. */
interface SyncRecord {
    val uid: String
    val updatedAt: Long
}

@Serializable
data class SyncAccount(
    override val uid: String,
    val name: String,
    val icon: String,
    val color: Int,
    val openingBalance: Long,
    val sortOrder: Int,
    override val updatedAt: Long,
) : SyncRecord

@Serializable
data class SyncCategory(
    override val uid: String,
    val name: String,
    val type: EntryType,
    val icon: String,
    val color: Int,
    val sortOrder: Int,
    override val updatedAt: Long,
) : SyncRecord

/** A transaction, pointing at accounts and categories by uid (not by this phone's numeric id). */
@Serializable
data class SyncEntry(
    override val uid: String,
    val type: EntryType,
    val amount: Long,
    val quantity: Double,
    val rate: Long,
    val category: String?,
    val account: String,
    val toAccount: String?,
    val date: Long,
    val note: String,
    val deletedAt: Long?,
    override val updatedAt: Long,
) : SyncRecord

@Serializable
data class SyncBudget(
    override val uid: String,
    val category: String?,
    val amount: Long,
    override val updatedAt: Long,
) : SyncRecord

@Serializable
data class SyncTombstone(val uid: String, val deletedAt: Long)

/** Everything one phone has, in a form every phone understands. Lists are sorted by uid. */
@Serializable
data class SyncState(
    val accounts: List<SyncAccount> = emptyList(),
    val categories: List<SyncCategory> = emptyList(),
    val entries: List<SyncEntry> = emptyList(),
    val budgets: List<SyncBudget> = emptyList(),
    val tombstones: List<SyncTombstone> = emptyList(),
) {
    fun sorted() = SyncState(
        accounts.sortedBy { it.uid },
        categories.sortedBy { it.uid },
        entries.sortedBy { it.uid },
        budgets.sortedBy { it.uid },
        tombstones.sortedBy { it.uid },
    )
}

/**
 * The shared file in Google Drive.
 * [generation] changes when someone restores a backup or erases everything: phones that see a
 * new generation replace their data with the file instead of merging, so old data doesn't come back.
 */
@Serializable
data class SyncFile(
    val format: Int = 1,
    val app: String = "Hisab",
    val generation: String,
    val savedAt: Long,
    val currency: String? = null,
    val state: SyncState,
)

object SyncJson {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(file: SyncFile): String = json.encodeToString(SyncFile.serializer(), file)

    fun decode(text: String): SyncFile = try {
        json.decodeFromString(SyncFile.serializer(), text)
    } catch (e: Exception) {
        throw IllegalStateException("The sync file in Google Drive is damaged. Delete hisab-sync.json from the \"Hisab Backup\" folder and sync again.")
    }
}

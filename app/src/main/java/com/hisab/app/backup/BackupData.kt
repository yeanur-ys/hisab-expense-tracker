package com.hisab.app.backup

import com.hisab.app.data.db.Account
import com.hisab.app.data.db.Budget
import com.hisab.app.data.db.Category
import com.hisab.app.data.db.Entry
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class BackupData(
    val format: Int = 2,
    val app: String = "Hisab",
    val exportedAt: Long = 0,
    val currency: String? = null,
    val accounts: List<Account>,
    val categories: List<Category>,
    val entries: List<Entry>,
    val budgets: List<Budget> = emptyList(),
)

object BackupJson {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun encode(data: BackupData): String = json.encodeToString(BackupData.serializer(), data)

    /** Throws IllegalArgumentException with a readable message when the file isn't a valid backup. */
    fun decode(text: String): BackupData {
        val data = try {
            json.decodeFromString(BackupData.serializer(), text)
        } catch (e: Exception) {
            throw IllegalArgumentException("This file isn't a Hisab backup.")
        }
        require(data.accounts.isNotEmpty()) { "This backup has no accounts in it." }
        val accountIds = data.accounts.map { it.id }.toSet()
        // Drop any transaction pointing at an account that isn't in the file.
        // Backups from before unit billing have no quantity/rate; normalized() fills them in.
        return data.copy(entries = data.entries.filter { it.accountId in accountIds }.map { it.normalized() })
    }
}

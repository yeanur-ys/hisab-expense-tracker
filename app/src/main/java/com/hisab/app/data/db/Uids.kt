package com.hisab.app.data.db

import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

/**
 * IDs that are the same on every phone, so sync can tell "the same thing" apart from "something new".
 * (The numeric ids Room hands out differ from phone to phone.)
 *
 * Accounts and categories are keyed by name, so "Cash" made on two phones is one account.
 * Budgets are keyed by their category. New transactions get a random id.
 */
object Uids {
    fun random(): String = UUID.randomUUID().toString()

    fun account(name: String): String = "a:" + key(name)

    fun category(type: EntryType, name: String): String = "c:" + type.name.lowercase(Locale.ROOT) + ":" + key(name)

    fun budget(categoryUid: String?): String = "b:" + (categoryUid ?: "all")

    /**
     * For transactions saved before sync existed: built from what the transaction is, so the
     * same transaction already on two phones (say, from a restored backup) is recognised as one.
     */
    fun legacyEntry(type: String, amount: Long, date: Long, account: String?, toAccount: String?, note: String): String {
        val text = listOf(type, amount, date, account.orEmpty(), toAccount.orEmpty(), note).joinToString("\u001F")
        val digest = MessageDigest.getInstance("SHA-1").digest(text.toByteArray())
        return "e:" + digest.take(16).joinToString("") { "%02x".format(it) }
    }

    /** [base], or [base]:2, :3… if it's already in [taken]. Adds the result to [taken]. */
    fun unique(base: String, taken: MutableSet<String>): String {
        var candidate = base
        var n = 2
        while (candidate in taken) candidate = "$base:${n++}"
        taken += candidate
        return candidate
    }

    private fun key(name: String) = name.trim().lowercase(Locale.ROOT)
}

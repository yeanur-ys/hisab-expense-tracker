package com.hisab.app.data.sync

/**
 * Combines two phones' data. The rules, applied per record:
 * - new on either phone → kept
 * - changed on both → the newer change wins
 * - deleted for good on either phone after its last change → stays deleted
 *
 * The result is the same whichever phone does the merge, so phones always end up identical.
 */
object SyncMerge {

    /** Tombstones older than this are forgotten; a phone offline for longer could bring a deleted item back. */
    const val TOMBSTONE_DAYS = 365L

    fun merge(local: SyncState, remote: SyncState, now: Long = System.currentTimeMillis()): SyncState {
        val tombstones = (local.tombstones + remote.tombstones)
            .groupBy { it.uid }
            .mapValues { (_, list) -> list.maxOf { it.deletedAt } }

        val merged = SyncState(
            accounts = lww(local.accounts, remote.accounts, tombstones),
            categories = lww(local.categories, remote.categories, tombstones),
            entries = lww(local.entries, remote.entries, tombstones),
            budgets = lww(local.budgets, remote.budgets, tombstones),
        )
        val alive = (merged.accounts + merged.categories + merged.entries + merged.budgets).map { it.uid }.toSet()
        val cutoff = now - TOMBSTONE_DAYS * 24 * 60 * 60 * 1000
        val keptTombstones = tombstones
            .filter { (uid, at) -> uid !in alive && at >= cutoff }
            .map { (uid, at) -> SyncTombstone(uid, at) }
        return consistent(merged.copy(tombstones = keptTombstones)).sorted()
    }

    /**
     * Repairs references that a merge can break, e.g. a transaction added on one phone to an
     * account deleted on the other: such transactions go (as deleting an account does), a deleted
     * category leaves its transactions uncategorized, and a budget without its category goes.
     */
    fun consistent(state: SyncState): SyncState {
        val accounts = state.accounts.map { it.uid }.toSet()
        val categories = state.categories.map { it.uid }.toSet()
        return state.copy(
            entries = state.entries
                .filter { it.account in accounts && (it.toAccount == null || it.toAccount in accounts) }
                .map { if (it.category != null && it.category !in categories) it.copy(category = null) else it },
            budgets = state.budgets.filter { it.category == null || it.category in categories },
        )
    }

    private fun <T : SyncRecord> lww(a: List<T>, b: List<T>, tombstones: Map<String, Long>): List<T> {
        val byUid = LinkedHashMap<String, T>()
        for (record in a + b) {
            val current = byUid[record.uid]
            byUid[record.uid] = if (current == null) record else newer(current, record)
        }
        return byUid.values.filter { r -> (tombstones[r.uid] ?: Long.MIN_VALUE) < r.updatedAt }
    }

    /** The later change; on an exact tie, a fixed choice so both phones pick the same one. */
    private fun <T : SyncRecord> newer(x: T, y: T): T = when {
        x.updatedAt != y.updatedAt -> if (x.updatedAt > y.updatedAt) x else y
        else -> if (x.toString() <= y.toString()) x else y
    }
}

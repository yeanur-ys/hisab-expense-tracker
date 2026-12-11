package com.hisab.app.backup.drive

import android.content.Context
import com.hisab.app.backup.BackupJson
import com.hisab.app.data.Repository
import com.hisab.app.data.db.Uids
import com.hisab.app.data.prefs.SettingsStore
import com.hisab.app.data.sync.SyncFile
import com.hisab.app.data.sync.SyncJson
import com.hisab.app.data.sync.SyncState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Sync between phones and backup, both in a "Hisab Backup" folder in the user's Google Drive.
 *
 * Sync: hisab-sync.json holds the shared data. Each phone downloads it, merges in its own changes
 * (see SyncMerge), updates itself and uploads the result. Phones signed in to the same Google
 * account therefore end up with the same data.
 *
 * Backup: the whole database, too.
 * One file per day (hisab-backup-2026-12-02.json, replaced on each sync that day);
 * the newest [KEEP] are kept so an accidental wipe can't overwrite every copy. Older ones go to
 * Drive's trash, which Google empties after 30 days.
 */
class DriveBackup(
    private val context: Context,
    private val repository: Repository,
    private val store: SettingsStore,
) {
    companion object {
        const val FOLDER = "Hisab Backup"
        const val KEEP = 30
        const val SYNC_FILE = "hisab-sync.json"

        /** When sync last changed this phone's data, so that change isn't mistaken for the user's and synced straight back. */
        @Volatile var lastApplied = 0L
            private set
    }

    private val syncLock = Mutex()

    /**
     * Exchanges changes with your other phones. Uses [token] when given (right after connecting).
     * Returns true if this phone's data changed.
     */
    suspend fun sync(token: String? = null): Result<Boolean> = io {
        syncLock.withLock {
            val client = DriveClient(token ?: DriveAuth.silentToken(context))
            val folder = folderId(client)
            val remoteFile = client.list(folder).firstOrNull { it.name == SYNC_FILE }
            val remote = remoteFile?.let { SyncJson.decode(client.download(it.id).decodeToString()) }
            val (known, force) = store.syncGeneration()

            var changed = false
            val generation: String
            val upload: SyncState?
            when {
                // First phone to sync, or this phone just restored/erased: its data is the truth.
                remote == null || force -> {
                    generation = known ?: Uids.random()
                    upload = repository.exportSync()
                }
                // Another phone restored a backup or erased everything: take its data as it is.
                known != null && remote.generation != known -> {
                    changed = repository.applySync(remote.state, replace = true).second
                    remote.currency?.let { store.setCurrency(it) }
                    generation = remote.generation
                    upload = null
                }
                else -> {
                    val (merged, localChanged) = repository.applySync(remote.state, replace = false)
                    changed = localChanged
                    generation = remote.generation
                    upload = merged.takeIf { it != remote.state }
                }
            }
            if (upload != null) {
                val file = SyncFile(
                    generation = generation,
                    savedAt = System.currentTimeMillis(),
                    currency = store.current().currency.code,
                    state = upload,
                )
                client.uploadJson(folder, SYNC_FILE, SyncJson.encode(file).toByteArray(), remoteFile?.id)
            }
            store.setSyncGeneration(generation)
            if (changed) lastApplied = System.currentTimeMillis()
            changed
        }
    }.also { result ->
        result.fold(
            onSuccess = { store.setDriveSynced(System.currentTimeMillis()) },
            onFailure = { store.setDriveResult(null, DriveAuth.explain(it)) },
        )
    }

    /** True if no backup has been made today yet. */
    suspend fun backupDue(): Boolean {
        val last = store.current().drive.lastBackup
        return last <= 0 || Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault()).toLocalDate() != LocalDate.now()
    }

    /** The account's email, for the connect flow. */
    suspend fun email(token: String): Result<String> = io {
        DriveClient(token).email() ?: error("Google didn't share the account's email")
    }

    /** Uploads today's backup. Uses [token] when given (right after connecting), otherwise gets one silently. */
    suspend fun backup(token: String? = null): Result<DriveFile> = io {
        val client = DriveClient(token ?: DriveAuth.silentToken(context))
        val folder = folderId(client)
        val data = repository.snapshot().copy(
            exportedAt = System.currentTimeMillis(),
            currency = store.current().currency.code,
        )
        val name = "hisab-backup-${LocalDate.now()}.json"
        val existing = client.list(folder).firstOrNull { it.name == name }
        val file = client.uploadJson(folder, name, BackupJson.encode(data).toByteArray(), existing?.id)
        client.list(folder).filter { it.name.startsWith("hisab-backup-") }.drop(KEEP).forEach { client.trash(it.id) }
        file
    }.also { result ->
        result.fold(
            onSuccess = { store.setDriveResult(System.currentTimeMillis(), null) },
            onFailure = { store.setDriveResult(null, DriveAuth.explain(it)) },
        )
    }

    /** Backups in Drive, newest first. */
    suspend fun list(): Result<List<DriveFile>> = io {
        val client = DriveClient(DriveAuth.silentToken(context))
        client.list(folderId(client)).filter { it.name.endsWith(".json") }
    }

    /** Replaces everything on the phone with [file]. Returns the number of transactions restored. */
    suspend fun restore(file: DriveFile): Result<Int> = io {
        val client = DriveClient(DriveAuth.silentToken(context))
        val data = BackupJson.decode(client.download(file.id).decodeToString())
        repository.replaceAll(data)
        data.currency?.let { store.setCurrency(it) }
        store.markSyncReset()
        data.entries.size
    }

    private suspend fun folderId(client: DriveClient): String {
        store.driveFolderId()?.let { if (client.isUsable(it)) return it }
        val id = client.findFolder(FOLDER) ?: client.createFolder(FOLDER)
        store.setDriveFolderId(id)
        return id
    }

    private suspend fun <T> io(block: suspend () -> T): Result<T> =
        withContext(Dispatchers.IO) { runCatching { block() } }
}

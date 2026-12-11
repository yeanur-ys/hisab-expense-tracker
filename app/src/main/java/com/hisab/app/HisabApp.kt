package com.hisab.app

import android.app.Application
import android.content.Context
import com.hisab.app.backup.drive.DriveBackup
import com.hisab.app.backup.drive.DriveSync
import com.hisab.app.data.Repository
import com.hisab.app.data.db.AppDatabase
import com.hisab.app.data.prefs.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class HisabApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Deleted transactions are kept 30 days, then removed for good.
        appScope.launch { container.repository.purgeOldDeleted() }
        watchForDriveBackup()
    }

    /** Keeps automatic Google Drive sync in step with the settings and with data changes. */
    private fun watchForDriveBackup() {
        val settings = container.settings.settings
        val enabled = settings.map { it.drive.email != null && it.drive.autoBackup }.distinctUntilChanged()

        appScope.launch {
            enabled.collect { DriveSync.schedule(this@HisabApp, it) }
        }
        appScope.launch {
            val repo = container.repository
            combine(repo.entries, repo.accounts, repo.categories, repo.budgets, repo.deletedEntries) { e, a, c, b, d -> listOf(e, a, c, b, d) }
                .distinctUntilChanged()
                .drop(1) // the first value is what was already there at launch
                .collect {
                    // Skip changes that sync itself just made; only the user's own changes need sending.
                    val fromSync = System.currentTimeMillis() - DriveBackup.lastApplied < 3_000
                    if (!fromSync && container.settings.current().drive.let { d -> d.email != null && d.autoBackup }) {
                        DriveSync.soon(this@HisabApp)
                    }
                }
        }
    }
}

/** Creates the app's long-lived objects once. */
class AppContainer(context: Context) {
    val database: AppDatabase = AppDatabase.build(context)
    val repository = Repository(database)
    val settings = SettingsStore(context)
    val driveBackup = DriveBackup(context, repository, settings)
}

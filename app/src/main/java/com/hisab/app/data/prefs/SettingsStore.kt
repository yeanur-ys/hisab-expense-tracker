package com.hisab.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hisab.app.domain.Currencies
import com.hisab.app.domain.Currency
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek

enum class ThemeMode(val label: String) { SYSTEM("System default"), LIGHT("Light"), DARK("Dark") }

/** Google Drive backup state. [email] is null when no Google account is connected. */
data class DriveSettings(
    val email: String? = null,
    val autoBackup: Boolean = true,
    /** Epoch millis of the last successful backup, 0 if none. */
    val lastBackup: Long = 0,
    /** Why the last automatic sync or backup failed, shown in Settings; null when it worked. */
    val problem: String? = null,
    /** Epoch millis of the last successful sync with your other phones, 0 if none. */
    val lastSync: Long = 0,
)

data class Settings(
    val currency: Currency = Currencies.default,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val accent: Int = 0,
    val weekStart: DayOfWeek = DayOfWeek.SATURDAY,
    val drive: DriveSettings = DriveSettings(),
)

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsStore(private val context: Context) {

    private object Keys {
        val currency = stringPreferencesKey("currency")
        val theme = stringPreferencesKey("theme")
        val accent = intPreferencesKey("accent")
        val weekStart = intPreferencesKey("week_start")
        val driveEmail = stringPreferencesKey("drive_email")
        val driveAuto = booleanPreferencesKey("drive_auto")
        val driveLast = longPreferencesKey("drive_last")
        val driveProblem = stringPreferencesKey("drive_problem")
        val driveFolder = stringPreferencesKey("drive_folder")
        val driveLastSync = longPreferencesKey("drive_last_sync")
        val syncGeneration = stringPreferencesKey("sync_generation")
        val syncForce = booleanPreferencesKey("sync_force")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { p ->
        Settings(
            currency = Currencies.byCode(p[Keys.currency]),
            theme = ThemeMode.entries.firstOrNull { it.name == p[Keys.theme] } ?: ThemeMode.SYSTEM,
            accent = p[Keys.accent] ?: 0,
            weekStart = DayOfWeek.of((p[Keys.weekStart] ?: DayOfWeek.SATURDAY.value).coerceIn(1, 7)),
            drive = DriveSettings(
                email = p[Keys.driveEmail],
                autoBackup = p[Keys.driveAuto] ?: true,
                lastBackup = p[Keys.driveLast] ?: 0L,
                problem = p[Keys.driveProblem],
                lastSync = p[Keys.driveLastSync] ?: 0L,
            ),
        )
    }

    suspend fun current(): Settings = settings.first()

    suspend fun setCurrency(code: String) {
        context.dataStore.edit { it[Keys.currency] = code }
    }

    suspend fun setTheme(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.theme] = mode.name }
    }

    suspend fun setAccent(index: Int) {
        context.dataStore.edit { it[Keys.accent] = index }
    }

    suspend fun setWeekStart(day: DayOfWeek) {
        context.dataStore.edit { it[Keys.weekStart] = day.value }
    }

    /** Connects (email) or disconnects (null) the Google account used for Drive backup. */
    suspend fun setDriveAccount(email: String?) {
        context.dataStore.edit {
            if (email == null) {
                it.remove(Keys.driveEmail)
                it.remove(Keys.driveFolder)
                it.remove(Keys.driveProblem)
                // Reconnecting later merges with Drive instead of assuming either side is current.
                it.remove(Keys.syncGeneration)
                it.remove(Keys.syncForce)
            } else {
                it[Keys.driveEmail] = email
                it.remove(Keys.driveProblem)
            }
        }
    }

    suspend fun setDriveAutoBackup(enabled: Boolean) {
        context.dataStore.edit { it[Keys.driveAuto] = enabled }
    }

    /** Records a backup attempt: [lastBackup] on success, [problem] on failure. */
    suspend fun setDriveResult(lastBackup: Long?, problem: String?) {
        context.dataStore.edit {
            if (lastBackup != null) it[Keys.driveLast] = lastBackup
            if (problem == null) it.remove(Keys.driveProblem) else it[Keys.driveProblem] = problem
        }
    }

    suspend fun driveFolderId(): String? = context.dataStore.data.first()[Keys.driveFolder]

    suspend fun setDriveFolderId(id: String) {
        context.dataStore.edit { it[Keys.driveFolder] = id }
    }

    suspend fun setDriveSynced(at: Long) {
        context.dataStore.edit {
            it[Keys.driveLastSync] = at
            it.remove(Keys.driveProblem)
        }
    }

    /** The sync file generation this phone last matched, and whether it must overwrite Drive's copy. */
    suspend fun syncGeneration(): Pair<String?, Boolean> =
        context.dataStore.data.first().let { it[Keys.syncGeneration] to (it[Keys.syncForce] ?: false) }

    suspend fun setSyncGeneration(generation: String) {
        context.dataStore.edit {
            it[Keys.syncGeneration] = generation
            it.remove(Keys.syncForce)
        }
    }

    /**
     * After a restore or "Erase all data": this phone's data becomes the truth for every phone.
     * Only while connected; a phone that isn't connected merges when it connects.
     */
    suspend fun markSyncReset() {
        context.dataStore.edit {
            if (it[Keys.driveEmail] != null) {
                it[Keys.syncGeneration] = java.util.UUID.randomUUID().toString()
                it[Keys.syncForce] = true
            }
        }
    }
}

package com.hisab.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hisab.app.backup.BackupJson
import com.hisab.app.backup.CsvExporter
import com.hisab.app.backup.ExcelExporter
import com.hisab.app.backup.PdfExporter
import com.hisab.app.backup.drive.DriveFile
import com.hisab.app.data.db.Account
import com.hisab.app.data.db.Budget
import com.hisab.app.data.db.Category
import com.hisab.app.data.db.Entry
import com.hisab.app.data.prefs.Settings
import com.hisab.app.data.prefs.ThemeMode
import com.hisab.app.domain.Currencies
import com.hisab.app.domain.LedgerReport
import com.hisab.app.domain.LedgerScope
import com.hisab.app.domain.Ledgers
import com.hisab.app.domain.RangeFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.io.OutputStream
import java.time.DayOfWeek
import java.time.YearMonth

/** File types a report can be saved or shared as. */
enum class ExportFormat(val label: String, val mime: String, val extension: String) {
    PDF("PDF", "application/pdf", "pdf"),
    XLSX("Excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx"),
    CSV("CSV", "text/csv", "csv"),
}

/** Holds the app's data for every screen and performs all changes to it. */
class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val container = (app as HisabApp).container
    private val repo = container.repository
    private val store = container.settings

    val settings: StateFlow<Settings?> =
        store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val accounts: StateFlow<List<Account>> =
        repo.accounts.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val categories: StateFlow<List<Category>> =
        repo.categories.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val entries: StateFlow<List<Entry>> =
        repo.entries.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val budgets: StateFlow<List<Budget>> =
        repo.budgets.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val accountMap: StateFlow<Map<Long, Account>> =
        repo.accounts.map { list -> list.associateBy { it.id } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val categoryMap: StateFlow<Map<Long, Category>> =
        repo.categories.map { list -> list.associateBy { it.id } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Date range on Home. Drill-down screens start from it. */
    private val _homeRange = MutableStateFlow(RangeFilter())
    val homeRange: StateFlow<RangeFilter> = _homeRange.asStateFlow()
    fun setHomeRange(value: RangeFilter) {
        _homeRange.value = value
    }

    /** Date range on Reports, kept separately so comparing periods doesn't change Home. */
    private val _reportsRange = MutableStateFlow(RangeFilter())
    val reportsRange: StateFlow<RangeFilter> = _reportsRange.asStateFlow()
    fun setReportsRange(value: RangeFilter) {
        _reportsRange.value = value
    }

    /** The month shown on Calendar and Budgets. */
    private val _month = MutableStateFlow(YearMonth.now())
    val month: StateFlow<YearMonth> = _month.asStateFlow()
    fun setMonth(value: YearMonth) {
        _month.value = value
    }

    // Transactions
    fun saveEntry(entry: Entry) = act { repo.saveEntry(entry) }
    /** Moves to Recently deleted; restorable for 30 days. */
    fun deleteEntry(entry: Entry) = act { repo.deleteEntry(entry.id) }

    val deletedEntries: StateFlow<List<Entry>> =
        repo.deletedEntries.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun restoreEntry(entry: Entry) = act { repo.restoreEntry(entry.id) }
    fun deleteEntryForever(entry: Entry) = act { repo.deleteEntryForever(entry.id) }
    fun emptyTrash() = act { repo.emptyTrash() }

    // Accounts, categories, budgets
    fun saveAccount(account: Account) = act { repo.saveAccount(account) }
    fun deleteAccount(id: Long) = act { repo.deleteAccount(id) }
    fun saveCategory(category: Category) = act { repo.saveCategory(category) }
    fun deleteCategory(id: Long) = act { repo.deleteCategory(id) }
    fun saveBudget(budget: Budget) = act { repo.saveBudget(budget) }
    fun deleteBudget(id: Long) = act { repo.deleteBudget(id) }

    // Settings
    fun setCurrency(code: String) = act { store.setCurrency(code) }
    fun setTheme(mode: ThemeMode) = act { store.setTheme(mode) }
    fun setAccent(index: Int) = act { store.setAccent(index) }
    fun setWeekStart(day: DayOfWeek) = act { store.setWeekStart(day) }
    fun eraseAll() = act {
        repo.resetToDefaults()
        store.markSyncReset()
    }

    // Google Drive sync and backup
    private val drive = container.driveBackup

    /**
     * Finishes connecting after the user approved access: remembers the account, merges this
     * phone's data with any other phone already syncing, and makes the first backup.
     */
    suspend fun connectDrive(token: String): Result<String> {
        val email = drive.email(token).getOrElse { return Result.failure(it) }
        store.setDriveAccount(email)
        store.setDriveAutoBackup(true)
        drive.sync(token).getOrElse { return Result.failure(it) }
        return drive.backup(token).map { email }
    }

    /** Returns true if anything arrived from your other phones. */
    suspend fun syncNow(): Result<Boolean> = drive.sync()

    suspend fun backupToDrive(): Result<DriveFile> = drive.backup()
    suspend fun listDriveBackups(): Result<List<DriveFile>> = drive.list()
    suspend fun restoreFromDrive(file: DriveFile): Result<Int> = drive.restore(file)
    fun setDriveAutoBackup(enabled: Boolean) = act { store.setDriveAutoBackup(enabled) }

    /** Stops backing up. Files already in Drive stay there. */
    fun disconnectDrive() = act { store.setDriveAccount(null) }

    // Files. Each returns the number of transactions written or read.
    suspend fun writeBackup(uri: Uri): Result<Int> = io {
        val data = repo.snapshot().copy(
            exportedAt = System.currentTimeMillis(),
            currency = settings.value?.currency?.code,
        )
        resolver().openOutputStream(uri)!!.use { it.write(BackupJson.encode(data).toByteArray()) }
        data.entries.size
    }

    suspend fun restoreBackup(uri: Uri): Result<Int> = io {
        val text = resolver().openInputStream(uri)!!.use { it.readBytes().decodeToString() }
        val data = BackupJson.decode(text)
        repo.replaceAll(data)
        data.currency?.let { store.setCurrency(it) }
        store.markSyncReset()
        data.entries.size
    }

    /**
     * The statement every export is made from: previous balance, each transaction with a running
     * balance, and totals, for [scope] within [filter]'s range.
     */
    fun buildLedger(filter: RangeFilter, scope: LedgerScope = LedgerScope.All()): LedgerReport = Ledgers.build(
        scope = scope,
        filter = filter,
        weekStart = settings.value?.weekStart ?: DayOfWeek.SATURDAY,
        allEntries = entries.value,
        accounts = accounts.value,
        categories = categoryMap.value,
    )

    fun exportFileName(format: ExportFormat, filter: RangeFilter, scope: LedgerScope = LedgerScope.All()): String =
        Ledgers.fileName(buildLedger(filter, scope)) + "." + format.extension

    /** Saves the statement to a file the user picked. Returns the number of transactions in it. */
    suspend fun exportReport(uri: Uri, format: ExportFormat, filter: RangeFilter, scope: LedgerScope = LedgerScope.All()): Result<Int> = io {
        val report = buildLedger(filter, scope)
        resolver().openOutputStream(uri)!!.use { writeReport(it, format, report) }
        report.rows.size
    }

    /** Writes the statement into the app's cache and returns a link other apps can read, for the share sheet. */
    suspend fun prepareShare(format: ExportFormat, filter: RangeFilter, scope: LedgerScope = LedgerScope.All()): Result<Uri> = io {
        val app = getApplication<HisabApp>()
        val report = buildLedger(filter, scope)
        val dir = File(app.cacheDir, "exports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, Ledgers.fileName(report) + "." + format.extension)
        file.outputStream().use { writeReport(it, format, report) }
        FileProvider.getUriForFile(app, "${app.packageName}.files", file)
    }

    private fun writeReport(out: OutputStream, format: ExportFormat, report: LedgerReport) {
        val currency = settings.value?.currency ?: Currencies.default
        val categories = categoryMap.value
        val accounts = accountMap.value
        when (format) {
            ExportFormat.PDF -> PdfExporter.write(out, report, categories, accounts, currency, reportIcon())
            ExportFormat.XLSX -> ExcelExporter.write(out, report, categories, accounts, currency)
            ExportFormat.CSV -> out.write(CsvExporter.build(report, categories, accounts, currency).toByteArray())
        }
    }

    /** The app icon for the report's top-left corner. */
    private fun reportIcon(): Drawable? =
        ContextCompat.getDrawable(getApplication(), R.mipmap.ic_launcher)

    private fun resolver() = getApplication<HisabApp>().contentResolver

    private fun act(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private suspend fun <T> io(block: suspend () -> T): Result<T> =
        withContext(Dispatchers.IO) { runCatching { block() } }
}

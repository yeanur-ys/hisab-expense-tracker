package com.hisab.app.ui.screens

import android.app.Activity
import android.net.Uri
import androidx.activity.result.IntentSenderRequest
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalContext
import com.hisab.app.backup.drive.DriveAuth
import com.hisab.app.backup.drive.DriveBackup
import com.hisab.app.backup.drive.DriveFile
import com.hisab.app.backup.drive.NeedsSignIn
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AddToDrive
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.hisab.app.AppViewModel
import com.hisab.app.BuildConfig
import com.hisab.app.ExportFormat
import com.hisab.app.data.prefs.ThemeMode
import com.hisab.app.domain.Currencies
import com.hisab.app.domain.Formats
import com.hisab.app.domain.Period
import com.hisab.app.ui.components.*
import com.hisab.app.ui.theme.Accents
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale


@Composable
fun SettingsScreen(vm: AppViewModel, nav: NavController) {
    val settings = LocalSettings.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val dark = androidx.compose.foundation.isSystemInDarkTheme()

    var dialog by remember { mutableStateOf<String?>(null) }
    var exportKind by remember { mutableStateOf<ExportFormat?>(null) }
    var exportPeriod by remember { mutableStateOf(Period.THIS_MONTH) }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }

    // Google Drive
    val context = LocalContext.current
    var driveBusy by remember { mutableStateOf<String?>(null) }
    var driveBackups by remember { mutableStateOf<List<DriveFile>?>(null) }
    var pendingDriveRestore by remember { mutableStateOf<DriveFile?>(null) }
    // Non-null shows the sign-in setup dialog; empty means opened from the row, with no error to report.
    var setupReason by remember { mutableStateOf<String?>(null) }

    fun report(result: Result<Int>, success: (Int) -> String) {
        scope.launch {
            snackbar.showSnackbar(
                result.fold(
                    onSuccess = success,
                    onFailure = { it.message ?: "Something went wrong" },
                ),
            )
        }
    }

    val today = LocalDate.now().format(Formats.fileStamp)

    fun finishConnect(token: String) {
        scope.launch {
            driveBusy = "Connecting…"
            val result = vm.connectDrive(token)
            driveBusy = null
            snackbar.showSnackbar(
                result.fold(
                    onSuccess = { "Connected to $it. Synced and backed up." },
                    onFailure = { DriveAuth.explain(it) },
                ),
            )
        }
    }

    // Google's account picker and permission screen.
    val googleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            runCatching { DriveAuth.tokenFromIntent(context, res.data) }
                .onSuccess { finishConnect(it) }
                .onFailure { e -> setupReason = DriveAuth.explain(e) }
        } else {
            // Google closes this screen the same way whether you backed out or it refused the app,
            // so say what usually causes it instead of just "cancelled".
            setupReason = DriveAuth.failureFromIntent(context, res.data)?.let(DriveAuth::explain)
                ?: "Google sign-in closed without giving access. If you picked an account and it closed by itself, " +
                "Google doesn't recognise this app yet."
        }
    }

    fun connectGoogle() {
        scope.launch {
            driveBusy = "Opening Google sign-in…"
            val result = runCatching { DriveAuth.authorize(context) }
            driveBusy = null
            result.fold(
                onSuccess = { r ->
                    val pending = r.pendingIntent
                    val token = r.accessToken
                    when {
                        r.hasResolution() && pending != null ->
                            googleLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                        token != null -> finishConnect(token)
                        else -> snackbar.showSnackbar("Google didn't grant access")
                    }
                },
                onFailure = { snackbar.showSnackbar(DriveAuth.explain(it)) },
            )
        }
    }

    fun backupNow() {
        scope.launch {
            driveBusy = "Backing up…"
            val result = vm.backupToDrive()
            driveBusy = null
            result.fold(
                onSuccess = { snackbar.showSnackbar("Backed up to Google Drive") },
                onFailure = { e -> if (e is NeedsSignIn) connectGoogle() else snackbar.showSnackbar(DriveAuth.explain(e)) },
            )
        }
    }

    fun syncNow() {
        scope.launch {
            driveBusy = "Syncing…"
            val result = vm.syncNow()
            driveBusy = null
            result.fold(
                onSuccess = { got -> snackbar.showSnackbar(if (got) "Synced. Changes from your other phone are in." else "Synced. Everything is up to date.") },
                onFailure = { e -> if (e is NeedsSignIn) connectGoogle() else snackbar.showSnackbar(DriveAuth.explain(e)) },
            )
        }
    }

    fun openDriveBackups() {
        scope.launch {
            driveBusy = "Loading backups…"
            val result = vm.listDriveBackups()
            driveBusy = null
            result.fold(
                onSuccess = { list ->
                    if (list.isEmpty()) snackbar.showSnackbar("No backups in Google Drive yet") else driveBackups = list
                },
                onFailure = { e -> if (e is NeedsSignIn) connectGoogle() else snackbar.showSnackbar(DriveAuth.explain(e)) },
            )
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch { report(vm.writeBackup(uri)) { "Backup saved ($it transactions)" } }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingRestore = uri
    }
    fun exportTo(format: ExportFormat) = { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                report(vm.exportReport(uri, format, exportPeriod.toFilter())) { "Exported $it transactions to ${format.label}" }
            }
        }
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.CSV.mime), exportTo(ExportFormat.CSV))
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.PDF.mime), exportTo(ExportFormat.PDF))
    val excelLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.XLSX.mime), exportTo(ExportFormat.XLSX))

    AppScaffold(
        title = "Settings",
        onBack = { nav.popBackStack() },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
        ) {
            SectionLabel("General")
            SectionCard {
                MenuRow(Icons.Rounded.Paid, "Currency", trailing = "${settings.currency.code} ${settings.currency.symbol.trim()}") {
                    dialog = "currency"
                }
                MenuDivider()
                MenuRow(
                    Icons.Rounded.CalendarMonth,
                    "First day of week",
                    "Used by weekly ranges and the calendar",
                    trailing = settings.weekStart.getDisplayName(DateTextStyle.FULL, Locale.getDefault()),
                ) { dialog = "week" }
            }

            SectionLabel("Appearance")
            SectionCard {
                MenuRow(Icons.Rounded.DarkMode, "Theme", trailing = settings.theme.label) { dialog = "theme" }
                MenuDivider()
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row {
                        IconBadge(Icons.Rounded.Palette, MaterialTheme.colorScheme.primary, 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Accent color", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                Accents.getOrElse(settings.accent) { Accents.first() }.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    val swatches = Accents.map { (if (dark && settings.theme != ThemeMode.LIGHT || settings.theme == ThemeMode.DARK) it.dark else it.light).toArgb() }
                    ColorPicker(
                        selected = swatches.getOrElse(settings.accent) { swatches.first() },
                        onSelect = { c -> vm.setAccent(swatches.indexOf(c).coerceAtLeast(0)) },
                        colors = swatches,
                    )
                }
            }

            SectionLabel("Google Drive sync & backup")
            SectionCard {
                val drive = settings.drive
                if (drive.email == null) {
                    MenuRow(
                        Icons.Rounded.AddToDrive,
                        "Connect Google account",
                        driveBusy ?: "Sync your phones and back up to Google Drive",
                    ) { if (driveBusy == null) connectGoogle() }
                    MenuDivider()
                    MenuRow(
                        Icons.Rounded.Info,
                        "Sign-in setup",
                        "Package name and SHA-1 to register in Google Cloud",
                    ) { setupReason = "" }
                } else {
                    MenuRow(
                        Icons.Rounded.AccountCircle,
                        drive.email,
                        "Sign in with this account on your other phone to share data",
                        trailing = "Disconnect",
                        showChevron = false,
                    ) { dialog = "disconnect" }
                    MenuDivider()
                    SwitchRow(
                        Icons.Rounded.CloudSync,
                        "Auto sync",
                        "Within a minute of a change, when the app opens and every 15 minutes. Backs up daily.",
                        checked = drive.autoBackup,
                        onChange = vm::setDriveAutoBackup,
                    )
                    MenuDivider()
                    MenuRow(
                        Icons.Rounded.Sync,
                        "Sync now",
                        driveBusy ?: drive.problem ?: lastSyncText(drive.lastSync),
                    ) { if (driveBusy == null) syncNow() }
                    MenuDivider()
                    MenuRow(
                        Icons.Rounded.CloudUpload,
                        "Back up now",
                        lastBackupText(drive.lastBackup),
                    ) { if (driveBusy == null) backupNow() }
                    MenuDivider()
                    MenuRow(Icons.Rounded.CloudDownload, "Restore from Google Drive", "Pick one of the last ${DriveBackup.KEEP} daily backups") {
                        if (driveBusy == null) openDriveBackups()
                    }
                }
            }

            SectionLabel("Backup file")
            SectionCard {
                MenuRow(Icons.Rounded.Backup, "Back up data", "Save everything to a file you choose") {
                    backupLauncher.launch("hisab-backup-$today.json")
                }
                MenuDivider()
                MenuRow(Icons.Rounded.Restore, "Restore from backup", "Replace current data with a backup file") {
                    restoreLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
                }
            }

            SectionLabel("Export")
            SectionCard {
                MenuRow(Icons.Rounded.PictureAsPdf, "Export to PDF", "Statement with running balance and totals") {
                    exportKind = ExportFormat.PDF
                }
                MenuDivider()
                MenuRow(Icons.Rounded.TableChart, "Export to Excel", "The same statement as an .xlsx sheet") {
                    exportKind = ExportFormat.XLSX
                }
                MenuDivider()
                MenuRow(Icons.Rounded.Description, "Export to CSV", "The same statement as plain text") {
                    exportKind = ExportFormat.CSV
                }
            }

            SectionLabel("Data")
            SectionCard {
                MenuRow(Icons.Rounded.DeleteForever, "Erase all data", "Delete every transaction and start fresh", showChevron = false) {
                    dialog = "erase"
                }
            }

            SectionLabel("About")
            SectionCard {
                MenuRow(Icons.Rounded.Info, "Version", trailing = BuildConfig.VERSION_NAME, showChevron = false) {}
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Your data stays on this phone unless you connect Google Drive. Keep a backup, especially before changing phones.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    when (dialog) {
        "currency" -> ChoiceDialog(
            title = "Currency",
            options = Currencies.all,
            selected = settings.currency,
            optionLabel = { "${it.symbol.trim()}  ${it.name} (${it.code})" },
            onSelect = { vm.setCurrency(it.code) },
            onDismiss = { dialog = null },
        )
        "week" -> ChoiceDialog(
            title = "First day of week",
            // Saturday first, as the week is usually counted in Bangladesh, then round the week to Friday.
            options = (0L until 7L).map { DayOfWeek.SATURDAY.plus(it) },
            selected = settings.weekStart,
            optionLabel = { it.getDisplayName(DateTextStyle.FULL, Locale.getDefault()) },
            onSelect = { vm.setWeekStart(it) },
            onDismiss = { dialog = null },
        )
        "theme" -> ChoiceDialog(
            title = "Theme",
            options = ThemeMode.entries.toList(),
            selected = settings.theme,
            optionLabel = { it.label },
            onSelect = { vm.setTheme(it) },
            onDismiss = { dialog = null },
        )
        "disconnect" -> ConfirmDialog(
            title = "Disconnect Google account?",
            message = "Sync and automatic backup stop on this phone. Your data here and in Google Drive stays, " +
                "and you can connect again any time.",
            confirmLabel = "Disconnect",
            onConfirm = { vm.disconnectDrive() },
            onDismiss = { dialog = null },
        )
        "erase" -> ConfirmDialog(
            title = "Erase all data?",
            message = "Every transaction, budget, account and custom category will be deleted. " +
                "Make a backup first if you might want it back." + (if (settings.drive.email != null) " Your other synced phones will change too." else ""),
            confirmLabel = "Erase",
            onConfirm = {
                vm.eraseAll()
                scope.launch { snackbar.showSnackbar("All data erased") }
            },
            onDismiss = { dialog = null },
        )
    }

    exportKind?.let { kind ->
        ChoiceDialog(
            title = "Export to ${kind.label}",
            options = Period.entries.toList(),
            selected = exportPeriod,
            optionLabel = { it.label },
            onSelect = { p ->
                exportPeriod = p
                val name = vm.exportFileName(kind, p.toFilter())
                when (kind) {
                    ExportFormat.CSV -> csvLauncher.launch(name)
                    ExportFormat.PDF -> pdfLauncher.launch(name)
                    ExportFormat.XLSX -> excelLauncher.launch(name)
                }
            },
            onDismiss = { exportKind = null },
        )
    }

    pendingRestore?.let { uri ->
        ConfirmDialog(
            title = "Restore this backup?",
            message = "Everything currently in the app will be replaced by the contents of the backup file." + (if (settings.drive.email != null) " Your other synced phones will change too." else ""),
            confirmLabel = "Restore",
            onConfirm = { scope.launch { report(vm.restoreBackup(uri)) { "Restored $it transactions" } } },
            onDismiss = { pendingRestore = null },
        )
    }

    driveBackups?.let { list ->
        AlertDialog(
            onDismissRequest = { driveBackups = null },
            title = { Text("Restore from Google Drive") },
            text = {
                androidx.compose.foundation.lazy.LazyColumn {
                    items(list.size) { i ->
                        val file = list[i]
                        ListItem(
                            headlineContent = { Text(driveFileTime(file)) },
                            supportingContent = { Text(if (i == 0) "Latest backup · ${sizeText(file.size)}" else sizeText(file.size)) },
                            leadingContent = { Icon(Icons.Rounded.CloudDownload, contentDescription = null) },
                            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                            modifier = Modifier.clickable {
                                driveBackups = null
                                pendingDriveRestore = file
                            },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { driveBackups = null }) { Text("Close") } },
        )
    }

    setupReason?.let { reason ->
        val sha1 = remember { DriveAuth.signingSha1(context) }
        val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
        AlertDialog(
            onDismissRequest = { setupReason = null },
            title = { Text("Google sign-in") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (reason.isNotEmpty()) Text(reason, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Google only gives Drive access to apps registered in your Google Cloud project. In console.cloud.google.com check that:",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "1. Google Drive API is enabled\n" +
                            "2. OAuth consent screen: your Gmail is added under Test users\n" +
                            "3. Credentials: an Android OAuth client with exactly these values",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    SetupValue("Package name", context.packageName)
                    SetupValue("SHA-1", sha1)
                    Text(
                        "After saving, wait about 5 minutes before trying again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { setupReason = null; connectGoogle() }) { Text("Try again") }
            },
            dismissButton = {
                TextButton(onClick = {
                    clipboard.setText(androidx.compose.ui.text.AnnotatedString("Package name: ${context.packageName}\nSHA-1: $sha1"))
                    scope.launch { snackbar.showSnackbar("Copied") }
                }) { Text("Copy") }
            },
        )
    }

    pendingDriveRestore?.let { file ->
        ConfirmDialog(
            title = "Restore this backup?",
            message = "Everything currently in the app will be replaced by the backup from ${driveFileTime(file)}." + (if (settings.drive.email != null) " Your other synced phones will change too." else ""),
            confirmLabel = "Restore",
            onConfirm = {
                scope.launch {
                    driveBusy = "Restoring…"
                    val result = vm.restoreFromDrive(file)
                    driveBusy = null
                    snackbar.showSnackbar(
                        result.fold(onSuccess = { "Restored $it transactions" }, onFailure = { DriveAuth.explain(it) }),
                    )
                }
            },
            onDismiss = { pendingDriveRestore = null },
        )
    }
}

private val driveTime = DateTimeFormatter.ofPattern("EEE, d MMM yyyy, h:mm a")

private fun driveFileTime(file: DriveFile): String =
    file.modified.atZone(ZoneId.systemDefault()).format(driveTime)

private fun lastSyncText(millis: Long): String =
    if (millis <= 0) "Not synced yet"
    else "Last synced: " + Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(driveTime)

private fun lastBackupText(millis: Long): String =
    if (millis <= 0) "Not backed up yet"
    else "Last backup: " + Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(driveTime)

private fun sizeText(bytes: Long): String = when {
    bytes >= 1_048_576 -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes bytes"
}

/** Settings row with an on/off switch. */
@Composable
private fun SwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        IconBadge(icon, MaterialTheme.colorScheme.primary, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** A label with a selectable monospace value, for the sign-in setup dialog. */
@Composable
private fun SetupValue(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.foundation.text.selection.SelectionContainer {
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
            )
        }
    }
}

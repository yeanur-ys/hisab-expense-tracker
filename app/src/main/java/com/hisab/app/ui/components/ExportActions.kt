package com.hisab.app.ui.components

import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.hisab.app.AppViewModel
import com.hisab.app.ExportFormat
import com.hisab.app.domain.RangeFilter
import com.hisab.app.domain.LedgerScope
import kotlinx.coroutines.launch

/**
 * Top-bar button with Export PDF, Export Excel and Share for the range (and [scope]) currently on screen.
 * [onMessage] shows the result (usually in a snackbar).
 */
@Composable
fun ExportActions(
    vm: AppViewModel,
    filter: RangeFilter,
    scope: LedgerScope = LedgerScope.All(),
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val coroutines = rememberCoroutineScope()
    val currentFilter by rememberUpdatedState(filter)
    val currentScope by rememberUpdatedState(scope)
    var open by remember { mutableStateOf(false) }

    fun saved(result: Result<Int>, format: ExportFormat) = onMessage(
        result.fold(
            onSuccess = { "${format.label} saved ($it transactions)" },
            onFailure = { it.message ?: "Couldn't save the file" },
        ),
    )

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.PDF.mime)) { uri ->
        if (uri != null) coroutines.launch { saved(vm.exportReport(uri, ExportFormat.PDF, currentFilter, currentScope), ExportFormat.PDF) }
    }
    val excelLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.XLSX.mime)) { uri ->
        if (uri != null) coroutines.launch { saved(vm.exportReport(uri, ExportFormat.XLSX, currentFilter, currentScope), ExportFormat.XLSX) }
    }

    fun save(format: ExportFormat) {
        val name = vm.exportFileName(format, currentFilter, currentScope)
        if (format == ExportFormat.PDF) pdfLauncher.launch(name) else excelLauncher.launch(name)
    }

    fun share(format: ExportFormat) {
        coroutines.launch {
            vm.prepareShare(format, currentFilter, currentScope).fold(
                onSuccess = { uri ->
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = format.mime
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, "Hisab report")
                        clipData = ClipData.newRawUri("", uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, "Share report"))
                },
                onFailure = { onMessage(it.message ?: "Couldn't prepare the file") },
            )
        }
    }

    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Rounded.IosShare, contentDescription = "Export and share")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            MenuItem("Export PDF", Icons.Rounded.PictureAsPdf) { open = false; save(ExportFormat.PDF) }
            MenuItem("Export Excel (.xlsx)", Icons.Rounded.TableChart) { open = false; save(ExportFormat.XLSX) }
            HorizontalDivider()
            MenuItem("Share PDF", Icons.Rounded.Share) { open = false; share(ExportFormat.PDF) }
            MenuItem("Share Excel", Icons.Rounded.Share) { open = false; share(ExportFormat.XLSX) }
        }
    }
}

@Composable
private fun MenuItem(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = onClick,
    )
}

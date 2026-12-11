package com.hisab.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.hisab.app.AppViewModel
import com.hisab.app.data.db.Entry
import com.hisab.app.data.db.TRASH_DAYS
import com.hisab.app.domain.Formats
import com.hisab.app.domain.toLocalDate
import com.hisab.app.ui.components.*
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * Deleted transactions, kept for [TRASH_DAYS] days so a mistake can be undone.
 * Tap one to restore it or delete it for good.
 */
@Composable
fun RecentlyDeletedScreen(vm: AppViewModel, nav: NavController) {
    val currency = LocalSettings.current.currency
    val deleted by vm.deletedEntries.collectAsStateWithLifecycle()
    val categories by vm.categoryMap.collectAsStateWithLifecycle()
    val accounts by vm.accountMap.collectAsStateWithLifecycle()

    var selected by remember { mutableStateOf<Entry?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmForever by remember { mutableStateOf<Entry?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    AppScaffold(
        title = "Recently deleted",
        onBack = { nav.popBackStack() },
        actions = {
            if (deleted.isNotEmpty()) TextButton(onClick = { confirmEmpty = true }) { Text("Empty") }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    "Deleted transactions stay here for $TRASH_DAYS days, then they're removed for good. " +
                        "They don't count in any total or export.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            if (deleted.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.DeleteOutline,
                        title = "Nothing here",
                        message = "Transactions you delete will appear here for $TRASH_DAYS days.",
                    )
                }
            } else {
                item {
                    SectionCard {
                        deleted.forEachIndexed { i, entry ->
                            if (i > 0) HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            Column {
                                EntryRow(entry, categories, accounts, currency, onClick = { selected = entry })
                                Text(
                                    "${entry.date.toLocalDate().format(Formats.shortDate)}  ·  ${daysLeftText(entry)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 68.dp, bottom = 10.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selected?.let { entry ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text("Deleted transaction") },
            text = { Text("Restore puts it back exactly as it was. ${daysLeftText(entry)}.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.restoreEntry(entry)
                    selected = null
                    scope.launch { snackbar.showSnackbar("Transaction restored") }
                }) { Text("Restore") }
            },
            dismissButton = {
                TextButton(onClick = {
                    selected = null
                    confirmForever = entry
                }) { Text("Delete forever", color = MaterialTheme.colorScheme.error) }
            },
        )
    }

    confirmForever?.let { entry ->
        ConfirmDialog(
            title = "Delete forever?",
            message = "This transaction will be removed for good. This can't be undone.",
            confirmLabel = "Delete forever",
            onConfirm = { vm.deleteEntryForever(entry) },
            onDismiss = { confirmForever = null },
        )
    }

    if (confirmEmpty) {
        ConfirmDialog(
            title = "Empty Recently deleted?",
            message = "All ${deleted.size} deleted transaction${if (deleted.size == 1) "" else "s"} will be removed for good. This can't be undone.",
            confirmLabel = "Empty",
            onConfirm = { vm.emptyTrash() },
            onDismiss = { confirmEmpty = false },
        )
    }
}

/** "Removed in 23 days", "Removed tomorrow", "Removed today". */
private fun daysLeftText(entry: Entry): String {
    val deletedAt = entry.deletedAt ?: return ""
    val left = TRASH_DAYS - TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - deletedAt)
    return when {
        left <= 0 -> "Removed today"
        left == 1L -> "Removed tomorrow"
        else -> "Removed in $left days"
    }
}

package com.hisab.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.hisab.app.AppViewModel
import com.hisab.app.data.db.EntryType
import com.hisab.app.domain.DateFilter
import com.hisab.app.domain.RangeFilter
import com.hisab.app.domain.Reports
import com.hisab.app.domain.Stats
import com.hisab.app.domain.toLocalDate
import com.hisab.app.domain.toMillis
import com.hisab.app.ui.Routes
import com.hisab.app.ui.components.*
import com.hisab.app.ui.theme.LocalMoneyColors
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

private const val RECENT_COUNT = 8

@Composable
fun HomeScreen(vm: AppViewModel, nav: NavController) {
    val settings = LocalSettings.current
    val currency = settings.currency
    val weekStart = settings.weekStart
    val money = LocalMoneyColors.current
    val range by vm.homeRange.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val accountList by vm.accounts.collectAsStateWithLifecycle()
    val categoryList by vm.categories.collectAsStateWithLifecycle()
    val categories by vm.categoryMap.collectAsStateWithLifecycle()
    val accounts by vm.accountMap.collectAsStateWithLifecycle()

    val bounds = remember(range, weekStart) { range.bounds(weekStart) }
    val rangeEntries = remember(entries, range, weekStart) { DateFilter.filterTransactionsByRange(entries, range, weekStart) }
    val totals = remember(rangeEntries) { Stats.totals(rangeEntries) }
    val accountSummaries = remember(accountList, entries, bounds) { Stats.accountSummaries(accountList, entries, bounds) }
    val expenseRows = remember(rangeEntries, categoryList) { Reports.categoryTotals(rangeEntries, categoryList, EntryType.EXPENSE) }
    val incomeRows = remember(rangeEntries, categoryList) { Reports.categoryTotals(rangeEntries, categoryList, EntryType.INCOME) }
    val recentDays = remember(rangeEntries) { rangeEntries.take(RECENT_COUNT).groupBy { it.date.toLocalDate() }.toList() }

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val showMessage: (String) -> Unit = { msg -> scope.launch { snackbar.showSnackbar(msg) } }

    AppScaffold(
        titleContent = { RangeSwitcher(range, vm::setHomeRange) },
        actions = {
            IconButton(onClick = { nav.navigate(Routes.SEARCH) }) {
                Icon(Icons.Rounded.Search, contentDescription = "Search")
            }
            ExportActions(vm, range, onMessage = showMessage)
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { nav.navigate(Routes.entry(date = defaultDateFor(range, weekStart))) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add transaction")
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "modes") {
                RangeModeChips(range, vm::setHomeRange, contentPadding = PaddingValues(horizontal = 16.dp))
            }

            item(key = "summary") {
                Box(Modifier.padding(horizontal = 16.dp)) { SummaryCard(totals, currency) }
            }

            item(key = "all") {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    AllTransactionsLink(count = rangeEntries.size) { nav.navigate(Routes.transactions(range)) }
                }
            }

            item(key = "accounts") {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    AccountSummaryCard(accountSummaries, currency, onOpen = { s ->
                        nav.navigate(Routes.transactions(range, account = s.account.id))
                    })
                }
            }

            item(key = "expense") {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    CategoryTotalsCard(
                        title = "Expense by category",
                        rows = expenseRows,
                        total = totals.expense,
                        totalColor = money.expense,
                        currency = currency,
                        onOpen = { row -> row.category?.let { nav.navigate(Routes.transactions(range, category = it.id)) } },
                    )
                }
            }

            item(key = "income") {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    CategoryTotalsCard(
                        title = "Income by category",
                        rows = incomeRows,
                        total = totals.income,
                        totalColor = money.income,
                        currency = currency,
                        onOpen = { row -> row.category?.let { nav.navigate(Routes.transactions(range, category = it.id)) } },
                    )
                }
            }

            item(key = "recent-label") {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Recent",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (rangeEntries.size > RECENT_COUNT) {
                        TextButton(onClick = { nav.navigate(Routes.transactions(range)) }) {
                            Text("See all ${rangeEntries.size}")
                        }
                    }
                }
            }

            if (recentDays.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Rounded.Receipt,
                        title = if (bounds == null) "No transactions yet" else "Nothing in this period",
                        message = "Tap + to record an income or expense.",
                    )
                }
            }

            recentDays.forEach { (date, list) ->
                item(key = date.toEpochDay()) {
                    Box(Modifier.padding(horizontal = 16.dp)) {
                        DayGroup(
                            date = date,
                            entries = list,
                            categories = categories,
                            accounts = accounts,
                            currency = currency,
                            totals = Stats.totals(list),
                            onOpen = { nav.navigate(Routes.entry(id = it.id)) },
                            onDelete = { entry ->
                                vm.deleteEntry(entry)
                                scope.launch {
                                    snackbar.currentSnackbarData?.dismiss()
                                    val result = snackbar.showSnackbar(
                                        message = "Moved to Recently deleted",
                                        actionLabel = "Undo",
                                        duration = SnackbarDuration.Short,
                                    )
                                    if (result == SnackbarResult.ActionPerformed) vm.restoreEntry(entry)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AllTransactionsLink(count: Int, onClick: () -> Unit) {
    SectionCard(Modifier.clip(CardShape).clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBadge(Icons.AutoMirrored.Rounded.ReceiptLong, MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("All transactions", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "$count in this period · income and expense together",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Date for a new transaction: now if the range on screen includes today,
 * otherwise noon on the range's first day so it lands where the user is looking.
 */
internal fun defaultDateFor(range: RangeFilter, weekStart: DayOfWeek): Long {
    val b = range.bounds(weekStart) ?: return -1L
    return if (b.contains(LocalDate.now())) -1L else b.start.atTime(LocalTime.NOON).toMillis()
}

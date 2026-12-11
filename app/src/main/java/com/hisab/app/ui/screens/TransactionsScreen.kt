package com.hisab.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.hisab.app.AppViewModel
import com.hisab.app.data.db.EntryType
import com.hisab.app.domain.Currency
import com.hisab.app.domain.DateFilter
import com.hisab.app.domain.LedgerScope
import com.hisab.app.domain.Money
import com.hisab.app.domain.RangeFilter
import com.hisab.app.domain.Stats
import com.hisab.app.domain.toLocalDate
import com.hisab.app.ui.Routes
import com.hisab.app.ui.components.*
import com.hisab.app.ui.theme.LocalMoneyColors
import com.hisab.app.ui.theme.tabular
import kotlinx.coroutines.launch

/** Keeps a [RangeFilter] across rotation and process death. */
internal val RangeFilterSaver = Saver<RangeFilter, String>(
    save = { it.encode() },
    restore = { RangeFilter.decode(it) },
)

private enum class TypeFilter(val label: String) { ALL("All"), INCOME("Income"), EXPENSE("Expense") }

/**
 * One feed of transactions with its own date range:
 *  - all transactions (income and expense together), with a type filter
 *  - one payment method ([accountId]), with opening/closing balance and a running balance per row
 *  - one category ([categoryId]), with its total
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(
    vm: AppViewModel,
    nav: NavController,
    accountId: Long,
    categoryId: Long,
    initialRange: RangeFilter,
) {
    val settings = LocalSettings.current
    val currency = settings.currency
    val weekStart = settings.weekStart
    val entries by vm.entries.collectAsStateWithLifecycle()
    val categories by vm.categoryMap.collectAsStateWithLifecycle()
    val accounts by vm.accountMap.collectAsStateWithLifecycle()

    val account = accounts[accountId]
    val category = categories[categoryId]

    var range by rememberSaveable(stateSaver = RangeFilterSaver) { mutableStateOf(initialRange) }
    var typeName by rememberSaveable { mutableStateOf(TypeFilter.ALL.name) }
    val typeFilter = TypeFilter.valueOf(typeName)

    val bounds = remember(range, weekStart) { range.bounds(weekStart) }
    val inRange = remember(entries, range, weekStart) { DateFilter.filterTransactionsByRange(entries, range, weekStart) }

    // Account view: the ledger supplies both the rows and the running balance.
    val ledger = remember(account, entries, bounds) { account?.let { Stats.ledger(it, entries, bounds) } }
    val statement = remember(account, entries, bounds) {
        account?.let { Stats.accountSummaries(listOf(it), entries, bounds).first() }
    }

    val shown = remember(inRange, ledger, categoryId, typeFilter) {
        when {
            ledger != null -> ledger.map { it.entry }
            categoryId != -1L -> inRange.filter { it.categoryId == categoryId }
            else -> inRange.filter {
                when (typeFilter) {
                    TypeFilter.ALL -> true
                    TypeFilter.INCOME -> it.type == EntryType.INCOME
                    TypeFilter.EXPENSE -> it.type == EntryType.EXPENSE
                }
            }
        }
    }
    val balances = remember(ledger) { ledger?.associate { it.entry.id to it.balanceAfter } }
    val totals = remember(shown) { Stats.totals(shown) }
    val days = remember(shown) { shown.groupBy { it.date.toLocalDate() }.toList() }

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val title = when {
        account != null -> account.name
        category != null -> category.name
        else -> "All transactions"
    }

    // Exports cover exactly what this screen shows.
    val exportScope = when {
        account != null -> LedgerScope.OfAccount(account.id)
        category != null -> LedgerScope.OfCategory(category.id)
        else -> LedgerScope.All(
            when (typeFilter) {
                TypeFilter.ALL -> null
                TypeFilter.INCOME -> EntryType.INCOME
                TypeFilter.EXPENSE -> EntryType.EXPENSE
            },
        )
    }

    AppScaffold(
        title = title,
        onBack = { nav.popBackStack() },
        actions = {
            ExportActions(vm, range, exportScope) { msg -> scope.launch { snackbar.showSnackbar(msg) } }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    nav.navigate(
                        Routes.entry(
                            type = category?.type ?: EntryType.EXPENSE,
                            date = defaultDateFor(range, weekStart),
                            account = accountId,
                            category = categoryId,
                        ),
                    )
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) { Icon(Icons.Rounded.Add, contentDescription = "Add transaction") }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "range") { RangeBar(range, { range = it }) }

            if (account == null && category == null) {
                item(key = "types") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(TypeFilter.entries.size) { i ->
                            val t = TypeFilter.entries[i]
                            FilterChip(
                                selected = typeFilter == t,
                                onClick = { typeName = t.name },
                                label = { Text(t.label) },
                            )
                        }
                    }
                }
            }

            item(key = "header") {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    when {
                        statement != null -> StatementCard(
                            opening = statement.opening,
                            inflow = statement.inflow,
                            outflow = statement.outflow,
                            closing = statement.closing,
                            currency = currency,
                        )
                        category != null -> CategoryHeader(
                            total = if (category.type == EntryType.INCOME) totals.income else totals.expense,
                            count = shown.size,
                            isIncome = category.type == EntryType.INCOME,
                            color = Color(category.color),
                            currency = currency,
                        )
                        else -> SummaryCard(totals, currency)
                    }
                }
            }

            item(key = "count") {
                Text(
                    "${shown.size} transaction${if (shown.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            if (days.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Rounded.Receipt,
                        title = "Nothing in this period",
                        message = "Try another date range, or tap + to add one.",
                    )
                }
            }

            days.forEach { (date, list) ->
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
                            balances = balances,
                            perspectiveAccountId = account?.id,
                        )
                    }
                }
            }
        }
    }
}

/** Opening balance, money in, money out and closing balance for one payment method. */
@Composable
private fun StatementCard(opening: Long, inflow: Long, outflow: Long, closing: Long, currency: Currency) {
    val money = LocalMoneyColors.current
    SectionCard {
        Column(Modifier.padding(20.dp)) {
            Text("Balance at end of period", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(
                Money.format(closing, currency),
                style = MaterialTheme.typography.headlineMedium.tabular(),
                color = if (closing < 0) money.expense else MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(14.dp))
            Row {
                Figure("Opening", Money.format(opening, currency), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                Figure("Money in", "+" + Money.format(inflow, currency), money.income, Modifier.weight(1f))
                Figure("Money out", "-" + Money.format(outflow, currency), money.expense, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CategoryHeader(total: Long, count: Int, isIncome: Boolean, color: Color, currency: Currency) {
    SectionCard {
        Column(Modifier.padding(20.dp)) {
            Text(
                if (isIncome) "Income in this period" else "Spent in this period",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(Money.format(total, currency), style = MaterialTheme.typography.headlineMedium.tabular(), color = color)
            if (count > 0) {
                Text(
                    "Average ${Money.format(total / count, currency)} per transaction",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Figure(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium.tabular(), color = color, maxLines = 1)
    }
}

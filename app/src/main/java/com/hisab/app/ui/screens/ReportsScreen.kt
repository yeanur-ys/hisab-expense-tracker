package com.hisab.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.hisab.app.AppViewModel
import com.hisab.app.data.db.EntryType
import com.hisab.app.data.db.label
import com.hisab.app.domain.DateFilter
import com.hisab.app.domain.Money
import com.hisab.app.domain.Reports
import com.hisab.app.domain.Stats
import com.hisab.app.domain.Trend
import com.hisab.app.domain.TrendStep
import com.hisab.app.domain.toLocalDate
import com.hisab.app.ui.Routes
import com.hisab.app.ui.components.*
import com.hisab.app.ui.theme.LocalMoneyColors
import com.hisab.app.ui.theme.tabular
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(vm: AppViewModel, nav: NavController) {
    val settings = LocalSettings.current
    val currency = settings.currency
    val weekStart = settings.weekStart
    val money = LocalMoneyColors.current
    val range by vm.reportsRange.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val accountList by vm.accounts.collectAsStateWithLifecycle()
    val categoryList by vm.categories.collectAsStateWithLifecycle()

    var typeName by rememberSaveable { mutableStateOf(EntryType.EXPENSE.name) }
    val type = EntryType.valueOf(typeName)

    val bounds = remember(range, weekStart) { range.bounds(weekStart) }
    val rangeEntries = remember(entries, range, weekStart) { DateFilter.filterTransactionsByRange(entries, range, weekStart) }
    val totals = remember(rangeEntries) { Stats.totals(rangeEntries) }
    val rows = remember(rangeEntries, categoryList, type) { Reports.categoryTotals(rangeEntries, categoryList, type) }
    val accountSummaries = remember(accountList, entries, bounds) { Stats.accountSummaries(accountList, entries, bounds) }
    val typeTotal = if (type == EntryType.EXPENSE) totals.expense else totals.income
    val accent = if (type == EntryType.EXPENSE) money.expense else money.income

    // Trend bars cover the range; for all time, from the first transaction to today.
    val trend: Trend? = remember(rangeEntries, type, bounds, entries) {
        val start = bounds?.start ?: entries.minOfOrNull { it.date }?.toLocalDate()
        val end = bounds?.endExclusive ?: LocalDate.now().plusDays(1)
        if (start == null || !start.plusDays(1).isBefore(end)) null else Stats.trend(rangeEntries, type, start, end)
    }

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    AppScaffold(
        titleContent = { RangeSwitcher(range, vm::setReportsRange) },
        actions = { ExportActions(vm, range) { msg -> scope.launch { snackbar.showSnackbar(msg) } } },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { RangeModeChips(range, vm::setReportsRange, contentPadding = PaddingValues(horizontal = 16.dp)) }

            item {
                Box(Modifier.padding(horizontal = 16.dp)) { SummaryCard(totals, currency) }
            }

            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    listOf(EntryType.EXPENSE, EntryType.INCOME).forEachIndexed { i, t ->
                        SegmentedButton(
                            selected = type == t,
                            onClick = { typeName = t.name },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                            icon = {},
                        ) { Text(t.label) }
                    }
                }
            }

            item {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    SectionCard {
                        Column(Modifier.padding(20.dp)) {
                            Text(
                                if (type == EntryType.EXPENSE) "Where the money went" else "Where the money came from",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Spacer(Modifier.height(16.dp))
                            val active = rows.filter { it.amount > 0 }
                            if (active.isEmpty()) {
                                EmptyState(
                                    icon = Icons.Rounded.PieChart,
                                    title = "No ${type.label.lowercase()} in this period",
                                    message = "Pick another date range, or add a few transactions.",
                                )
                            } else {
                                DonutChart(
                                    slices = active.map { r -> r.amount to (r.category?.let { Color(it.color) } ?: money.transfer) },
                                    modifier = Modifier.size(190.dp).align(Alignment.CenterHorizontally),
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("Total", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(Money.format(typeTotal, currency), style = MaterialTheme.typography.titleMedium.tabular())
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    CategoryTotalsCard(
                        title = if (type == EntryType.EXPENSE) "Expense by category" else "Income by category",
                        rows = rows,
                        total = typeTotal,
                        totalColor = accent,
                        currency = currency,
                        onOpen = { row -> row.category?.let { nav.navigate(Routes.transactions(range, category = it.id)) } },
                    )
                }
            }

            if (trend != null) {
                item {
                    Box(Modifier.padding(horizontal = 16.dp)) { TrendCard(trend, typeTotal, accent, currency) }
                }
            }

            item {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    AccountSummaryCard(accountSummaries, currency, onOpen = { s ->
                        nav.navigate(Routes.transactions(range, account = s.account.id))
                    })
                }
            }
        }
    }
}

@Composable
private fun TrendCard(trend: Trend, total: Long, color: Color, currency: com.hisab.app.domain.Currency) {
    val unit = when (trend.step) {
        TrendStep.DAY -> "day"
        TrendStep.MONTH -> "month"
        TrendStep.YEAR -> "year"
    }
    val values = LongArray(trend.buckets.size) { trend.buckets[it].amount }
    val today = LocalDate.now()
    val highlight = trend.buckets.indexOfFirst { b ->
        when (trend.step) {
            TrendStep.DAY -> b.start == today
            TrendStep.MONTH -> b.start.year == today.year && b.start.month == today.month
            TrendStep.YEAR -> b.start.year == today.year
        }
    }.takeIf { it >= 0 }

    SectionCard {
        Column(Modifier.padding(20.dp)) {
            Text("By $unit", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            val avg = if (values.isNotEmpty()) total / values.size else 0L
            Text(
                "Average ${Money.format(avg, currency)} per $unit  ·  Highest ${Money.format(values.maxOrNull() ?: 0L, currency)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            BarChart(values = values, labels = trendLabels(trend), color = color, highlight = highlight)
        }
    }
}

/** Around five evenly spaced labels, or one per bar when there are few. */
private fun trendLabels(trend: Trend): List<Pair<Int, String>> {
    val buckets = trend.buckets
    val n = buckets.size
    if (n == 0) return emptyList()
    val locale = Locale.getDefault()
    val sameYear = buckets.first().start.year == buckets.last().start.year
    val text: (LocalDate) -> String = when (trend.step) {
        TrendStep.DAY ->
            if (n <= 7) { d -> d.dayOfWeek.getDisplayName(DateTextStyle.SHORT, locale) }
            else if (buckets.first().start.month == buckets.last().start.month) { d -> d.dayOfMonth.toString() }
            else { d -> d.format(DateTimeFormatter.ofPattern("d MMM")) }
        TrendStep.MONTH ->
            if (n <= 12 && sameYear) { d -> d.month.getDisplayName(DateTextStyle.NARROW, locale) }
            else { d -> d.format(DateTimeFormatter.ofPattern("MMM yy")) }
        TrendStep.YEAR -> { d -> d.year.toString() }
    }
    val indices = when {
        n <= 7 || (trend.step == TrendStep.MONTH && n <= 12 && sameYear) -> (0 until n).toList()
        else -> (0..4).map { it * (n - 1) / 4 }.distinct()
    }
    return indices.map { it to text(buckets[it].start) }
}

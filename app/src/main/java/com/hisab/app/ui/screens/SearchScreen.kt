package com.hisab.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.hisab.app.AppViewModel
import com.hisab.app.data.db.EntryType
import com.hisab.app.data.db.label
import com.hisab.app.domain.Money
import com.hisab.app.domain.Period
import com.hisab.app.domain.Stats
import com.hisab.app.domain.toLocalDate
import com.hisab.app.ui.Routes
import com.hisab.app.ui.components.*
import com.hisab.app.ui.theme.LocalMoneyColors
import com.hisab.app.ui.theme.tabular

@Composable
fun SearchScreen(vm: AppViewModel, nav: NavController) {
    val currency = LocalSettings.current.currency
    val money = LocalMoneyColors.current
    val entries by vm.entries.collectAsStateWithLifecycle()
    val categoryList by vm.categories.collectAsStateWithLifecycle()
    val accountList by vm.accounts.collectAsStateWithLifecycle()
    val categories by vm.categoryMap.collectAsStateWithLifecycle()
    val accounts by vm.accountMap.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    var typeFilter by rememberSaveable { mutableStateOf("ALL") }
    var categoryFilter by rememberSaveable { mutableStateOf(-1L) }
    var accountFilter by rememberSaveable { mutableStateOf(-1L) }
    var periodName by rememberSaveable { mutableStateOf(Period.ALL.name) }
    val period = Period.valueOf(periodName)

    val results = remember(entries, query, typeFilter, categoryFilter, accountFilter, periodName, categories, accounts) {
        val q = query.trim().lowercase()
        entries.filter { e ->
            (typeFilter == "ALL" || e.type.name == typeFilter) &&
                (categoryFilter == -1L || e.categoryId == categoryFilter) &&
                (accountFilter == -1L || e.accountId == accountFilter || e.toAccountId == accountFilter) &&
                period.contains(e.date) &&
                (
                    q.isEmpty() ||
                        e.note.lowercase().contains(q) ||
                        (e.categoryId?.let { categories[it]?.name }?.lowercase()?.contains(q) == true) ||
                        (accounts[e.accountId]?.name?.lowercase()?.contains(q) == true) ||
                        Money.toInput(e.amount).startsWith(q.replace(",", ""))
                    )
        }
    }
    val totals = remember(results) { Stats.totals(results) }
    val days = remember(results) { results.groupBy { it.date.toLocalDate() }.toList() }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    AppScaffold(title = "Search", onBack = { nav.popBackStack() }) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Note, category, account or amount") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, contentDescription = "Clear") }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
                )
            }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        FilterMenu(
                            label = if (typeFilter == "ALL") "Any type" else EntryType.valueOf(typeFilter).label,
                            active = typeFilter != "ALL",
                            options = listOf("ALL") + EntryType.entries.map { it.name },
                            optionLabel = { if (it == "ALL") "Any type" else EntryType.valueOf(it).label },
                            onSelect = { typeFilter = it },
                        )
                    }
                    item {
                        FilterMenu(
                            label = categories[categoryFilter]?.name ?: "Any category",
                            active = categoryFilter != -1L,
                            options = listOf(-1L) + categoryList.map { it.id },
                            optionLabel = { id -> if (id == -1L) "Any category" else categories[id]?.let { "${it.name} (${it.type.label})" } ?: "" },
                            onSelect = { categoryFilter = it },
                        )
                    }
                    item {
                        FilterMenu(
                            label = accounts[accountFilter]?.name ?: "Any account",
                            active = accountFilter != -1L,
                            options = listOf(-1L) + accountList.map { it.id },
                            optionLabel = { id -> if (id == -1L) "Any account" else accounts[id]?.name ?: "" },
                            onSelect = { accountFilter = it },
                        )
                    }
                    item {
                        FilterMenu(
                            label = period.label,
                            active = period != Period.ALL,
                            options = Period.entries.toList(),
                            optionLabel = { it.label },
                            onSelect = { periodName = it.name },
                        )
                    }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        "${results.size} result${if (results.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (totals.income > 0) {
                        Text("+" + Money.format(totals.income, currency), style = MaterialTheme.typography.labelMedium.tabular(), color = money.income)
                        Spacer(Modifier.width(10.dp))
                    }
                    if (totals.expense > 0) {
                        Text("-" + Money.format(totals.expense, currency), style = MaterialTheme.typography.labelMedium.tabular(), color = money.expense)
                    }
                }
            }
            if (results.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.SearchOff,
                        title = "No matches",
                        message = "Try a different word or clear some filters.",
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
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> FilterMenu(
    label: String,
    active: Boolean,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = active,
            onClick = { open = true },
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp)) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        onSelect(option)
                        open = false
                    },
                )
            }
        }
    }
}

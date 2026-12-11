package com.hisab.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.hisab.app.AppViewModel
import com.hisab.app.data.db.Budget
import com.hisab.app.data.db.Category
import com.hisab.app.data.db.EntryType
import com.hisab.app.domain.BudgetStatus
import com.hisab.app.domain.Currency
import com.hisab.app.domain.Money
import com.hisab.app.domain.Stats
import com.hisab.app.ui.components.*
import com.hisab.app.ui.theme.LocalMoneyColors
import com.hisab.app.ui.theme.tabular
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun BudgetsScreen(vm: AppViewModel, nav: NavController) {
    val currency = LocalSettings.current.currency
    val month by vm.month.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val categoryMap by vm.categoryMap.collectAsStateWithLifecycle()

    val monthEntries = remember(entries, month) { Stats.inMonth(entries, month) }
    val statuses = remember(budgets, monthEntries) { Stats.budgetStatus(budgets, monthEntries) }
    val overall = statuses.firstOrNull { it.budget.categoryId == null }
    val perCategory = statuses
        .filter { s -> s.budget.categoryId?.let { categoryMap.containsKey(it) } == true }
        .sortedByDescending { it.fraction }

    var editing by remember { mutableStateOf<Budget?>(null) }
    var adding by remember { mutableStateOf(false) }

    AppScaffold(
        title = "Budgets",
        onBack = { nav.popBackStack() },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Add budget") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    MonthSwitcher(month, vm::setMonth)
                }
            }
            if (statuses.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.TrackChanges,
                        title = "No budgets yet",
                        message = "Set a monthly limit for your total spending or for a single category. Limits repeat every month.",
                    )
                }
            }
            overall?.let { status ->
                item {
                    BudgetCard(
                        title = "Monthly budget",
                        icon = Icons.Rounded.Savings,
                        color = MaterialTheme.colorScheme.primary,
                        status = status,
                        currency = currency,
                        month = month,
                        large = true,
                        onClick = { editing = status.budget },
                    )
                }
            }
            if (perCategory.isNotEmpty()) {
                item { SectionLabel("By category") }
            }
            items(perCategory, key = { it.budget.id }) { status ->
                val category = status.budget.categoryId?.let { categoryMap[it] }
                BudgetCard(
                    title = category?.name ?: "",
                    icon = AppIcons.category(category?.icon),
                    color = category?.let { Color(it.color) } ?: MaterialTheme.colorScheme.primary,
                    status = status,
                    currency = currency,
                    month = month,
                    large = false,
                    onClick = { editing = status.budget },
                )
            }
        }
    }

    if (adding || editing != null) {
        val used = budgets.map { it.categoryId }.toSet()
        BudgetDialog(
            initial = editing,
            choices = buildList<Category?> {
                if (null !in used) add(null)
                addAll(categories.filter { it.type == EntryType.EXPENSE && it.id !in used })
            },
            categoryMap = categoryMap,
            currency = currency,
            onSave = { vm.saveBudget(it) },
            onDelete = editing?.let { b -> { vm.deleteBudget(b.id) } },
            onDismiss = {
                adding = false
                editing = null
            },
        )
    }
}

@Composable
private fun BudgetCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    status: BudgetStatus,
    currency: Currency,
    month: YearMonth,
    large: Boolean,
    onClick: () -> Unit,
) {
    val money = LocalMoneyColors.current
    val barColor = when {
        status.fraction >= 1f -> money.expense
        status.fraction >= 0.8f -> money.warning
        else -> MaterialTheme.colorScheme.primary
    }
    SectionCard(Modifier.clip(CardShape).clickable(onClick = onClick)) {
        Column(Modifier.padding(if (large) 20.dp else 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(icon, color, if (large) 40.dp else 36.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge)
                    Text(
                        "${Money.format(status.spent, currency)} of ${Money.format(status.budget.amount, currency)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    "${(status.fraction * 100).toInt()}%",
                    style = MaterialTheme.typography.titleSmall.tabular(),
                    color = barColor,
                )
            }
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { status.fraction.coerceIn(0f, 1f) },
                color = barColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth().height(if (large) 8.dp else 6.dp).clip(RoundedCornerShape(4.dp)),
            )
            Spacer(Modifier.height(8.dp))
            val remaining = status.remaining
            val remainingText = if (remaining >= 0) {
                "${Money.format(remaining, currency)} left"
            } else {
                "${Money.format(-remaining, currency)} over budget"
            }
            val today = LocalDate.now()
            val daysLeft = if (month == YearMonth.from(today)) month.lengthOfMonth() - today.dayOfMonth + 1 else 0
            val perDay = if (large && remaining > 0 && daysLeft > 0) {
                "  ·  ${Money.format(remaining / daysLeft, currency)} a day for $daysLeft days"
            } else {
                ""
            }
            Text(
                remainingText + perDay,
                style = MaterialTheme.typography.bodySmall,
                color = if (remaining < 0) money.expense else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BudgetDialog(
    initial: Budget?,
    choices: List<Category?>,
    categoryMap: Map<Long, Category>,
    currency: Currency,
    onSave: (Budget) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var target by remember { mutableStateOf(initial?.categoryId?.let { categoryMap[it] } ?: choices.firstOrNull()) }
    var amountText by remember { mutableStateOf(initial?.let { Money.toInput(it.amount) } ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    val amount = Money.parse(amountText)
    val canSave = amount != null && amount > 0 && (initial != null || choices.isNotEmpty())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New budget" else "Edit budget") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (initial == null) {
                    if (choices.isEmpty()) {
                        Text("Every category already has a budget.", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        PickerField(
                            label = "Applies to",
                            value = target?.name ?: "All spending",
                            options = choices,
                            optionLabel = { it?.name ?: "All spending" },
                            onSelect = { target = it },
                            leadingIcon = target?.let { AppIcons.category(it.icon) } ?: Icons.Rounded.Savings,
                            leadingTint = target?.let { Color(it.color) } ?: Color.Unspecified,
                        )
                    }
                } else {
                    Text(
                        "Applies to: " + (initial.categoryId?.let { categoryMap[it]?.name } ?: "All spending"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                AmountField(value = amountText, onValueChange = { amountText = it }, label = "Monthly limit", currency = currency)
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    val value = amount ?: return@TextButton
                    onSave(
                        Budget(
                            id = initial?.id ?: 0,
                            categoryId = if (initial != null) initial.categoryId else target?.id,
                            amount = value,
                        ),
                    )
                    onDismiss()
                },
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )

    if (confirmDelete && onDelete != null) {
        ConfirmDialog(
            title = "Delete budget?",
            message = "Your transactions won't be affected.",
            confirmLabel = "Delete",
            onConfirm = {
                onDelete()
                onDismiss()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

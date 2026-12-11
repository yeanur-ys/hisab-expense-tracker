package com.hisab.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.hisab.app.AppViewModel
import com.hisab.app.data.db.Account
import com.hisab.app.data.db.EntryType
import com.hisab.app.domain.Currency
import com.hisab.app.domain.Money
import com.hisab.app.domain.Stats
import com.hisab.app.ui.Routes
import com.hisab.app.ui.components.*
import com.hisab.app.ui.theme.LocalMoneyColors
import com.hisab.app.ui.theme.SwatchColors
import com.hisab.app.ui.theme.tabular

@Composable
fun AccountsScreen(vm: AppViewModel, nav: NavController) {
    val currency = LocalSettings.current.currency
    val money = LocalMoneyColors.current
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val balances = remember(accounts, entries) { Stats.balances(accounts, entries) }
    val netWorth = balances.values.sum()

    var editing by remember { mutableStateOf<Account?>(null) }
    var adding by remember { mutableStateOf(false) }

    AppScaffold(
        title = "Accounts",
        onBack = { nav.popBackStack() },
        actions = {
            if (accounts.size >= 2) {
                TextButton(onClick = { nav.navigate(Routes.entry(type = EntryType.TRANSFER)) }) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Transfer")
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Add account") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard {
                    Column(Modifier.padding(20.dp)) {
                        Text("Total balance", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            Money.format(netWorth, currency),
                            style = MaterialTheme.typography.headlineMedium.tabular(),
                            color = if (netWorth < 0) money.expense else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "Across ${accounts.size} account${if (accounts.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item {
                SectionCard {
                    accounts.forEachIndexed { i, account ->
                        if (i > 0) HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        AccountRow(account, balances[account.id] ?: 0L, currency) { editing = account }
                    }
                }
            }
            item {
                Text(
                    "Tap an account to rename it, change its opening balance, or delete it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }

    if (adding || editing != null) {
        val target = editing
        AccountDialog(
            initial = target,
            currency = currency,
            canDelete = target != null && accounts.size > 1,
            transactionCount = target?.let { a -> entries.count { it.accountId == a.id || it.toAccountId == a.id } } ?: 0,
            onSave = { vm.saveAccount(it.copy(sortOrder = target?.sortOrder ?: (accounts.maxOfOrNull { a -> a.sortOrder } ?: 0) + 1)) },
            onDelete = { target?.let { vm.deleteAccount(it.id) } },
            onDismiss = {
                adding = false
                editing = null
            },
        )
    }
}

@Composable
private fun AccountRow(account: Account, balance: Long, currency: Currency, onClick: () -> Unit) {
    val money = LocalMoneyColors.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(AppIcons.account(account.icon), Color(account.color))
        Spacer(Modifier.width(12.dp))
        Text(account.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(
            Money.format(balance, currency),
            style = MaterialTheme.typography.bodyLarge.tabular(),
            color = if (balance < 0) money.expense else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun AccountDialog(
    initial: Account?,
    currency: Currency,
    canDelete: Boolean,
    transactionCount: Int,
    onSave: (Account) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var opening by remember { mutableStateOf(initial?.let { Money.toInput(it.openingBalance) } ?: "") }
    var icon by remember { mutableStateOf(initial?.icon ?: "wallet") }
    var color by remember { mutableStateOf(initial?.color ?: SwatchColors[12]) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New account" else "Edit account") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    placeholder = { Text("e.g. Nagad, Savings") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                AmountField(
                    value = opening,
                    onValueChange = { opening = it },
                    label = "Opening balance",
                    currency = currency,
                    allowNegative = true,
                )
                Text("Icon", style = MaterialTheme.typography.labelLarge)
                IconPicker(selected = icon, onSelect = { icon = it }, icons = AppIcons.accounts, tint = Color(color), perRow = 4)
                Text("Color", style = MaterialTheme.typography.labelLarge)
                ColorPicker(selected = color, onSelect = { color = it }, colors = SwatchColors)
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        Account(
                            id = initial?.id ?: 0,
                            name = name.trim(),
                            icon = icon,
                            color = color,
                            openingBalance = Money.parse(opening) ?: 0L,
                            sortOrder = initial?.sortOrder ?: 0,
                        ),
                    )
                    onDismiss()
                },
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (canDelete) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )

    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete ${initial?.name ?: "account"}?",
            message = if (transactionCount > 0) {
                "This also deletes its $transactionCount transaction${if (transactionCount == 1) "" else "s"}. This can't be undone."
            } else {
                "This can't be undone."
            },
            confirmLabel = "Delete",
            onConfirm = {
                onDelete()
                onDismiss()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

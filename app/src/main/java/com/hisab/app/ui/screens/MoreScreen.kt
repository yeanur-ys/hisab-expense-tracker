package com.hisab.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.hisab.app.AppViewModel
import com.hisab.app.domain.Money
import com.hisab.app.domain.Stats
import com.hisab.app.ui.Routes
import com.hisab.app.ui.components.*
import com.hisab.app.ui.theme.LocalMoneyColors
import com.hisab.app.ui.theme.tabular

@Composable
fun MoreScreen(vm: AppViewModel, nav: NavController) {
    val currency = LocalSettings.current.currency
    val money = LocalMoneyColors.current
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val netWorth = remember(accounts, entries) { Stats.balances(accounts, entries).values.sum() }

    AppScaffold(title = "More") { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard(Modifier.clip(CardShape).clickable { nav.navigate(Routes.ACCOUNTS) }) {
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

            SectionCard {
                MenuRow(Icons.Rounded.AccountBalanceWallet, "Accounts", "Cash, bank and mobile wallets") { nav.navigate(Routes.ACCOUNTS) }
                MenuDivider()
                MenuRow(Icons.Rounded.Category, "Categories", "Add, rename or recolor categories") { nav.navigate(Routes.CATEGORIES) }
                MenuDivider()
                MenuRow(Icons.Rounded.TrackChanges, "Budgets", "Monthly spending limits") { nav.navigate(Routes.BUDGETS) }
                MenuDivider()
                MenuRow(Icons.Rounded.Search, "Search", "Find any transaction") { nav.navigate(Routes.SEARCH) }
                MenuDivider()
                MenuRow(Icons.Rounded.RestoreFromTrash, "Recently deleted", "Restore deleted transactions for 30 days") {
                    nav.navigate(Routes.RECENTLY_DELETED)
                }
            }

            SectionCard {
                MenuRow(Icons.Rounded.Settings, "Settings", "Currency, theme, backup and export") { nav.navigate(Routes.SETTINGS) }
            }
        }
    }
}

@Composable
internal fun MenuDivider() {
    HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
internal fun MenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailing: String? = null,
    showChevron: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, MaterialTheme.colorScheme.primary, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (trailing != null) {
            Text(trailing, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (showChevron) {
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

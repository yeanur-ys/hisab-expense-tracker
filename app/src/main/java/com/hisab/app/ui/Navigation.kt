package com.hisab.app.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.hisab.app.AppViewModel
import android.net.Uri
import com.hisab.app.data.db.EntryType
import com.hisab.app.domain.RangeFilter
import com.hisab.app.ui.screens.AccountsScreen
import com.hisab.app.ui.screens.BudgetsScreen
import com.hisab.app.ui.screens.CalendarScreen
import com.hisab.app.ui.screens.CategoriesScreen
import com.hisab.app.ui.screens.EntryEditorScreen
import com.hisab.app.ui.screens.HomeScreen
import com.hisab.app.ui.screens.MoreScreen
import com.hisab.app.ui.screens.RecentlyDeletedScreen
import com.hisab.app.ui.screens.ReportsScreen
import com.hisab.app.ui.screens.SearchScreen
import com.hisab.app.ui.screens.SettingsScreen
import com.hisab.app.ui.screens.TransactionsScreen

object Routes {
    const val HOME = "home"
    const val CALENDAR = "calendar"
    const val REPORTS = "reports"
    const val MORE = "more"
    const val ACCOUNTS = "accounts"
    const val CATEGORIES = "categories"
    const val BUDGETS = "budgets"
    const val SEARCH = "search"
    const val SETTINGS = "settings"
    const val RECENTLY_DELETED = "recently-deleted"
    const val ENTRY = "entry?id={id}&type={type}&date={date}&account={account}&category={category}"
    const val TRANSACTIONS = "transactions?account={account}&category={category}&range={range}"

    /**
     * Opens the add/edit screen. id = 0 adds a new one; date = -1 means now.
     * [account] and [category] preselect those when adding (-1 = none).
     */
    fun entry(id: Long = 0, type: EntryType = EntryType.EXPENSE, date: Long = -1, account: Long = -1, category: Long = -1) =
        "entry?id=$id&type=${type.name}&date=$date&account=$account&category=$category"

    /**
     * All transactions, or only one payment method's ([account]) or one category's ([category]),
     * starting from [range].
     */
    fun transactions(range: RangeFilter, account: Long = -1, category: Long = -1) =
        "transactions?account=$account&category=$category&range=${Uri.encode(range.encode())}"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Home", Icons.Rounded.Home),
    Tab(Routes.CALENDAR, "Calendar", Icons.Rounded.CalendarMonth),
    Tab(Routes.REPORTS, "Reports", Icons.Rounded.PieChart),
    Tab(Routes.MORE, "More", Icons.Rounded.GridView),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HisabNavigation(vm: AppViewModel) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showTabs = tabs.any { it.route == route }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.navigationBars,
        bottomBar = {
            if (showTabs) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable(Routes.HOME) { HomeScreen(vm, nav) }
            composable(Routes.CALENDAR) { CalendarScreen(vm, nav) }
            composable(Routes.REPORTS) { ReportsScreen(vm, nav) }
            composable(Routes.MORE) { MoreScreen(vm, nav) }
            composable(Routes.ACCOUNTS) { AccountsScreen(vm, nav) }
            composable(Routes.CATEGORIES) { CategoriesScreen(vm, nav) }
            composable(Routes.BUDGETS) { BudgetsScreen(vm, nav) }
            composable(Routes.SEARCH) { SearchScreen(vm, nav) }
            composable(Routes.SETTINGS) { SettingsScreen(vm, nav) }
            composable(Routes.RECENTLY_DELETED) { RecentlyDeletedScreen(vm, nav) }
            composable(
                route = Routes.ENTRY,
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("type") { type = NavType.StringType; defaultValue = EntryType.EXPENSE.name },
                    navArgument("date") { type = NavType.LongType; defaultValue = -1L },
                    navArgument("account") { type = NavType.LongType; defaultValue = -1L },
                    navArgument("category") { type = NavType.LongType; defaultValue = -1L },
                ),
            ) { entry ->
                val args = entry.arguments
                EntryEditorScreen(
                    vm = vm,
                    nav = nav,
                    entryId = args?.getLong("id") ?: 0L,
                    initialType = EntryType.entries.firstOrNull { it.name == args?.getString("type") } ?: EntryType.EXPENSE,
                    initialDate = args?.getLong("date") ?: -1L,
                    initialAccountId = args?.getLong("account") ?: -1L,
                    initialCategoryId = args?.getLong("category") ?: -1L,
                )
            }
            composable(
                route = Routes.TRANSACTIONS,
                arguments = listOf(
                    navArgument("account") { type = NavType.LongType; defaultValue = -1L },
                    navArgument("category") { type = NavType.LongType; defaultValue = -1L },
                    navArgument("range") { type = NavType.StringType; defaultValue = "" },
                ),
            ) { entry ->
                val args = entry.arguments
                TransactionsScreen(
                    vm = vm,
                    nav = nav,
                    accountId = args?.getLong("account") ?: -1L,
                    categoryId = args?.getLong("category") ?: -1L,
                    initialRange = RangeFilter.decode(args?.getString("range")) ?: vm.homeRange.value,
                )
            }
        }
    }
}

package com.hisab.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hisab.app.data.db.Account
import com.hisab.app.data.db.Category
import com.hisab.app.data.db.Entry
import com.hisab.app.data.db.EntryType
import com.hisab.app.data.db.TRASH_DAYS
import com.hisab.app.data.prefs.Settings
import com.hisab.app.domain.Currency
import com.hisab.app.domain.Formats
import com.hisab.app.domain.Money
import com.hisab.app.domain.Quantity
import com.hisab.app.domain.Totals
import com.hisab.app.ui.theme.LocalMoneyColors
import com.hisab.app.ui.theme.tabular
import java.time.LocalDate
import java.time.YearMonth

/** App-wide settings, available to every screen. */
val LocalSettings = staticCompositionLocalOf { Settings() }

val CardShape = RoundedCornerShape(16.dp)

/** Standard screen frame: a flat top bar on the page background. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScaffold(
    title: String = "",
    onBack: (() -> Unit)? = null,
    titleContent: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    if (titleContent != null) {
                        titleContent()
                    } else {
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = floatingActionButton,
        snackbarHost = snackbarHost,
        content = content,
    )
}

/** White (or dark) card with a hairline border, used for every grouped block. */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(content = content)
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp),
    )
}

/** Round tinted icon used for categories and accounts. */
@Composable
fun IconBadge(icon: ImageVector, color: Color, size: Dp = 40.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(size * 0.52f))
    }
}

@Composable
fun MonthSwitcher(month: YearMonth, onChange: (YearMonth) -> Unit, yearOnly: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onChange(if (yearOnly) month.minusYears(1) else month.minusMonths(1)) }) {
            Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous")
        }
        Text(
            text = if (yearOnly) month.year.toString() else month.format(Formats.monthYear),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { onChange(YearMonth.now()) }
                .padding(horizontal = 6.dp, vertical = 4.dp),
        )
        IconButton(onClick = { onChange(if (yearOnly) month.plusYears(1) else month.plusMonths(1)) }) {
            Icon(Icons.Rounded.ChevronRight, contentDescription = "Next")
        }
    }
}

/** Balance with income and expense for a period. */
@Composable
fun SummaryCard(totals: Totals, currency: Currency, label: String = "Net balance") {
    val money = LocalMoneyColors.current
    SectionCard {
        Column(Modifier.padding(20.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(
                Money.format(totals.net, currency),
                style = MaterialTheme.typography.headlineMedium.tabular(),
                color = if (totals.net < 0) money.expense else MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(14.dp))
            Row {
                SummaryFigure("Income", totals.income, money.income, currency, Modifier.weight(1f))
                SummaryFigure("Expense", totals.expense, money.expense, currency, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SummaryFigure(label: String, value: Long, color: Color, currency: Currency, modifier: Modifier) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(2.dp))
        Text(
            Money.format(value, currency),
            style = MaterialTheme.typography.titleMedium.tabular(),
            color = color,
        )
    }
}

/**
 * Amount with sign and color for its type.
 * With [perspectiveAccountId], a transfer shows + or − depending on whether money came into or left that account.
 */
@Composable
fun AmountText(entry: Entry, currency: Currency, modifier: Modifier = Modifier, perspectiveAccountId: Long? = null) {
    val money = LocalMoneyColors.current
    val (prefix, color) = when (entry.type) {
        EntryType.INCOME -> "+" to money.income
        EntryType.EXPENSE -> "-" to money.expense
        EntryType.TRANSFER -> when (perspectiveAccountId) {
            null -> "" to money.transfer
            entry.toAccountId -> "+" to money.transfer
            else -> "-" to money.transfer
        }
    }
    Text(
        text = prefix + Money.format(entry.amount, currency),
        style = MaterialTheme.typography.bodyLarge.tabular(),
        fontWeight = FontWeight.SemiBold,
        color = color,
        modifier = modifier,
        maxLines = 1,
    )
}

/**
 * One transaction. Unit-based entries show "120 × ৳850" under the title.
 * [balanceAfter] adds the account's running balance under the amount.
 */
@Composable
fun EntryRow(
    entry: Entry,
    categories: Map<Long, Category>,
    accounts: Map<Long, Account>,
    currency: Currency,
    onClick: () -> Unit,
    balanceAfter: Long? = null,
    perspectiveAccountId: Long? = null,
) {
    val money = LocalMoneyColors.current
    val category = entry.categoryId?.let { categories[it] }
    val account = accounts[entry.accountId]
    val (icon, tint, title) = when (entry.type) {
        EntryType.TRANSFER -> Triple(AppIcons.transfer, money.transfer, "Transfer")
        else -> Triple(
            AppIcons.category(category?.icon),
            category?.let { Color(it.color) } ?: money.transfer,
            category?.name ?: "Uncategorized",
        )
    }
    val units = if (entry.isUnitBased) "${Quantity.format(entry.quantity)} × ${Money.format(entry.rate, currency)}" else null
    val subtitle = when (entry.type) {
        EntryType.TRANSFER -> listOfNotNull(
            "${account?.name ?: "?"} → ${entry.toAccountId?.let { accounts[it]?.name } ?: "?"}",
            entry.note.ifBlank { null },
        )
        else -> listOfNotNull(units, entry.note.ifBlank { null }, account?.name.takeIf { perspectiveAccountId == null })
    }.joinToString("  ·  ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, tint)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            AmountText(entry, currency, perspectiveAccountId = perspectiveAccountId)
            if (balanceAfter != null) {
                Text(
                    "Bal " + Money.format(balanceAfter, currency),
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** One day's transactions in a card, with the day's net total in the header. */
@Composable
fun DayGroup(
    date: LocalDate,
    entries: List<Entry>,
    categories: Map<Long, Category>,
    accounts: Map<Long, Account>,
    currency: Currency,
    totals: Totals,
    onOpen: (Entry) -> Unit,
    onDelete: ((Entry) -> Unit)? = null,
    balances: Map<Long, Long>? = null,
    perspectiveAccountId: Long? = null,
) {
    val money = LocalMoneyColors.current
    val today = LocalDate.now()
    val label = when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> date.format(if (date.year == today.year) Formats.dayHeader else Formats.dayHeaderWithYear)
    }
    SectionCard {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            if (totals.income > 0) {
                Text(
                    "+" + Money.format(totals.income, currency),
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = money.income,
                )
                Spacer(Modifier.width(10.dp))
            }
            if (totals.expense > 0) {
                Text(
                    "-" + Money.format(totals.expense, currency),
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = money.expense,
                )
            }
        }
        entries.forEach { entry ->
            key(entry.id) {
                val row = @Composable {
                    EntryRow(
                        entry = entry,
                        categories = categories,
                        accounts = accounts,
                        currency = currency,
                        onClick = { onOpen(entry) },
                        balanceAfter = balances?.get(entry.id),
                        perspectiveAccountId = perspectiveAccountId,
                    )
                }
                if (onDelete != null) {
                    SwipeToDelete(onDelete = { onDelete(entry) }) { row() }
                } else {
                    row()
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/**
 * Swipe left to delete. The row springs back and nothing is deleted until the user confirms.
 */
@Composable
fun SwipeToDelete(
    onDelete: () -> Unit,
    title: String = "Delete this transaction?",
    message: String = "It moves to Recently deleted, where you can restore it for $TRASH_DAYS days.",
    content: @Composable () -> Unit,
) {
    var asking by remember { mutableStateOf(false) }
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) asking = true
            false // never dismiss on the swipe itself
        },
    )
    if (asking) {
        ConfirmDialog(
            title = title,
            message = message,
            confirmLabel = "Delete",
            onConfirm = onDelete,
            onDismiss = { asking = false },
        )
    }
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
    ) {
        content()
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, message: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** A tappable field that opens a dropdown list of options. */
@Composable
fun <T> PickerField(
    label: String,
    value: String,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    leadingTint: Color = Color.Unspecified,
    optionIcon: (T) -> ImageVector? = { null },
    optionTint: (T) -> Color = { Color.Unspecified },
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Surface(
            onClick = { open = true },
            shape = RoundedCornerShape(12.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leadingIcon != null) {
                    IconBadge(leadingIcon, if (leadingTint == Color.Unspecified) MaterialTheme.colorScheme.primary else leadingTint, 32.dp)
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                val icon = optionIcon(option)
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        onSelect(option)
                        open = false
                    },
                    leadingIcon = if (icon == null) null else {
                        { Icon(icon, contentDescription = null, tint = optionTint(option)) }
                    },
                )
            }
        }
    }
}

/** Grid of color swatches. */
@Composable
fun ColorPicker(selected: Int, onSelect: (Int) -> Unit, colors: List<Int>, perRow: Int = 8) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        colors.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { c ->
                    val isSelected = c == selected
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(CircleShape)
                            .background(Color(c))
                            .clickable { onSelect(c) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Grid of icons to choose from. */
@Composable
fun IconPicker(selected: String, onSelect: (String) -> Unit, icons: Map<String, ImageVector>, tint: Color, perRow: Int = 6) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        icons.entries.toList().chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (key, icon) ->
                    val isSelected = key == selected
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) tint.copy(alpha = 0.18f) else Color.Transparent)
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) tint else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable { onSelect(key) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            icon,
                            contentDescription = key,
                            tint = if (isSelected) tint else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = {
                onConfirm()
                onDismiss()
            }) {
                Text(
                    confirmLabel,
                    color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Radio-list dialog for picking one option. */
@Composable
fun <T> ChoiceDialog(
    title: String,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            androidx.compose.foundation.lazy.LazyColumn {
                items(options.size) { i ->
                    val option = options[i]
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                onSelect(option)
                                onDismiss()
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == selected, onClick = {
                            onSelect(option)
                            onDismiss()
                        })
                        Spacer(Modifier.width(8.dp))
                        Text(optionLabel(option), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

/** Text field for money amounts; rejects anything that isn't a number with up to 2 decimals. */
@Composable
fun AmountField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    currency: Currency,
    modifier: Modifier = Modifier,
    allowNegative: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { text ->
            val cleaned = text.replace(",", "")
            if (Money.isValidInput(cleaned, allowNegative)) onValueChange(cleaned)
        },
        label = { Text(label) },
        prefix = { Text(currency.symbol) },
        singleLine = true,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = if (allowNegative) {
                androidx.compose.ui.text.input.KeyboardType.Text
            } else {
                androidx.compose.ui.text.input.KeyboardType.Decimal
            },
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth(),
    )
}

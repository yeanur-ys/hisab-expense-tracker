package com.hisab.app.ui.screens

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.hisab.app.AppViewModel
import com.hisab.app.data.db.Category
import com.hisab.app.data.db.Entry
import com.hisab.app.data.db.EntryType
import com.hisab.app.data.db.label
import com.hisab.app.domain.Formats
import com.hisab.app.domain.Money
import com.hisab.app.domain.Quantity
import com.hisab.app.domain.toLocalDateTime
import com.hisab.app.domain.toMillis
import com.hisab.app.ui.Routes
import com.hisab.app.ui.components.*
import com.hisab.app.ui.theme.LocalMoneyColors
import com.hisab.app.ui.theme.tabular
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.math.RoundingMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryEditorScreen(
    vm: AppViewModel,
    nav: NavController,
    entryId: Long,
    initialType: EntryType,
    initialDate: Long,
    initialAccountId: Long = -1L,
    initialCategoryId: Long = -1L,
) {
    val currency = LocalSettings.current.currency
    val money = LocalMoneyColors.current
    val context = LocalContext.current
    val existing = remember(entryId) { vm.entries.value.firstOrNull { it.id == entryId }?.normalized() }
    val allCategories by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()

    var typeName by rememberSaveable { mutableStateOf((existing?.type ?: initialType).name) }
    val type = EntryType.valueOf(typeName)
    // Quantity × rate. A flat amount is quantity 1, so the quantity starts at 1.
    var quantityText by rememberSaveable { mutableStateOf(existing?.let { Quantity.format(it.quantity) } ?: "1") }
    var rateText by rememberSaveable { mutableStateOf(existing?.let { Money.toInput(it.rate) } ?: "") }
    var categoryId by rememberSaveable { mutableStateOf(existing?.categoryId ?: initialCategoryId) }
    var accountId by rememberSaveable { mutableStateOf(existing?.accountId ?: initialAccountId) }
    var calculatorOpen by rememberSaveable { mutableStateOf(false) }
    var calculatorExpr by rememberSaveable { mutableStateOf("") }
    // The category grid stays folded away until the Category field is tapped (or Save finds none chosen).
    var categoriesOpen by rememberSaveable { mutableStateOf(false) }
    var toAccountId by rememberSaveable { mutableStateOf(existing?.toAccountId ?: -1L) }
    var dateMillis by rememberSaveable {
        mutableStateOf(existing?.date ?: initialDate.takeIf { it > 0 } ?: System.currentTimeMillis())
    }
    var note by rememberSaveable { mutableStateOf(existing?.note ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val categories = remember(allCategories, type) { allCategories.filter { it.type == type } }
    val selectedCategory = categories.firstOrNull { it.id == categoryId }
    val fromAccount = accounts.firstOrNull { it.id == accountId } ?: accounts.firstOrNull()
    val toAccount = accounts.firstOrNull { it.id == toAccountId && it.id != fromAccount?.id }
        ?: accounts.firstOrNull { it.id != fromAccount?.id }

    val isTransfer = type == EntryType.TRANSFER
    val quantity = if (isTransfer) 1.0 else Quantity.parse(quantityText)
    val rate = Money.parse(rateText)
    val total = if (quantity != null && rate != null) Money.multiply(quantity, rate) else null

    val rateFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { if (existing == null) rateFocus.requestFocus() }

    fun openCalculator(startWith: String) {
        focusManager.clearFocus()
        calculatorExpr = startWith
        calculatorOpen = true
    }

    fun save() {
        val amount = total
        error = when {
            !isTransfer && (quantity == null || quantity <= 0.0) -> "Enter a quantity (use 1 for a flat amount)"
            rate == null || rate <= 0 -> if (isTransfer) "Enter an amount" else "Enter a rate"
            amount == null -> "That total is too large"
            amount <= 0 -> "The total must be more than zero"
            type != EntryType.TRANSFER && selectedCategory == null -> CHOOSE_CATEGORY
            fromAccount == null -> "Add an account first"
            type == EntryType.TRANSFER && (toAccount == null || toAccount.id == fromAccount?.id) ->
                "Choose two different accounts"
            else -> null
        }
        if (error == CHOOSE_CATEGORY) categoriesOpen = true
        if (error != null || amount == null || rate == null || quantity == null || fromAccount == null) return
        vm.saveEntry(
            Entry(
                id = existing?.id ?: 0,
                type = type,
                amount = amount,
                quantity = quantity,
                rate = rate,
                categoryId = if (type == EntryType.TRANSFER) null else selectedCategory?.id,
                accountId = fromAccount.id,
                toAccountId = if (type == EntryType.TRANSFER) toAccount?.id else null,
                date = dateMillis,
                note = note.trim(),
            ),
        )
        nav.popBackStack()
    }

    AppScaffold(
        title = if (existing == null) "New transaction" else "Edit transaction",
        onBack = { nav.popBackStack() },
        actions = {
            if (existing != null) {
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete")
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding(),
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
            ) {
                val dateTime = dateMillis.toLocalDateTime()
                val is24h = DateFormat.is24HourFormat(context)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DateTimeButton(
                        icon = Icons.Rounded.Event,
                        text = dateTime.toLocalDate().format(Formats.fullDate),
                        onClick = { showDatePicker = true },
                        modifier = Modifier.weight(1.4f),
                    )
                    DateTimeButton(
                        icon = Icons.Rounded.Schedule,
                        text = dateTime.toLocalTime().format(if (is24h) Formats.time24 else Formats.time12),
                        onClick = { showTimePicker = true },
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(12.dp))

                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    EntryType.entries.forEachIndexed { index, t ->
                        SegmentedButton(
                            selected = type == t,
                            onClick = {
                                typeName = t.name
                                error = null
                            },
                            shape = SegmentedButtonDefaults.itemShape(index, EntryType.entries.size),
                            icon = {},
                        ) { Text(t.label) }
                    }
                }

                Spacer(Modifier.height(20.dp))

                val amountColor = when (type) {
                    EntryType.INCOME -> money.income
                    EntryType.EXPENSE -> money.expense
                    EntryType.TRANSFER -> MaterialTheme.colorScheme.onSurface
                }

                // Total = quantity × rate, worked out as you type.
                if (!isTransfer) {
                    TotalDisplay(
                        total = total,
                        quantity = quantity,
                        rate = rate,
                        color = amountColor,
                        currency = currency,
                    )
                    Spacer(Modifier.height(12.dp))
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!isTransfer) {
                        OutlinedTextField(
                            value = quantityText,
                            onValueChange = { text ->
                                val cleaned = text.replace(",", "")
                                if (Quantity.isValidInput(cleaned)) {
                                    quantityText = cleaned
                                    error = null
                                }
                            },
                            label = { Text("Quantity") },
                            placeholder = { Text("1") },
                            textStyle = MaterialTheme.typography.titleMedium.tabular(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                            trailingIcon = { CalculatorIcon { openCalculator(quantityText) } },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(0.85f),
                        )
                        Text(
                            "×",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = { text ->
                            val cleaned = text.replace(",", "")
                            if (Money.isValidInput(cleaned)) {
                                rateText = cleaned
                                error = null
                            }
                        },
                        label = { Text(if (isTransfer) "Amount" else "Rate") },
                        prefix = { Text(currency.symbol, color = if (isTransfer) amountColor else MaterialTheme.colorScheme.onSurfaceVariant) },
                        placeholder = { Text("0", style = MaterialTheme.typography.titleMedium.tabular()) },
                        textStyle = (if (isTransfer) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium)
                            .tabular().copy(color = if (isTransfer) amountColor else MaterialTheme.colorScheme.onSurface),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                        trailingIcon = { CalculatorIcon { openCalculator(rateText) } },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(if (isTransfer) 1f else 1.15f).focusRequester(rateFocus),
                    )
                }

                // Built-in calculator. Results go straight into Quantity or Rate.
                TextButton(
                    onClick = {
                        if (calculatorOpen) calculatorOpen = false else openCalculator("")
                    },
                    contentPadding = PaddingValues(horizontal = 4.dp),
                ) {
                    Icon(Icons.Rounded.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (calculatorOpen) "Hide calculator" else "Calculator")
                }
                AnimatedVisibility(visible = calculatorOpen) {
                    val targets = buildList {
                        if (!isTransfer) {
                            add(
                                CalculatorTarget("Use as quantity") { value ->
                                    if (value.signum() < 0) {
                                        error = "Quantity can't be negative"
                                    } else {
                                        quantityText = Quantity.format(value.toDouble())
                                        error = null
                                    }
                                },
                            )
                        }
                        add(
                            CalculatorTarget(if (isTransfer) "Use as amount" else "Use as rate") { value ->
                                val minor = Money.parse(value.setScale(2, RoundingMode.HALF_UP).toPlainString())
                                if (minor == null || minor < 0) {
                                    error = "That number can't be used as an amount"
                                } else {
                                    rateText = Money.toInput(minor)
                                    error = null
                                }
                            },
                        )
                    }
                    CalculatorPad(
                        expression = calculatorExpr,
                        onExpressionChange = { calculatorExpr = it },
                        targets = targets,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }

                Spacer(Modifier.height(8.dp))

                // Account and category side by side; the category grid opens only when asked for.
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isTransfer) {
                        AccountPicker("From", fromAccount, accounts, Modifier.weight(1f)) { accountId = it.id }
                        AccountPicker("To", toAccount, accounts.filter { it.id != fromAccount?.id }, Modifier.weight(1f)) {
                            toAccountId = it.id
                        }
                    } else {
                        AccountPicker("Account", fromAccount, accounts, Modifier.weight(1f)) { accountId = it.id }
                        CategoryField(
                            selected = selectedCategory,
                            open = categoriesOpen,
                            onToggle = {
                                focusManager.clearFocus()
                                categoriesOpen = !categoriesOpen
                            },
                            isError = error == CHOOSE_CATEGORY,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                AnimatedVisibility(visible = !isTransfer && categoriesOpen) {
                    Box(Modifier.padding(top = 12.dp)) {
                        CategoryGrid(
                            categories = categories,
                            selectedId = selectedCategory?.id,
                            onSelect = {
                                categoryId = it.id
                                categoriesOpen = false
                                error = null
                            },
                            onManage = { nav.navigate(Routes.CATEGORIES) },
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note") },
                    placeholder = { Text(if (isTransfer) "Optional" else "e.g. 120 Ton contract, 8 hours, night shift, trip") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(16.dp))
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.padding(16.dp)) {
                error?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                Button(
                    onClick = { save() },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Text(if (existing == null) "Save" else "Save changes")
                }
            }
        }
    }

    if (showDatePicker) {
        val current = dateMillis.toLocalDateTime()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = current.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { utc ->
                        val day = Instant.ofEpochMilli(utc).atZone(ZoneOffset.UTC).toLocalDate()
                        dateMillis = LocalDateTime.of(day, current.toLocalTime()).toMillis()
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = state)
        }
    }

    if (showTimePicker) {
        val current = dateMillis.toLocalDateTime()
        val state = rememberTimePickerState(
            initialHour = current.hour,
            initialMinute = current.minute,
            is24Hour = DateFormat.is24HourFormat(context),
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dateMillis = LocalDateTime.of(current.toLocalDate(), LocalTime.of(state.hour, state.minute)).toMillis()
                    showTimePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel") } },
            text = { TimePicker(state = state) },
        )
    }

    if (confirmDelete && existing != null) {
        ConfirmDialog(
            title = "Delete transaction?",
            message = "It moves to Recently deleted (in More), where you can restore it for 30 days.",
            confirmLabel = "Delete",
            onConfirm = {
                vm.deleteEntry(existing)
                nav.popBackStack()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

private const val CHOOSE_CATEGORY = "Choose a category"

@Composable
private fun AccountPicker(
    label: String,
    selected: com.hisab.app.data.db.Account?,
    accounts: List<com.hisab.app.data.db.Account>,
    modifier: Modifier = Modifier,
    onSelect: (com.hisab.app.data.db.Account) -> Unit,
) {
    PickerField(
        label = label,
        modifier = modifier,
        value = selected?.name ?: "No account",
        options = accounts,
        optionLabel = { it.name },
        onSelect = onSelect,
        leadingIcon = AppIcons.account(selected?.icon),
        leadingTint = selected?.let { Color(it.color) } ?: Color.Unspecified,
        optionIcon = { AppIcons.account(it.icon) },
        optionTint = { Color(it.color) },
    )
}

@Composable
private fun DateTimeButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
        modifier = modifier,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Four-column grid of categories with an "Edit" tile at the end. */
@Composable
private fun CategoryGrid(
    categories: List<Category>,
    selectedId: Long?,
    onSelect: (Category) -> Unit,
    onManage: () -> Unit,
) {
    val cells: List<Category?> = categories + listOf(null)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        cells.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { category ->
                    Box(Modifier.weight(1f)) {
                        if (category == null) {
                            CategoryTile(
                                name = "Edit",
                                icon = Icons.Rounded.Edit,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                selected = false,
                                onClick = onManage,
                            )
                        } else {
                            CategoryTile(
                                name = category.name,
                                icon = AppIcons.category(category.icon),
                                color = Color(category.color),
                                selected = category.id == selectedId,
                                onClick = { onSelect(category) },
                            )
                        }
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CategoryTile(
    name: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) color.copy(alpha = 0.12f) else Color.Transparent)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) color else MaterialTheme.colorScheme.outlineVariant,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconBadge(icon, color, 36.dp)
        Spacer(Modifier.height(6.dp))
        Text(
            name,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Big total at the top: "৳1,02,000" with "120 × ৳850" underneath. */
@Composable
private fun TotalDisplay(
    total: Long?,
    quantity: Double?,
    rate: Long?,
    color: Color,
    currency: com.hisab.app.domain.Currency,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = color.copy(alpha = 0.08f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text("Total", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                Money.format(total ?: 0L, currency),
                style = MaterialTheme.typography.headlineMedium.tabular(),
                color = color,
                maxLines = 1,
            )
            val breakdown = if (quantity != null && rate != null) {
                "${Quantity.format(quantity)} × ${Money.format(rate, currency)}"
            } else {
                "Quantity × Rate"
            }
            Text(breakdown, style = MaterialTheme.typography.bodySmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CalculatorIcon(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.Rounded.Calculate, contentDescription = "Calculator", tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Looks like the account picker; tapping it folds the category grid open or closed. */
@Composable
private fun CategoryField(
    selected: Category?,
    open: Boolean,
    onToggle: () -> Unit,
    isError: Boolean,
    modifier: Modifier = Modifier,
) {
    val borderColor = when {
        isError -> MaterialTheme.colorScheme.error
        open -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline
    }
    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(12.dp),
        color = Color.Transparent,
        border = BorderStroke(if (open) 1.5.dp else 1.dp, borderColor),
        modifier = modifier,
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBadge(
                AppIcons.category(selected?.icon),
                selected?.let { Color(it.color) } ?: MaterialTheme.colorScheme.onSurfaceVariant,
                32.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Category", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    selected?.name ?: "Choose",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (selected == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (open) "Hide categories" else "Show categories",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

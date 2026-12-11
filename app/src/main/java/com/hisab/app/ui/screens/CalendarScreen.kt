package com.hisab.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.hisab.app.AppViewModel
import com.hisab.app.domain.Currency
import com.hisab.app.domain.Money
import com.hisab.app.domain.Stats
import com.hisab.app.domain.Totals
import com.hisab.app.domain.toLocalDate
import com.hisab.app.domain.toMillis
import com.hisab.app.ui.Routes
import com.hisab.app.ui.components.*
import com.hisab.app.ui.theme.LocalMoneyColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.Locale
import java.time.format.TextStyle as DateTextStyle

@Composable
fun CalendarScreen(vm: AppViewModel, nav: NavController) {
    val settings = LocalSettings.current
    val currency = settings.currency
    val month by vm.month.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val categories by vm.categoryMap.collectAsStateWithLifecycle()
    val accounts by vm.accountMap.collectAsStateWithLifecycle()

    var selectedDay by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    val selected = LocalDate.ofEpochDay(selectedDay).let { d ->
        when {
            YearMonth.from(d) == month -> d
            month == YearMonth.now() -> LocalDate.now()
            else -> month.atDay(1)
        }
    }

    val monthEntries = remember(entries, month) { Stats.inMonth(entries, month) }
    val byDay = remember(monthEntries) { monthEntries.groupBy { it.date.toLocalDate() } }
    val dayTotals = remember(byDay) { byDay.mapValues { Stats.totals(it.value) } }
    val dayEntries = byDay[selected].orEmpty()

    AppScaffold(
        titleContent = { MonthSwitcher(month, vm::setMonth) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    val now = LocalDateTime.now()
                    val millis = if (selected == now.toLocalDate()) -1L else selected.atTime(now.toLocalTime()).toMillis()
                    nav.navigate(Routes.entry(date = millis))
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add transaction")
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard {
                    Column(Modifier.padding(horizontal = 8.dp, vertical = 12.dp)) {
                        WeekdayHeader(settings.weekStart)
                        Spacer(Modifier.height(4.dp))
                        MonthGrid(
                            month = month,
                            weekStart = settings.weekStart,
                            totals = dayTotals,
                            selected = selected,
                            currency = currency,
                            onSelect = { selectedDay = it.toEpochDay() },
                        )
                    }
                }
            }
            item {
                SummaryCard(Stats.totals(monthEntries), currency)
            }
            if (dayEntries.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.EventAvailable,
                        title = "Nothing on this day",
                        message = "Tap + to add a transaction for ${selected.format(com.hisab.app.domain.Formats.dayHeader)}.",
                    )
                }
            } else {
                item {
                    DayGroup(
                        date = selected,
                        entries = dayEntries,
                        categories = categories,
                        accounts = accounts,
                        currency = currency,
                        totals = dayTotals[selected] ?: Totals(),
                        onOpen = { nav.navigate(Routes.entry(id = it.id)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun WeekdayHeader(weekStart: DayOfWeek) {
    Row(Modifier.fillMaxWidth()) {
        for (i in 0 until 7) {
            val day = weekStart.plus(i.toLong())
            Text(
                text = day.getDisplayName(DateTextStyle.SHORT, Locale.getDefault()),
                style = MaterialTheme.typography.labelSmall,
                color = if (day == DayOfWeek.FRIDAY) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    weekStart: DayOfWeek,
    totals: Map<LocalDate, Totals>,
    selected: LocalDate,
    currency: Currency,
    onSelect: (LocalDate) -> Unit,
) {
    val first = month.atDay(1)
    val offset = (first.dayOfWeek.value - weekStart.value + 7) % 7
    val days = month.lengthOfMonth()
    val rows = (offset + days + 6) / 7
    val today = LocalDate.now()

    Column {
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (c in 0 until 7) {
                    val dayNumber = r * 7 + c - offset + 1
                    Box(Modifier.weight(1f).height(58.dp), contentAlignment = Alignment.TopCenter) {
                        if (dayNumber in 1..days) {
                            val date = month.atDay(dayNumber)
                            DayCell(
                                date = date,
                                totals = totals[date],
                                isSelected = date == selected,
                                isToday = date == today,
                                currency = currency,
                                onClick = { onSelect(date) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    totals: Totals?,
    isSelected: Boolean,
    isToday: Boolean,
    currency: Currency,
    onClick: () -> Unit,
) {
    val money = LocalMoneyColors.current
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(2.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) scheme.primaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .then(if (isToday) Modifier.border(1.dp, scheme.primary, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (isSelected || isToday) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isSelected || isToday) scheme.primary else scheme.onSurface,
            )
        }
        val small = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp)
        if (totals != null && totals.income > 0) {
            Text(Money.compact(totals.income, currency), style = small, color = money.income, maxLines = 1)
        }
        if (totals != null && totals.expense > 0) {
            Text(Money.compact(totals.expense, currency), style = small, color = money.expense, maxLines = 1)
        }
    }
}

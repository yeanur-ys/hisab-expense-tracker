package com.hisab.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hisab.app.domain.RangeFilter
import com.hisab.app.domain.RangeMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * "‹ December 2026 ›". Arrows step through days, weeks, months or years.
 * Tapping the label jumps back to the current period, or reopens the date picker for a custom range.
 */
@Composable
fun RangeSwitcher(filter: RangeFilter, onChange: (RangeFilter) -> Unit, modifier: Modifier = Modifier) {
    val weekStart = LocalSettings.current.weekStart
    var picking by remember { mutableStateOf(false) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (filter.canShift) {
            IconButton(onClick = { onChange(filter.shift(-1)) }) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous")
            }
        }
        Row(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable {
                    when (filter.mode) {
                        RangeMode.CUSTOM -> picking = true
                        RangeMode.ALL -> Unit
                        else -> onChange(filter.copy(anchor = LocalDate.now()))
                    }
                }
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (filter.mode == RangeMode.CUSTOM) {
                Icon(Icons.Rounded.DateRange, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                filter.label(weekStart),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (filter.canShift) {
            IconButton(onClick = { onChange(filter.shift(1)) }) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = "Next")
            }
        }
    }
    if (picking) {
        CustomRangeDialog(
            initial = filter,
            onConfirm = { start, end -> onChange(RangeFilter.custom(start, end)) },
            onDismiss = { picking = false },
        )
    }
}

/** Daily · Weekly · Monthly · Yearly · All time · Custom. Choosing Custom opens a date-range picker. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RangeModeChips(
    filter: RangeFilter,
    onChange: (RangeFilter) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    var picking by remember { mutableStateOf(false) }
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(RangeMode.entries.size) { i ->
            val mode = RangeMode.entries[i]
            FilterChip(
                selected = filter.mode == mode,
                onClick = {
                    if (mode == RangeMode.CUSTOM) {
                        picking = true
                    } else if (filter.mode != mode) {
                        onChange(filter.withMode(mode))
                    }
                },
                label = { Text(mode.label) },
                leadingIcon = if (mode == RangeMode.CUSTOM) {
                    { Icon(Icons.Rounded.DateRange, contentDescription = null, modifier = Modifier.size(18.dp)) }
                } else {
                    null
                },
            )
        }
    }
    if (picking) {
        CustomRangeDialog(
            initial = filter,
            onConfirm = { start, end -> onChange(RangeFilter.custom(start, end)) },
            onDismiss = { picking = false },
        )
    }
}

/** Chips plus the switcher, for screens whose top bar already shows a title. */
@Composable
fun RangeBar(filter: RangeFilter, onChange: (RangeFilter) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        RangeModeChips(filter, onChange, contentPadding = PaddingValues(horizontal = 16.dp))
        Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) {
            RangeSwitcher(filter, onChange)
        }
    }
}

/** Start date to end date picker. Both days are included in the range. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomRangeDialog(
    initial: RangeFilter,
    onConfirm: (LocalDate, LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val weekStart = LocalSettings.current.weekStart
    val bounds = initial.bounds(weekStart)
    val today = LocalDate.now()
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = (bounds?.start ?: today.withDayOfMonth(1)).utcMillis(),
        initialSelectedEndDateMillis = (bounds?.lastDay ?: today).utcMillis(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedStartDateMillis != null,
                onClick = {
                    val start = state.selectedStartDateMillis?.utcDate()
                    if (start != null) {
                        // A single tapped day counts as a one-day range.
                        val end = state.selectedEndDateMillis?.utcDate() ?: start
                        onConfirm(start, end)
                    }
                    onDismiss()
                },
            ) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DateRangePicker(
            state = state,
            title = {
                Text(
                    "Choose start and end date",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
                )
            },
            showModeToggle = true,
            modifier = Modifier.weight(1f),
        )
    }
}

// Material date pickers work in UTC midnight millis.
private fun LocalDate.utcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.utcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

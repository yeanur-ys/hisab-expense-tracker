package com.hisab.app.domain

import com.hisab.app.data.db.Entry
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

/** How a date range is chosen. */
enum class RangeMode(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly"),
    ALL("All time"),
    CUSTOM("Custom"),
}

/** A resolved range of whole days: [start] inclusive to [endExclusive] exclusive. */
data class DayBounds(val start: LocalDate, val endExclusive: LocalDate) {
    val lastDay: LocalDate get() = endExclusive.minusDays(1)
    val startMillis: Long get() = start.startMillis()
    val endMillis: Long get() = endExclusive.startMillis()
    fun contains(millis: Long): Boolean = millis >= startMillis && millis < endMillis
    fun contains(date: LocalDate): Boolean = !date.isBefore(start) && date.isBefore(endExclusive)
}

/**
 * The date filter used everywhere: Home, All transactions, account and category views,
 * Reports, and every exporter.
 *
 * [anchor] picks which day/week/month/year is shown; the arrows move it.
 * [customStart] and [customEnd] are both inclusive and only used in CUSTOM mode.
 */
data class RangeFilter(
    val mode: RangeMode = RangeMode.MONTHLY,
    val anchor: LocalDate = LocalDate.now(),
    val customStart: LocalDate? = null,
    val customEnd: LocalDate? = null,
) {
    fun bounds(weekStart: DayOfWeek): DayBounds? =
        DateFilter.bounds(mode, customStart, customEnd, weekStart, anchor)

    /** Moves one day/week/month/year back (negative) or forward (positive). */
    fun shift(steps: Long): RangeFilter = when (mode) {
        RangeMode.DAILY -> copy(anchor = anchor.plusDays(steps))
        RangeMode.WEEKLY -> copy(anchor = anchor.plusWeeks(steps))
        RangeMode.MONTHLY -> copy(anchor = anchor.plusMonths(steps))
        RangeMode.YEARLY -> copy(anchor = anchor.plusYears(steps))
        RangeMode.ALL, RangeMode.CUSTOM -> this
    }

    val canShift: Boolean get() = mode != RangeMode.ALL && mode != RangeMode.CUSTOM

    /** True when the range is the current day/week/month/year. */
    fun isCurrent(weekStart: DayOfWeek, today: LocalDate = LocalDate.now()): Boolean =
        !canShift || withMode(mode, today).bounds(weekStart) == bounds(weekStart)

    fun withMode(newMode: RangeMode, today: LocalDate = LocalDate.now()): RangeFilter =
        copy(mode = newMode, anchor = today)

    /** Short text for the switcher: "Today", "December 2026", "29 Nov – 5 Dec 2026". */
    fun label(weekStart: DayOfWeek, today: LocalDate = LocalDate.now()): String {
        val b = bounds(weekStart) ?: return "All time"
        return when (mode) {
            RangeMode.DAILY -> when (anchor) {
                today -> "Today"
                today.minusDays(1) -> "Yesterday"
                else -> anchor.format(if (anchor.year == today.year) Formats.dayHeader else Formats.dayHeaderWithYear)
            }
            RangeMode.MONTHLY -> anchor.format(Formats.monthYear)
            RangeMode.YEARLY -> anchor.year.toString()
            RangeMode.WEEKLY, RangeMode.CUSTOM -> spanText(b.start, b.lastDay)
            RangeMode.ALL -> "All time"
        }
    }

    /** Full, unambiguous text for report headers: "1 Dec 2026 – 31 Dec 2026". */
    fun describe(weekStart: DayOfWeek, earliest: LocalDate? = null): String {
        val b = bounds(weekStart)
        return when {
            b != null -> "${b.start.format(Formats.shortDate)} – ${b.lastDay.format(Formats.shortDate)}"
            earliest != null -> "${earliest.format(Formats.shortDate)} – ${LocalDate.now().format(Formats.shortDate)} (all time)"
            else -> "All time"
        }
    }

    /** Compact text form, used to pass a filter between screens and to survive rotation. */
    fun encode(): String = listOf(
        mode.name,
        anchor.toEpochDay().toString(),
        customStart?.toEpochDay()?.toString() ?: "",
        customEnd?.toEpochDay()?.toString() ?: "",
    ).joinToString("|")

    companion object {
        fun decode(text: String?): RangeFilter? {
            val parts = text?.split("|") ?: return null
            if (parts.size != 4) return null
            val mode = RangeMode.entries.firstOrNull { it.name == parts[0] } ?: return null
            val anchor = parts[1].toLongOrNull()?.let(LocalDate::ofEpochDay) ?: return null
            return RangeFilter(
                mode = mode,
                anchor = anchor,
                customStart = parts[2].toLongOrNull()?.let(LocalDate::ofEpochDay),
                customEnd = parts[3].toLongOrNull()?.let(LocalDate::ofEpochDay),
            )
        }

        fun custom(start: LocalDate, end: LocalDate): RangeFilter {
            val (a, b) = if (end.isBefore(start)) end to start else start to end
            return RangeFilter(RangeMode.CUSTOM, anchor = b, customStart = a, customEnd = b)
        }

        private val dayMonth: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM")

        internal fun spanText(start: LocalDate, end: LocalDate): String = when {
            start == end -> start.format(Formats.shortDate)
            start.year == end.year -> "${start.format(dayMonth)} – ${end.format(Formats.shortDate)}"
            else -> "${start.format(Formats.shortDate)} – ${end.format(Formats.shortDate)}"
        }
    }
}

object DateFilter {

    /**
     * Resolves a filter to whole days. Returns null for all time.
     * A weekly range starts on [weekStartDay] (from Settings) and covers 7 days.
     * A custom range includes both [customStart] and [customEnd]; if either is missing it means all time.
     */
    fun bounds(
        filterMode: RangeMode,
        customStart: LocalDate?,
        customEnd: LocalDate?,
        weekStartDay: DayOfWeek,
        anchor: LocalDate = LocalDate.now(),
    ): DayBounds? = when (filterMode) {
        RangeMode.DAILY -> DayBounds(anchor, anchor.plusDays(1))
        RangeMode.WEEKLY -> {
            val start = anchor.with(TemporalAdjusters.previousOrSame(weekStartDay))
            DayBounds(start, start.plusDays(7))
        }
        RangeMode.MONTHLY -> {
            val start = anchor.withDayOfMonth(1)
            DayBounds(start, start.plusMonths(1))
        }
        RangeMode.YEARLY -> {
            val start = anchor.withDayOfYear(1)
            DayBounds(start, start.plusYears(1))
        }
        RangeMode.ALL -> null
        RangeMode.CUSTOM -> {
            if (customStart == null || customEnd == null) {
                null
            } else {
                val (a, b) = if (customEnd.isBefore(customStart)) customEnd to customStart else customStart to customEnd
                DayBounds(a, b.plusDays(1))
            }
        }
    }

    /** The one filtering function every screen and export goes through. */
    fun filterTransactionsByRange(
        transactions: List<Entry>,
        filterMode: RangeMode,
        customStart: LocalDate?,
        customEnd: LocalDate?,
        weekStartDay: DayOfWeek,
        anchor: LocalDate = LocalDate.now(),
    ): List<Entry> {
        val b = bounds(filterMode, customStart, customEnd, weekStartDay, anchor) ?: return transactions
        val start = b.startMillis
        val end = b.endMillis
        return transactions.filter { it.date >= start && it.date < end }
    }

    fun filterTransactionsByRange(transactions: List<Entry>, filter: RangeFilter, weekStartDay: DayOfWeek): List<Entry> =
        filterTransactionsByRange(transactions, filter.mode, filter.customStart, filter.customEnd, weekStartDay, filter.anchor)
}

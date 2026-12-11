package com.hisab.app.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val zone: ZoneId get() = ZoneId.systemDefault()

fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()

fun Long.toLocalDateTime(): LocalDateTime = Instant.ofEpochMilli(this).atZone(zone).toLocalDateTime()

fun LocalDate.startMillis(): Long = atStartOfDay(zone).toInstant().toEpochMilli()

fun LocalDateTime.toMillis(): Long = atZone(zone).toInstant().toEpochMilli()

fun YearMonth.startMillis(): Long = atDay(1).startMillis()

fun YearMonth.endMillis(): Long = plusMonths(1).atDay(1).startMillis()

object Formats {
    val monthYear: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy")
    val dayHeader: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM")
    val dayHeaderWithYear: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")
    val fullDate: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")
    val shortDate: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")
    val time12: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")
    val time24: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    val fileStamp: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
}

/** Quick presets used by Search and Settings → Export. They resolve through [DateFilter]. */
enum class Period(val label: String) {
    THIS_MONTH("This month"),
    LAST_MONTH("Last month"),
    LAST_3_MONTHS("Last 3 months"),
    THIS_YEAR("This year"),
    LAST_YEAR("Last year"),
    ALL("All time");

    fun toFilter(today: LocalDate = LocalDate.now()): RangeFilter = when (this) {
        THIS_MONTH -> RangeFilter(RangeMode.MONTHLY, today)
        LAST_MONTH -> RangeFilter(RangeMode.MONTHLY, today.minusMonths(1))
        LAST_3_MONTHS -> RangeFilter.custom(today.minusMonths(2).withDayOfMonth(1), YearMonth.from(today).atEndOfMonth())
        THIS_YEAR -> RangeFilter(RangeMode.YEARLY, today)
        LAST_YEAR -> RangeFilter(RangeMode.YEARLY, today.minusYears(1))
        ALL -> RangeFilter(RangeMode.ALL, today)
    }

    fun contains(millis: Long): Boolean =
        toFilter().bounds(java.time.DayOfWeek.MONDAY)?.contains(millis) ?: true
}

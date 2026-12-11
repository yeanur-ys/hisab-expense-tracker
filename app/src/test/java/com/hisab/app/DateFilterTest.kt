package com.hisab.app

import com.hisab.app.data.db.Entry
import com.hisab.app.data.db.EntryType
import com.hisab.app.domain.DateFilter
import com.hisab.app.domain.Period
import com.hisab.app.domain.RangeFilter
import com.hisab.app.domain.RangeMode
import com.hisab.app.domain.toMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

class DateFilterTest {
    // Wednesday 2 December 2026
    private val wed = LocalDate.of(2026, 12, 2)

    private fun at(date: LocalDate, hour: Int = 12, minute: Int = 0) = date.atTime(hour, minute).toMillis()
    private fun entry(id: Long, millis: Long) = Entry(id = id, type = EntryType.EXPENSE, amount = 100, accountId = 1, date = millis)

    @Test fun everyWeekStartDayWorks() {
        // For each of the 7 possible first days, the week containing Wednesday starts on or before it.
        val expectedStart = mapOf(
            DayOfWeek.SATURDAY to LocalDate.of(2026, 11, 28),
            DayOfWeek.SUNDAY to LocalDate.of(2026, 11, 29),
            DayOfWeek.MONDAY to LocalDate.of(2026, 11, 30),
            DayOfWeek.TUESDAY to LocalDate.of(2026, 12, 1),
            DayOfWeek.WEDNESDAY to LocalDate.of(2026, 12, 2),
            DayOfWeek.THURSDAY to LocalDate.of(2026, 11, 26),
            DayOfWeek.FRIDAY to LocalDate.of(2026, 11, 27),
        )
        expectedStart.forEach { (day, start) ->
            val b = DateFilter.bounds(RangeMode.WEEKLY, null, null, day, wed)!!
            assertEquals("week starting $day", start, b.start)
            assertEquals(start.plusDays(7), b.endExclusive)
        }
    }

    @Test fun weeklyFilterRespectsThursdayStart() {
        val entries = listOf(
            entry(1, at(LocalDate.of(2026, 11, 25), 23, 59)), // Wed before: outside
            entry(2, at(LocalDate.of(2026, 11, 26), 0, 0)),   // Thu: first moment of the week
            entry(3, at(LocalDate.of(2026, 12, 2))),          // Wed: inside
            entry(4, at(LocalDate.of(2026, 12, 3), 0, 0)),    // next Thu: outside
        )
        val result = DateFilter.filterTransactionsByRange(entries, RangeMode.WEEKLY, null, null, DayOfWeek.THURSDAY, wed)
        assertEquals(listOf(2L, 3L), result.map { it.id })
    }

    @Test fun dailyMonthlyYearly() {
        assertEquals(wed, DateFilter.bounds(RangeMode.DAILY, null, null, DayOfWeek.SATURDAY, wed)!!.start)
        val m = DateFilter.bounds(RangeMode.MONTHLY, null, null, DayOfWeek.SATURDAY, wed)!!
        assertEquals(LocalDate.of(2026, 12, 1), m.start)
        assertEquals(LocalDate.of(2027, 1, 1), m.endExclusive)
        val y = DateFilter.bounds(RangeMode.YEARLY, null, null, DayOfWeek.SATURDAY, wed)!!
        assertEquals(LocalDate.of(2026, 1, 1), y.start)
        assertEquals(LocalDate.of(2026, 12, 31), y.lastDay)
        assertNull(DateFilter.bounds(RangeMode.ALL, null, null, DayOfWeek.SATURDAY, wed))
    }

    @Test fun customRangeIncludesBothEndDays() {
        val entries = listOf(
            entry(1, at(LocalDate.of(2026, 11, 30), 23, 59)),
            entry(2, at(LocalDate.of(2026, 12, 1), 0, 0)),
            entry(3, at(LocalDate.of(2026, 12, 15), 23, 59)),
            entry(4, at(LocalDate.of(2026, 12, 16), 0, 0)),
        )
        val result = DateFilter.filterTransactionsByRange(
            entries, RangeMode.CUSTOM, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 15), DayOfWeek.SATURDAY,
        )
        assertEquals(listOf(2L, 3L), result.map { it.id })
    }

    @Test fun customRangeAcceptsDatesInEitherOrder() {
        val f = RangeFilter.custom(LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 1))
        assertEquals(LocalDate.of(2026, 12, 1), f.customStart)
        assertEquals(LocalDate.of(2026, 12, 15), f.customEnd)
    }

    @Test fun allTimeKeepsEverything() {
        val entries = listOf(entry(1, at(LocalDate.of(1999, 1, 1))), entry(2, at(LocalDate.of(2030, 1, 1))))
        assertEquals(2, DateFilter.filterTransactionsByRange(entries, RangeMode.ALL, null, null, DayOfWeek.MONDAY).size)
    }

    @Test fun shiftingMovesByOnePeriod() {
        assertEquals(LocalDate.of(2026, 11, 2), RangeFilter(RangeMode.MONTHLY, wed).shift(-1).anchor)
        assertEquals(LocalDate.of(2026, 12, 9), RangeFilter(RangeMode.WEEKLY, wed).shift(1).anchor)
        assertEquals(LocalDate.of(2025, 12, 2), RangeFilter(RangeMode.YEARLY, wed).shift(-1).anchor)
        val custom = RangeFilter.custom(wed, wed)
        assertEquals(custom, custom.shift(1))
    }

    @Test fun labels() {
        val sat = DayOfWeek.SATURDAY
        assertEquals("December 2026", RangeFilter(RangeMode.MONTHLY, wed).label(sat, wed))
        assertEquals("2026", RangeFilter(RangeMode.YEARLY, wed).label(sat, wed))
        assertEquals("Today", RangeFilter(RangeMode.DAILY, wed).label(sat, wed))
        assertEquals("28 Nov – 4 Dec 2026", RangeFilter(RangeMode.WEEKLY, wed).label(sat, wed))
        assertEquals("1 Dec 2026 – 31 Dec 2026", RangeFilter(RangeMode.MONTHLY, wed).describe(sat))
    }

    @Test fun encodeDecodeRoundTrip() {
        val filters = listOf(
            RangeFilter(RangeMode.WEEKLY, wed),
            RangeFilter.custom(LocalDate.of(2026, 1, 5), LocalDate.of(2026, 3, 9)),
            RangeFilter(RangeMode.ALL, wed),
        )
        filters.forEach { assertEquals(it, RangeFilter.decode(it.encode())) }
        assertNull(RangeFilter.decode("garbage"))
    }

    @Test fun presetsGoThroughTheSameFilter() {
        val today = LocalDate.now()
        val inside = LocalDateTime.of(today.withDayOfMonth(1), java.time.LocalTime.NOON).toMillis()
        assertEquals(true, Period.THIS_MONTH.contains(inside))
        assertEquals(false, Period.LAST_MONTH.contains(inside))
        assertEquals(true, Period.ALL.contains(0))
    }
}

package com.jsh.magamyojeong

import com.jsh.magamyojeong.ui.CalendarDays
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test

class CalendarDaysTest {
    @Test
    fun monthIncludesAdjacentDatesAndEndsOnSaturday() {
        val cells = CalendarDays.cells(YearMonth.of(2026, 9))
        assertEquals(LocalDate.of(2026, 8, 30), cells.first())
        assertEquals(LocalDate.of(2026, 10, 3), cells.last())
        assertEquals(35, cells.size)
        assertEquals(DayOfWeek.SUNDAY, cells.first().dayOfWeek)
        assertEquals(DayOfWeek.SATURDAY, cells.last().dayOfWeek)
        assertEquals(30, cells.count { it.monthValue == 9 })
    }

    @Test
    fun leapDayAndSixWeekMonthsArePreserved() {
        assertTrue(CalendarDays.cells(YearMonth.of(2024, 2)).contains(LocalDate.of(2024, 2, 29)))
        assertEquals(42, CalendarDays.cells(YearMonth.of(2026, 5)).size)
    }
}

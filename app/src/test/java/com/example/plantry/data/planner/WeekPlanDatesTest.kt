package com.example.plantry.data.planner

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class WeekPlanDatesTest {

    /** A Saturday; next Monday is the 14th. */
    private val saturday = LocalDate.of(2026, 12, 12)
    private val monday = LocalDate.of(2026, 12, 14)

    @Test
    fun range_fromTodayThroughNextSunday() {
        assertEquals(saturday..monday.plusDays(6), WeekPlanDates.range(saturday))
        // On a Monday, "next week" is the one after it.
        assertEquals(monday..monday.plusDays(13), WeekPlanDates.range(monday))
    }

    @Test
    fun defaults_fromNextMonday_skippingDaysWithAMainDish() {
        val taken = setOf(monday.plusDays(1))

        assertEquals(
            listOf(monday, monday.plusDays(2), monday.plusDays(3)),
            WeekPlanDates.defaults(saturday, 3, taken),
        )
    }

    @Test
    fun defaults_moreThanFreeDays_goRoundTheWeekAgain() {
        val taken = (1L..6L).map { monday.plusDays(it) }.toSet()

        assertEquals(listOf(monday, monday, monday.plusDays(1)), WeekPlanDates.defaults(saturday, 3, taken))
    }
}

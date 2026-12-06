package com.example.plantry.data.planner

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class WeekPlanDatesTest {

    /** A Saturday; next Monday is the 14th. */
    private val saturday = LocalDate.of(2026, 12, 12)
    private val monday = LocalDate.of(2026, 12, 14)
    private val thursday = LocalDate.of(2026, 12, 10)

    @Test
    fun range_nextWeek_fromTodayThroughNextSunday() {
        assertEquals(saturday..monday.plusDays(6), WeekPlanDates.range(saturday, nextWeek = true))
        // On a Monday, "next week" is the one after it.
        assertEquals(monday..monday.plusDays(13), WeekPlanDates.range(monday, nextWeek = true))
    }

    @Test
    fun range_thisWeek_fromTodayThroughThisSunday() {
        assertEquals(thursday..saturday.plusDays(1), WeekPlanDates.range(thursday, nextWeek = false))
        assertEquals(monday..monday.plusDays(6), WeekPlanDates.range(monday, nextWeek = false))
    }

    @Test
    fun monday_ofThisOrNextWeek() {
        assertEquals(LocalDate.of(2026, 12, 7), WeekPlanDates.monday(thursday, nextWeek = false))
        assertEquals(monday, WeekPlanDates.monday(thursday, nextWeek = true))
        assertEquals(monday, WeekPlanDates.monday(monday, nextWeek = false))
    }

    @Test
    fun defaults_fromNextMonday_skippingDaysWithAMainDish() {
        val taken = setOf(monday.plusDays(1))

        assertEquals(
            listOf(monday, monday.plusDays(2), monday.plusDays(3)),
            WeekPlanDates.defaults(saturday, 3, taken, nextWeek = true),
        )
    }

    @Test
    fun defaults_moreThanFreeDays_goRoundTheWeekAgain() {
        val taken = (1L..6L).map { monday.plusDays(it) }.toSet()

        assertEquals(listOf(monday, monday, monday.plusDays(1)), WeekPlanDates.defaults(saturday, 3, taken, nextWeek = true))
    }

    @Test
    fun defaults_thisWeek_fromToday_skippingTakenDays() {
        val friday = thursday.plusDays(1)

        assertEquals(
            listOf(friday, saturday.plusDays(1)),
            WeekPlanDates.defaults(thursday, 2, taken = setOf(thursday, saturday), nextWeek = false),
        )
    }

    @Test
    fun defaults_thisWeek_moreThanFreeDays_goRoundFromToday() {
        val sunday = saturday.plusDays(1)

        assertEquals(
            listOf(sunday, saturday, sunday),
            WeekPlanDates.defaults(saturday, 3, taken = setOf(saturday), nextWeek = false),
        )
    }
}

package com.example.plantry.data.planner

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** The days the week planner plans for: from [today] through the Sunday of next week. */
object WeekPlanDates {

    fun range(today: LocalDate): ClosedRange<LocalDate> = today..nextMonday(today).plusDays(6)

    /**
     * A day for each of [count] recipes, in order: from next Monday on, each the next day without a
     * planned main dish ([taken]). Once next week has no free day left, the rest go round next
     * week again, Monday first, so two share a day.
     */
    fun defaults(today: LocalDate, count: Int, taken: Set<LocalDate>): List<LocalDate> {
        val monday = nextMonday(today)
        val nextWeek = (0L..6L).map { monday.plusDays(it) }
        val free = nextWeek.filter { it !in taken }
        return List(count) { index ->
            if (index < free.size) free[index] else nextWeek[(index - free.size) % nextWeek.size]
        }
    }

    private fun nextMonday(today: LocalDate): LocalDate = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
}

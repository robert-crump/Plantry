package com.example.plantry.data.planner

import com.example.plantry.data.weekStart
import java.time.LocalDate

/**
 * The days the week planner plans for. With "Nächste Woche" ([nextWeek]) it offers today through
 * next Sunday and fills next Monday to Sunday; with "Diese Woche" it offers and fills today through
 * this Sunday.
 */
object WeekPlanDates {

    /** The Monday of the week the planner plans: this week's, or next week's with [nextWeek]. */
    fun monday(today: LocalDate, nextWeek: Boolean): LocalDate = weekStart(today).let { if (nextWeek) it.plusWeeks(1) else it }

    fun range(today: LocalDate, nextWeek: Boolean): ClosedRange<LocalDate> = today..sunday(today, nextWeek)

    /**
     * A day for each of [count] recipes, in order: from the week's first day ([days]) on, each the
     * next day without a main dish planned or cooked ([taken]). Once the week has no free day left,
     * the rest go round its days again, the first one first, so two share a day.
     */
    fun defaults(today: LocalDate, count: Int, taken: Set<LocalDate>, nextWeek: Boolean): List<LocalDate> {
        val week = days(today, nextWeek)
        val free = week.filter { it !in taken }
        return List(count) { index ->
            if (index < free.size) free[index] else week[(index - free.size) % week.size]
        }
    }

    /** The days [defaults] fills: next Monday to Sunday, or today to this Sunday. */
    fun days(today: LocalDate, nextWeek: Boolean): List<LocalDate> {
        val first = if (nextWeek) monday(today, true) else today
        return generateSequence(first) { it.plusDays(1) }.takeWhile { it <= sunday(today, nextWeek) }.toList()
    }

    private fun sunday(today: LocalDate, nextWeek: Boolean): LocalDate = monday(today, nextWeek).plusDays(6)
}

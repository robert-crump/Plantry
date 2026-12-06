package com.example.plantry.data.reminder

import com.example.plantry.data.Dish
import com.example.plantry.data.PlannedRecipe
import com.example.plantry.data.Recipe
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** What the reminders about today's planned recipes say. */
sealed interface ReminderContent {
    /** "Hast du heute <Titel> gekocht?" with Ja / Nein, morgen. */
    data class Single(val recipeId: Long, val title: String) : ReminderContent

    /** "Hast du heute etwas davon gekocht?" with Keins, morgen; [recipeIds] and [titles] in Geplant order. */
    data class Several(val recipeIds: List<Long>, val titles: List<String>) : ReminderContent
}

/** The rules of the reminders; the alarms and the notifications only carry them out. */
object CookReminder {

    /**
     * When the next reminder is due: at [time] on the first day in [plannedDays] whose reminder
     * is still ahead of [now]. Null when there is nothing to ask, i.e. the reminder is off or
     * nothing is planned for today (before [time]) or later.
     */
    fun nextAt(now: LocalDateTime, time: LocalTime, enabled: Boolean, plannedDays: Collection<LocalDate>): LocalDateTime? {
        if (!enabled) return null
        return plannedDays.map { it.atTime(time) }.filter { it > now }.minOrNull()
    }

    /**
     * What to show on [today] for [planned] (as [MealPlan.observe] returns it): only the
     * recipes planned for that day; recipes that no longer exist are skipped. Null when nothing
     * should be shown.
     */
    fun content(enabled: Boolean, today: LocalDate, planned: List<PlannedRecipe>, recipes: List<Recipe>): ReminderContent? {
        if (!enabled) return null
        val recipesById = recipes.associateBy { it.id }
        val shown = planned.filter { it.plannedOn == today }.mapNotNull { recipesById[it.recipeId] }
        return when (shown.size) {
            0 -> null
            1 -> ReminderContent.Single(shown.single().id, shown.single().title)
            else -> ReminderContent.Several(shown.map { it.id }, shown.map { it.title })
        }
    }

    /** The next [time] after [now], today or tomorrow; null when the reminder is off. Whether to show it is decided then. */
    fun nextDailyAt(now: LocalDateTime, time: LocalTime, enabled: Boolean): LocalDateTime? {
        if (!enabled) return null
        val today = now.toLocalDate().atTime(time)
        return if (today > now) today else today.plusDays(1)
    }

    /**
     * The next [time] on [day] after [now], this week or next; null when the reminder is off. Whether
     * to show it is decided then.
     */
    fun nextWeeklyAt(now: LocalDateTime, day: DayOfWeek, time: LocalTime, enabled: Boolean): LocalDateTime? {
        if (!enabled) return null
        val thisWeek = now.toLocalDate().with(TemporalAdjusters.nextOrSame(day)).atTime(time)
        return if (thisWeek > now) thisWeek else thisWeek.plusWeeks(1)
    }

    /**
     * Whether to ask on [today] to plan next week: the reminder is on and no main dish is planned for
     * the Monday–Sunday week after [today]'s.
     */
    fun weekPlanWanted(enabled: Boolean, today: LocalDate, planned: List<PlannedRecipe>, recipes: List<Recipe>): Boolean {
        if (!enabled) return false
        val monday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
        val nextWeek = monday..monday.plusDays(6)
        val mains = recipes.filter { it.dish == Dish.MAIN }.mapTo(mutableSetOf()) { it.id }
        return planned.none { it.plannedOn in nextWeek && it.recipeId in mains }
    }

    /**
     * Whether a recipe should be proposed on [today]: the reminder is on and no main dish is planned
     * for that day. A planned snack or breakfast leaves the dinner open.
     */
    fun proposalWanted(enabled: Boolean, today: LocalDate, planned: List<PlannedRecipe>, recipes: List<Recipe>): Boolean {
        if (!enabled) return false
        val mains = recipes.filter { it.dish == Dish.MAIN }.mapTo(mutableSetOf()) { it.id }
        return planned.none { it.plannedOn == today && it.recipeId in mains }
    }

    /**
     * Whether the "Für heute geplant" confirmation for [recipeId] still holds on [today]: the recipe
     * is still planned for that day, not moved, removed or logged as cooked in the app meanwhile.
     */
    fun confirmationCurrent(recipeId: Long, today: LocalDate, planned: List<PlannedRecipe>): Boolean =
        planned.any { it.recipeId == recipeId && it.plannedOn == today }
}

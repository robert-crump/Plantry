package com.example.plantry.data.planner

import com.example.plantry.data.CookLog
import com.example.plantry.data.CookLogPlant
import com.example.plantry.data.Ingredient
import com.example.plantry.data.IngredientBook
import com.example.plantry.data.MixContents
import com.example.plantry.data.Mixes
import com.example.plantry.data.PlannedRecipe
import com.example.plantry.data.RecipeLine
import com.example.plantry.data.distinctPlantPoints
import java.time.LocalDate
import kotlin.math.roundToInt

/** The plant points to aim for in a week, shown as e.g. "23/30" in the history's week headers. */
const val WeeklyPlantPointsGoal = 30

/** Plant points as the app shows them: whole points, halves rounded up, e.g. 2.75 as 3 and 0.25 as 0. */
fun shownPlantPoints(points: Double): Int = points.roundToInt()

/** Whether [points], rounded as shown, reach [WeeklyPlantPointsGoal]. */
fun plantPointsGoalReached(points: Double): Boolean = shownPlantPoints(points) >= WeeklyPlantPointsGoal

/** Whether a recipe adding [newPoints] would take a week at [weekPoints] to the goal it hasn't reached yet. */
fun plantPointsGoalReachedWith(weekPoints: Double, newPoints: Double): Boolean =
    !plantPointsGoalReached(weekPoints) && plantPointsGoalReached(weekPoints + newPoints)

/**
 * The distinct plants of a Monday–Sunday week: those its cook-log entries snapshotted (see
 * [CookLogPlant]), which make its [points] as in the history's week header, and those of the meals
 * planned in it ([plannedPlants]), which count as already in the week for [newPoints] and
 * [expectedPoints]. Build it with [of], so Entdecken and the suggestions count the same week.
 */
class WeekPlants(
    val plants: List<CookLogPlant>,
    private val ingredients: Map<Long, Ingredient>,
    private val contents: MixContents,
    /** Plants (mixes resolved) of the week's planned meals; already in the week for [newPoints], not for [points]. */
    private val plannedPlants: Set<Long> = emptySet(),
) {
    /** The week's plant points so far, by the points each plant was logged with: cooked only. */
    val points: Double get() = distinctPlantPoints(plants)

    private val cookedIds = plants.mapNotNullTo(mutableSetOf()) { it.ingredientId }

    /**
     * The points the week will have once its planned meals are cooked: [points] plus the planned
     * plants not cooked yet, by their current points.
     */
    val expectedPoints: Double
        get() = points + (plannedPlants - cookedIds).sumOf { ingredients[it]?.plantPoints?.value ?: 0.0 }

    /** Whether [expectedPoints] reach the goal: what "Ziel erreicht" means for the suggestions. */
    val expectedGoalReached: Boolean get() = plantPointsGoalReached(expectedPoints)

    private val ingredientIds = cookedIds + plannedPlants

    /**
     * The plant points [ingredientIds] would add, by their current points: those of their plants
     * (mixes resolved, see [Mixes.plants]) not yet in this week, cooked or planned.
     */
    fun newPoints(ingredientIds: Iterable<Long>): Double = newPlants(ingredientIds).sumOf { it.plantPoints.value }

    /** The plants behind [newPoints], in the order of [ingredientIds]; only those worth points. */
    fun newPlants(ingredientIds: Iterable<Long>): List<Ingredient> =
        (Mixes.plants(ingredientIds, contents) - this.ingredientIds)
            .mapNotNull { ingredients[it] }
            .filter { it.plantPoints.value > 0 }

    companion object {
        /**
         * The week starting [monday]: the plants of [entries] cooked in it, and those of the recipes
         * [planned] in it by their [lines] as they are now. A planned meal of a day gone by still
         * counts while it is on Geplant; once cooked, its plan is gone and its entry counts instead.
         */
        fun of(
            monday: LocalDate,
            entries: List<CookLog>,
            plants: List<CookLogPlant>,
            planned: List<PlannedRecipe>,
            lines: List<RecipeLine>,
            book: IngredientBook,
        ): WeekPlants {
            val days = monday..monday.plusDays(6)
            val entryIds = entries.filter { it.cookedOn in days }.mapTo(mutableSetOf()) { it.id }
            val plannedIds = planned.filter { it.plannedOn in days }.mapTo(mutableSetOf()) { it.recipeId }
            val plannedPlants = Mixes.plants(lines.filter { it.recipeId in plannedIds }.map { it.ingredientId }, book.contents)
            return WeekPlants(plants.filter { it.cookLogId in entryIds }, book.byId, book.contents, plannedPlants)
        }
    }
}

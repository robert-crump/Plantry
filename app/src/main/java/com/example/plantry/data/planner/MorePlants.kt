package com.example.plantry.data.planner

import com.example.plantry.data.CookLog
import com.example.plantry.data.CookLogPlant
import com.example.plantry.data.CookingStats
import com.example.plantry.data.Dish
import com.example.plantry.data.Ingredient
import com.example.plantry.data.IngredientBook
import com.example.plantry.data.Mixes
import com.example.plantry.data.PlannedRecipe
import com.example.plantry.data.Recipe
import com.example.plantry.data.RecipeFacts
import com.example.plantry.data.RecipeLine
import java.time.LocalDate

/** A main dish of Entdecken's "Mehr Pflanzen": the plant points it adds to the week, and the plants behind them. */
data class MorePlantsItem(val recipe: Recipe, val newPoints: Double, val newPlants: List<Ingredient>)

/**
 * Entdecken's "Mehr Pflanzen": the main dishes that add the most plant points to a Monday–Sunday
 * week. Unlike the history's week header and the suggestions, the week already holds the plants of
 * its planned meals (by their recipes as they are now, mixes resolved) besides those cooked.
 */
object MorePlants {
    const val LIMIT = 10

    /**
     * The best [LIMIT] main dishes for the week starting [monday], most new points first. Left out:
     * recipes planned in that week, those in their cooldown ("Pause", cooked fewer than
     * [cooldownDays] days before [today]) and those adding no points.
     */
    fun of(
        monday: LocalDate,
        today: LocalDate,
        recipes: List<Recipe>,
        lines: List<RecipeLine>,
        book: IngredientBook,
        entries: List<CookLog>,
        plants: List<CookLogPlant>,
        planned: List<PlannedRecipe>,
        lastCooked: Map<Long, LocalDate>,
        cooldownDays: Int,
    ): List<MorePlantsItem> {
        val days = monday..monday.plusDays(6)
        val plannedIds = planned.filter { it.plannedOn in days }.mapTo(mutableSetOf()) { it.recipeId }
        val cookedIds = entries.filter { it.cookedOn in days }.mapTo(mutableSetOf()) { it.id }
        val plannedPlants = Mixes.plants(lines.filter { it.recipeId in plannedIds }.map { it.ingredientId }, book.contents)
        val week = WeekPlants(plants.filter { it.cookLogId in cookedIds }, book.byId, book.contents, plannedPlants)
        val candidates = recipes.filter { recipe ->
            recipe.dish == Dish.MAIN && recipe.id !in plannedIds && !inPause(lastCooked[recipe.id], today, cooldownDays)
        }
        return RecipeFacts.all(candidates, lines, book)
            .map { facts -> MorePlantsItem(facts.recipe, facts.newPlantPoints(week), week.newPlants(facts.lines.map { it.ingredientId })) }
            .filter { it.newPoints > 0 }
            .sortedByDescending { it.newPoints }
            .take(LIMIT)
    }

    /** Whether a recipe last cooked on [lastCooked] is still in its cooldown, see [CooldownTerm]. */
    fun inPause(lastCooked: LocalDate?, today: LocalDate, cooldownDays: Int): Boolean {
        val days = CookingStats.daysSinceLastCooked(listOfNotNull(lastCooked), today) ?: return false
        return days < cooldownDays
    }
}

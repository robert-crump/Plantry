package com.example.plantry.data.planner

import com.example.plantry.data.CookLogDao
import com.example.plantry.data.CookingStats
import com.example.plantry.data.Dish
import com.example.plantry.data.Ingredient
import com.example.plantry.data.IngredientBook
import com.example.plantry.data.IngredientDao
import com.example.plantry.data.PlannedRecipe
import com.example.plantry.data.Recipe
import com.example.plantry.data.RecipeDao
import com.example.plantry.data.RecipeLine
import com.example.plantry.data.RecipeFacts
import com.example.plantry.data.Threshold
import com.example.plantry.data.weekStart
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.random.Random

/**
 * Suggests recipes from the collection with [SuggestionRanker]: main dishes scored by cooldown, protein
 * and the plant points they add to a week (its cooked and planned meals, see [WeekPlants.of]), and the
 * weekend's plant-points boost from breakfasts and snacks.
 */
class RecipeSuggester(
    private val recipeDao: RecipeDao,
    private val ingredientDao: IngredientDao,
    private val cookLogDao: CookLogDao,
    /** What is on Geplant now, see [com.example.plantry.data.MealPlan.observe]. */
    private val planned: suspend () -> List<PlannedRecipe>,
    /** Read on every suggestion, so a changed setting applies right away. */
    private val cooldownDays: () -> Int,
    /** The Protein-Power threshold, the main dishes' protein target; read like [cooldownDays]. */
    private val proteinTarget: () -> Int = { Threshold.PROTEIN.default },
    private val random: Random = Random.Default,
) {
    /**
     * Up to [count] distinct main-dish ids, none of them in [exclude], drawn from the best [poolSize];
     * the week planner draws from more, as it shows more at once. Their plant points are weighed
     * against the week starting [monday], this week's unless given; the cooldown counts from [today].
     */
    suspend fun suggest(
        today: LocalDate,
        count: Int,
        exclude: Set<Long> = emptySet(),
        poolSize: Int = SuggestionRanker.DEFAULT_POOL_SIZE,
        monday: LocalDate = weekStart(today),
    ): List<Long> {
        val state = load(today, monday)
        val candidates = state.candidates(MAIN_DISHES)
        return SuggestionRanker.mainDishes(cooldownDays(), candidates, proteinTarget(), poolSize)
            .suggest(candidates, exclude, count, random)
    }

    /**
     * Up to [count] distinct breakfast or snack ids, none of them in [exclude], that add plant points
     * to this week; none unless [boostWanted].
     */
    suspend fun boost(today: LocalDate, count: Int, exclude: Set<Long> = emptySet()): List<Long> {
        val state = load(today, weekStart(today))
        if (!boostWanted(today, state.week)) return emptyList()
        val candidates = boostCandidates(state.candidates(BOOST_DISHES))
        return SuggestionRanker.boost(cooldownDays(), candidates).suggest(candidates, exclude, count, random)
    }

    /** The plants of the week starting [monday], cooked and planned, as the suggestions weigh them. */
    suspend fun week(monday: LocalDate): WeekPlants = load(monday, monday).week

    /** When [recipeId] was last cooked, as the cooldown counts it; null if never. */
    suspend fun lastCooked(recipeId: Long): LocalDate? =
        cookLogDao.getLastCooked().firstOrNull { it.recipeId == recipeId }?.lastCookedOn

    private class State(
        val recipes: List<Recipe>,
        val lines: List<RecipeLine>,
        val ingredients: List<Ingredient>,
        val lastCooked: Map<Long, LocalDate>,
        val today: LocalDate,
        val week: WeekPlants,
    ) {
        fun candidates(dishes: Set<Dish>) = candidates(recipes, lines, ingredients, lastCooked, today, week, dishes)
    }

    private suspend fun load(today: LocalDate, monday: LocalDate): State {
        val lines = recipeDao.getAllLines()
        val book = IngredientBook.load(ingredientDao)
        val ingredients = book.ingredients
        val week = WeekPlants.of(
            monday = monday,
            entries = cookLogDao.observeHistory().first(),
            plants = cookLogDao.getPlants(),
            planned = planned(),
            lines = lines,
            book = book,
        )
        return State(
            recipes = recipeDao.observeAll().first(),
            lines = lines,
            ingredients = ingredients,
            lastCooked = cookLogDao.getLastCooked().associate { it.recipeId to it.lastCookedOn },
            today = today,
            week = week,
        )
    }

    companion object {
        val MAIN_DISHES = setOf(Dish.MAIN)
        val BOOST_DISHES = setOf(Dish.BREAKFAST, Dish.SNACK)

        /**
         * The boost card shows on Friday, Saturday and Sunday while the week, its planned meals
         * included, is short of the goal.
         */
        fun boostWanted(today: LocalDate, week: WeekPlants): Boolean =
            today.dayOfWeek >= DayOfWeek.FRIDAY && !week.expectedGoalReached

        /** Only recipes that add plant points boost them; none at all means no card. */
        fun boostCandidates(candidates: List<Candidate>): List<Candidate> = candidates.filter { it.newPlantPoints > 0 }

        fun candidates(
            recipes: List<Recipe>,
            lines: List<RecipeLine>,
            ingredients: List<Ingredient>,
            lastCooked: Map<Long, LocalDate>,
            today: LocalDate,
            week: WeekPlants = WeekPlants(emptyList(), ingredients.associateBy { it.id }, emptyMap()),
            dishes: Set<Dish> = MAIN_DISHES,
        ): List<Candidate> {
            val book = IngredientBook(ingredients)
            return RecipeFacts.all(recipes.filter { it.dish in dishes }, lines, book).map { facts ->
                Candidate(
                    recipeId = facts.recipe.id,
                    daysSinceLastCooked = CookingStats.daysSinceLastCooked(listOfNotNull(lastCooked[facts.recipe.id]), today),
                    proteinPerPortion = facts.nutrition.perPortion.protein,
                    newPlantPoints = facts.newPlantPoints(week),
                )
            }
        }
    }
}

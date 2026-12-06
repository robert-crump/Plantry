package com.example.plantry.data.planner

import com.example.plantry.data.CookLog
import com.example.plantry.data.CookLogPlant
import com.example.plantry.data.Dish
import com.example.plantry.data.Ingredient
import com.example.plantry.data.IngredientBook
import com.example.plantry.data.LineUnit
import com.example.plantry.data.MixComponent
import com.example.plantry.data.Mixes
import com.example.plantry.data.Nutrition
import com.example.plantry.data.PlannedRecipe
import com.example.plantry.data.PlantPoints
import com.example.plantry.data.Recipe
import com.example.plantry.data.RecipeLine
import com.example.plantry.data.RecipeStats
import com.example.plantry.data.StoreSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MorePlantsTest {

    private val monday = LocalDate.of(2026, 10, 12)
    private val tuesday = monday.plusDays(1)
    private val thursday = monday.plusDays(3)

    /** 1–30 are worth a point, 40 and 41 a quarter, 50 nothing (salt). */
    private val ingredients = (1L..30L).map { ingredient(it, PlantPoints.ONE) } +
        ingredient(40, PlantPoints.QUARTER) + ingredient(41, PlantPoints.QUARTER) + ingredient(50, PlantPoints.ZERO)

    private var nextLineId = 1L

    private fun run(
        recipes: List<Pair<Recipe, List<Long>>>,
        entries: List<CookLog> = emptyList(),
        plants: List<CookLogPlant> = emptyList(),
        planned: List<PlannedRecipe> = emptyList(),
        lastCooked: Map<Long, LocalDate> = emptyMap(),
        contents: List<MixComponent> = emptyList(),
        today: LocalDate = tuesday,
        weekOf: LocalDate = monday,
    ) = MorePlants.of(
        monday = weekOf,
        today = today,
        recipes = recipes.map { it.first },
        lines = recipes.flatMap { (recipe, ids) -> ids.mapIndexed { index, id -> line(recipe.id, index, id) } },
        book = IngredientBook(ingredients, Mixes.contents(contents)),
        entries = entries,
        plants = plants,
        planned = planned,
        lastCooked = lastCooked,
        cooldownDays = 14,
    )

    @Test
    fun cookedAndPlannedPlants_bothCountAsInTheWeek() {
        val cooked = CookLog(id = 1, recipeId = 9, cookedOn = monday, title = "", stats = RecipeStats(0.0, 0.0, 0.0))
        val result = run(
            recipes = listOf(
                recipe(1) to listOf(1L, 2L, 3L, 4L),
                recipe(2) to listOf(3L, 5L),
            ),
            entries = listOf(cooked),
            plants = listOf(CookLogPlant(cookLogId = 1, ingredientId = 1, name = "", plantPoints = 1.0)),
            // 2 is planned for Thursday: its plants 3 and 5 are in the week, and it isn't listed.
            planned = listOf(PlannedRecipe(2, thursday)),
        )

        assertEquals(listOf(1L), result.map { it.recipe.id })
        assertEquals(2.0, result.single().newPoints, 1e-9)
        assertEquals(listOf(2L, 4L), result.single().newPlants.map { it.id })
    }

    @Test
    fun plansAndCookingOutsideTheWeek_dontCount() {
        val lastWeek = CookLog(id = 1, recipeId = 9, cookedOn = monday.minusDays(1), title = "", stats = RecipeStats(0.0, 0.0, 0.0))
        val result = run(
            recipes = listOf(recipe(1) to listOf(1L, 2L), recipe(2) to listOf(1L)),
            entries = listOf(lastWeek),
            plants = listOf(CookLogPlant(cookLogId = 1, ingredientId = 1, name = "", plantPoints = 1.0)),
            planned = listOf(PlannedRecipe(2, monday.plusDays(7))),
        )

        assertEquals(listOf(1L, 2L), result.map { it.recipe.id })
        assertEquals(2.0, result.first().newPoints, 1e-9)
    }

    @Test
    fun plannedMixes_areResolved_andNewPlantsNameTheComponents() {
        // 20 is a mix of 6 and 7.
        val contents = listOf(MixComponent(20, 6), MixComponent(20, 7))
        val result = run(
            recipes = listOf(recipe(1) to listOf(20L), recipe(2) to listOf(6L, 8L, 40L, 50L)),
            planned = listOf(PlannedRecipe(1, thursday)),
            contents = contents,
        )

        val item = result.single()
        assertEquals(2L, item.recipe.id)
        // 6 is in through the planned mix; salt is worth nothing and not named.
        assertEquals(listOf(8L, 40L), item.newPlants.map { it.id })
        assertEquals(1.25, item.newPoints, 1e-9)
    }

    @Test
    fun recipesInPause_otherDishes_andThoseAddingNothing_areLeftOut() {
        val result = run(
            recipes = listOf(
                recipe(1) to listOf(1L),
                recipe(2, Dish.BREAKFAST) to listOf(2L),
                recipe(3) to listOf(3L),
                recipe(4) to listOf(4L),
                recipe(5) to listOf(50L),
                recipe(6) to emptyList(),
            ),
            // 3 was cooked 13 days ago, still in its 14-day pause; 4 exactly 14 days ago, out of it.
            lastCooked = mapOf(3L to tuesday.minusDays(13), 4L to tuesday.minusDays(14)),
        )

        assertEquals(setOf(1L, 4L), result.map { it.recipe.id }.toSet())
    }

    @Test
    fun pointsRoundingToZero_areLeftOut_halfAPointStays() {
        val result = run(
            recipes = listOf(
                recipe(1) to listOf(40L),
                recipe(2) to listOf(40L, 41L),
            ),
        )

        // A quarter shows as "+0"; half a point rounds up to "+1".
        assertEquals(listOf(2L), result.map { it.recipe.id })
    }

    @Test
    fun theOrderFollowsTheExactPoints_notTheRoundedOnes() {
        val result = run(
            recipes = listOf(
                recipe(1) to listOf(1L, 2L),
                recipe(2) to listOf(3L, 4L, 40L),
            ),
        )

        // Both show as "+2"; 2.25 comes first.
        assertEquals(listOf(2L, 1L), result.map { it.recipe.id })
    }

    @Test
    fun mostNewPointsFirst_atMostTen() {
        // Recipe n has the plants 1..n: 12 recipes, 1 to 12 points.
        val result = run(recipes = (1L..12L).map { n -> recipe(n) to (1L..n).toList() })

        assertEquals(MorePlants.LIMIT, result.size)
        assertEquals((12L downTo 3L).toList(), result.map { it.recipe.id })
        assertEquals(12.0, result.first().newPoints, 1e-9)
    }

    @Test
    fun nextWeek_countsOnlyItsPlans_andLeavesOutRecipesPlannedThere() {
        val nextMonday = monday.plusWeeks(1)
        val cooked = CookLog(id = 1, recipeId = 9, cookedOn = tuesday, title = "", stats = RecipeStats(0.0, 0.0, 0.0))
        val result = run(
            recipes = listOf(
                recipe(1) to listOf(1L, 2L, 3L),
                recipe(2) to listOf(3L, 4L),
                recipe(3) to listOf(1L, 5L),
            ),
            entries = listOf(cooked),
            // Cooked this week: plant 1 is still new for next week.
            plants = listOf(CookLogPlant(cookLogId = 1, ingredientId = 1, name = "", plantPoints = 1.0)),
            // 3 is planned this week: no matter for next week, it's listed. 2 is planned next week: its 3 and 4 are in.
            planned = listOf(PlannedRecipe(3, thursday), PlannedRecipe(2, nextMonday.plusDays(2))),
            weekOf = nextMonday,
        )

        assertEquals(listOf(1L, 3L), result.map { it.recipe.id })
        assertEquals(listOf(listOf(1L, 2L), listOf(1L, 5L)), result.map { item -> item.newPlants.map { it.id } })
    }

    @Test
    fun inPause_untilCooldownDaysHavePassed() {
        assertFalse(MorePlants.inPause(null, tuesday, 14))
        assertTrue(MorePlants.inPause(tuesday, tuesday, 14))
        assertTrue(MorePlants.inPause(tuesday.minusDays(13), tuesday, 14))
        assertFalse(MorePlants.inPause(tuesday.minusDays(14), tuesday, 14))
    }

    private fun recipe(id: Long, dish: Dish = Dish.MAIN) = Recipe(id, "Rezept $id", "", null, servings = 2, totalTimeMinutes = null, dish = dish)

    private fun line(recipeId: Long, position: Int, ingredientId: Long) =
        RecipeLine(id = nextLineId++, recipeId = recipeId, position = position, amount = 100.0, unit = LineUnit.Grams, ingredientId = ingredientId)

    private fun ingredient(id: Long, points: PlantPoints) = Ingredient(
        id = id,
        name = "Zutat $id",
        fdcId = null,
        usdaDescription = null,
        nutrition = Nutrition(),
        storeSection = StoreSection.OTHER,
        plantPoints = points,
    )
}

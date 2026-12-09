package com.example.plantry.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class RecipeQueryTest {

    private val riceDry = ingredient(1, "Reis").copy(plantPoints = PlantPoints.ONE)
    private val riceCooked = ingredient(2, "Reis, gekocht").copy(plantPoints = PlantPoints.ONE)
    private val lentils = ingredient(3, "Linsen", Nutrition(protein = 25.0)).copy(plantPoints = PlantPoints.ONE)
    private val tofu = ingredient(4, "Tofu", Nutrition(protein = 15.0))
    private val cumin = ingredient(5, "Kreuzkümmel").copy(plantPoints = PlantPoints.QUARTER)
    private val salt = ingredient(6, "Salz")
    private val oil = ingredient(7, "Olivenöl")
    private val proteinPowder = ingredient(8, "Proteinpulver", Nutrition(protein = 80.0))
    private val oats = ingredient(9, "Haferflocken", Nutrition(carbs = 60.0, fibre = 12.0))

    private val ingredients = listOf(riceDry, riceCooked, lentils, tofu, cumin, salt, oil, proteinPowder, oats).associateBy { it.id }

    private fun recipe(id: Long, title: String, minutes: Int? = 30, active: Int? = null) = Recipe(
        id = id, title = title, source = "", page = null,
        servings = 2, totalTimeMinutes = minutes, activeTimeMinutes = active,
    )

    private fun line(recipeId: Long, ingredient: Ingredient, grams: Double = 100.0) =
        RecipeLine(recipeId = recipeId, position = 0, amount = grams, unit = LineUnit.Grams, ingredientId = ingredient.id)

    private fun run(
        recipes: List<Recipe>,
        lines: List<RecipeLine> = emptyList(),
        filter: RecipeFilter = RecipeFilter(),
        sort: RecipeSort = RecipeSort.TITLE,
        lastCooked: Map<Long, LocalDate> = emptyMap(),
    ) = RecipeQuery.run(recipes, lines, ingredients, lastCooked, filter, sort)

    private fun List<RecipeListItem>.titles() = map { it.recipe.title }

    @Test
    fun recipeCounts_distinctRecipesPerIngredient() {
        val counts = RecipeQuery.recipeCounts(
            listOf(line(1, lentils), line(1, lentils), line(2, lentils), line(2, tofu), line(3, salt)),
            ingredients,
        )

        assertEquals(2, counts[lentils.id])
        assertEquals(1, counts[tofu.id])
        assertEquals(1, counts[salt.id])
        assertEquals(null, counts[cumin.id])
    }

    @Test
    fun recipeCounts_countOnlyTheIngredientItself() {
        val counts = RecipeQuery.recipeCounts(listOf(line(1, riceDry), line(2, riceCooked), line(2, riceDry)), ingredients)

        assertEquals(2, counts[riceDry.id])
        assertEquals(1, counts[riceCooked.id])
    }

    @Test
    fun filterFromRecipeCount_findsTheCountedRecipes() {
        val recipes = listOf(recipe(1, "Reis pur"), recipe(2, "Gebratener Reis"), recipe(3, "Tofu"), recipe(4, "Salzig"))
        val lines = listOf(line(1, riceDry), line(2, riceCooked), line(2, salt), line(3, tofu), line(4, salt))

        listOf(riceDry, salt).forEach { ingredient ->
            val items = run(recipes, lines, RecipeFilter(ingredientIds = setOf(ingredient.id)))

            assertEquals(RecipeQuery.recipeCounts(lines, ingredients)[ingredient.id], items.size)
        }
        assertEquals(listOf("Reis pur"), run(recipes, lines, RecipeFilter(ingredientIds = setOf(riceDry.id))).titles())
    }

    @Test
    fun recipeCounts_skipLinesWithMissingIngredient() {
        val missing = RecipeLine(recipeId = 1, position = 0, amount = 1.0, unit = LineUnit.Grams, ingredientId = 99)

        assertEquals(emptyMap<Long, Int>(), RecipeQuery.recipeCounts(listOf(missing), ingredients))
    }

    @Test
    fun title_isDefaultAndIgnoresCaseAndUmlauts() {
        val result = run(listOf(recipe(1, "Zucchini"), recipe(2, "äpfel"), recipe(3, "Bohnen"), recipe(4, "Apfelkuchen")))

        assertEquals(listOf("äpfel", "Apfelkuchen", "Bohnen", "Zucchini"), result.titles())
    }

    @Test
    fun protein_mostFirst() {
        val result = run(
            listOf(recipe(1, "Reis"), recipe(2, "Dal"), recipe(3, "Tofu")),
            listOf(line(1, riceDry), line(2, lentils), line(3, tofu)),
            sort = RecipeSort.PROTEIN,
        )

        assertEquals(listOf("Dal", "Tofu", "Reis"), result.titles())
        assertEquals(12.5, result.first().proteinPerPortion, 1e-9)
    }

    @Test
    fun carbs_mostFirst() {
        val result = run(
            listOf(recipe(1, "Dal"), recipe(2, "Porridge"), recipe(3, "Tofu")),
            listOf(line(1, oats, grams = 50.0), line(2, oats, grams = 200.0), line(3, tofu)),
            sort = RecipeSort.CARBS,
        )

        assertEquals(listOf("Porridge", "Dal", "Tofu"), result.titles())
        assertEquals(60.0, result.first().carbsPerPortion, 1e-9)
    }

    @Test
    fun totalTime_quickestFirst() {
        val result = run(listOf(recipe(1, "A", 45), recipe(2, "B", 15), recipe(3, "C", 30)), sort = RecipeSort.TOTAL_TIME)

        assertEquals(listOf("B", "C", "A"), result.titles())
    }

    @Test
    fun totalTime_recipesWithoutTimeLast() {
        val result = run(listOf(recipe(1, "A", null), recipe(2, "B", 45), recipe(3, "C", 15)), sort = RecipeSort.TOTAL_TIME)

        assertEquals(listOf("C", "B", "A"), result.titles())
    }

    @Test
    fun maxTotalMinutes_keepsRecipesWithoutTime() {
        val result = run(
            listOf(recipe(1, "Schnell", 15), recipe(2, "Langsam", 60), recipe(3, "Ohne", null)),
            filter = RecipeFilter(maxTotalMinutes = 30),
        )

        assertEquals(listOf("Ohne", "Schnell"), result.titles())
    }

    @Test
    fun activeTime_leastWorkFirst_withoutArbeitszeitLast() {
        val result = run(
            listOf(recipe(1, "Risotto", 35, active = 35), recipe(2, "Ohne", 10), recipe(3, "Lasagne", 65, active = 20)),
            sort = RecipeSort.ACTIVE_TIME,
        )

        assertEquals(listOf("Lasagne", "Risotto", "Ohne"), result.titles())
    }

    @Test
    fun maxActiveMinutes_keepsLongCookingWithLittleWork_andRecipesWithoutArbeitszeit() {
        val result = run(
            listOf(recipe(1, "Lasagne", 65, active = 20), recipe(2, "Risotto", 35, active = 35), recipe(3, "Ohne", 90)),
            filter = RecipeFilter(maxActiveMinutes = 20),
        )

        assertEquals(listOf("Lasagne", "Ohne"), result.titles())
    }

    @Test
    fun bothTimeFilters_combine() {
        val result = run(
            listOf(
                recipe(1, "Lasagne", 65, active = 20),
                recipe(2, "Risotto", 30, active = 30),
                recipe(3, "Pesto-Nudeln", 15, active = 10),
            ),
            filter = RecipeFilter(maxTotalMinutes = 30, maxActiveMinutes = 20),
        )

        assertEquals(listOf("Pesto-Nudeln"), result.titles())
    }

    @Test
    fun plantPoints_mostFirst_eachIngredientCountsOnce() {
        val result = run(
            listOf(recipe(1, "Reis doppelt"), recipe(2, "Dal"), recipe(3, "Leer")),
            listOf(
                line(1, riceDry), line(1, riceDry),
                line(2, lentils), line(2, riceCooked), line(2, cumin),
            ),
            sort = RecipeSort.PLANT_POINTS,
        )

        assertEquals(listOf("Dal", "Reis doppelt", "Leer"), result.titles())
        assertEquals(listOf(2.25, 1.0, 0.0), result.map { it.plantPoints })
    }

    @Test
    fun lastCooked_neverFirstThenLongestAgo() {
        val result = run(
            listOf(recipe(1, "Gestern"), recipe(2, "Nie"), recipe(3, "Lange her")),
            sort = RecipeSort.LAST_COOKED,
            lastCooked = mapOf(1L to LocalDate.of(2026, 10, 2), 3L to LocalDate.of(2026, 8, 1)),
        )

        assertEquals(listOf("Nie", "Lange her", "Gestern"), result.titles())
    }

    @Test
    fun sortTies_brokenByTitle() {
        val result = run(listOf(recipe(1, "B", 20), recipe(2, "A", 20)), sort = RecipeSort.TOTAL_TIME)

        assertEquals(listOf("A", "B"), result.titles())
    }

    @Test
    fun ingredientFilter_rankedByMatchCount_sortBreaksTies() {
        val result = run(
            listOf(recipe(1, "Nur Linsen", 40), recipe(2, "Beides", 50), recipe(3, "Nur Tofu", 10), recipe(4, "Keins")),
            listOf(
                line(1, lentils),
                line(2, lentils), line(2, tofu),
                line(3, tofu),
                line(4, riceDry),
            ),
            filter = RecipeFilter(ingredientIds = setOf(lentils.id, tofu.id)),
            sort = RecipeSort.TOTAL_TIME,
        )

        assertEquals(listOf("Beides", "Nur Tofu", "Nur Linsen"), result.titles())
        assertEquals(listOf(2, 1, 1), result.map { it.matchedIngredients })
    }

    @Test
    fun ingredientFilter_matchesOnlyTheIngredientItself() {
        val recipes = listOf(recipe(1, "Mit gekochtem Reis"), recipe(2, "Mit Reis"))
        val lines = listOf(line(1, riceCooked), line(2, riceDry))

        assertEquals(listOf("Mit Reis"), run(recipes, lines, RecipeFilter(ingredientIds = setOf(riceDry.id))).titles())
        assertEquals(
            listOf("Mit gekochtem Reis"),
            run(recipes, lines, RecipeFilter(ingredientIds = setOf(riceCooked.id))).titles(),
        )
    }

    @Test
    fun ingredientFilter_saltAndOilMatchLikeAnyOther() {
        val result = run(
            listOf(recipe(1, "Gesalzen"), recipe(2, "Dal"), recipe(3, "Tofu")),
            listOf(line(1, salt), line(1, oil), line(2, lentils), line(2, salt), line(3, tofu)),
            filter = RecipeFilter(ingredientIds = setOf(salt.id, lentils.id)),
        )

        assertEquals(listOf("Dal", "Gesalzen"), result.titles())
        assertEquals(listOf(2, 1), result.map { it.matchedIngredients })
    }

    @Test
    fun maxTotalTime_combinesWithIngredientFilter() {
        val result = run(
            listOf(
                recipe(1, "Schnell", 20),
                recipe(2, "Langsam", 60),
                recipe(3, "Schnell ohne Linsen", 20),
            ),
            listOf(line(1, lentils), line(2, lentils), line(3, tofu)),
            filter = RecipeFilter(ingredientIds = setOf(lentils.id), maxTotalMinutes = 30),
        )

        assertEquals(listOf("Schnell"), result.titles())
    }

    @Test
    fun filterOfChips_ingredientsInPickOrder_andBothTimes() {
        val chips = ChipSelection<RecipeChip>()
            .toggle(RecipeChip.WithIngredient(tofu.id))
            .toggle(RecipeChip.QUICK)
            .toggle(RecipeChip.EASY)
            .toggle(RecipeChip.WithIngredient(lentils.id))

        val filter = RecipeFilter.of(chips.active)

        assertEquals(listOf(tofu.id, lentils.id), filter.ingredientIds.toList())
        assertEquals(30, filter.maxTotalMinutes)
        assertEquals(20, filter.maxActiveMinutes)
        assertEquals(RecipeFilter(), RecipeFilter.of(emptyList()))
    }

    @Test
    fun filterOfChips_severalDishesAtOnce() {
        val chips = ChipSelection<RecipeChip>()
            .toggle(RecipeChip.OfDish(Dish.MAIN))
            .toggle(RecipeChip.OfDish(Dish.SNACK))

        assertEquals(listOf(RecipeChip.OfDish(Dish.MAIN), RecipeChip.OfDish(Dish.SNACK)), chips.active)
        assertEquals(setOf(Dish.MAIN, Dish.SNACK), RecipeFilter.of(chips.active).dishes)
    }

    @Test
    fun dishFilter_showsOnlyThatDish() {
        val recipes = listOf(
            recipe(1, "Dal"),
            recipe(2, "Skyr mit Banane").copy(dish = Dish.SNACK),
            recipe(3, "Porridge").copy(dish = Dish.BREAKFAST),
        )

        assertEquals(listOf("Skyr mit Banane"), run(recipes, filter = RecipeFilter(dishes = setOf(Dish.SNACK))).titles())
        assertEquals(listOf("Dal"), run(recipes, filter = RecipeFilter(dishes = setOf(Dish.MAIN))).titles())
        assertEquals(listOf("Porridge"), run(recipes, filter = RecipeFilter(dishes = setOf(Dish.BREAKFAST))).titles())
    }

    @Test
    fun dishFilter_severalDishesShowEitherOne() {
        val recipes = listOf(
            recipe(1, "Dal"),
            recipe(2, "Skyr mit Banane").copy(dish = Dish.SNACK),
            recipe(3, "Porridge").copy(dish = Dish.BREAKFAST),
        )

        assertEquals(listOf("Dal", "Skyr mit Banane"), run(recipes, filter = RecipeFilter(dishes = setOf(Dish.MAIN, Dish.SNACK))).titles())
    }

    @Test
    fun highlightFilter_needsEveryChosenHighlight() {
        // Per portion: Shake 40 g protein; Porridge 12 g fibre; Kraftriegel both; Reis neither.
        val recipes = listOf(recipe(1, "Shake"), recipe(2, "Porridge"), recipe(3, "Kraftriegel"), recipe(4, "Reis"))
        val lines = listOf(
            line(1, proteinPowder),
            line(2, oats, grams = 200.0),
            line(3, proteinPowder), line(3, oats, grams = 200.0),
            line(4, riceDry),
        )
        val highProtein = RecipeFilter(highlights = setOf(RecipeHighlight.HIGH_PROTEIN))
        val highFibre = RecipeFilter(highlights = setOf(RecipeHighlight.HIGH_FIBRE))
        val both = RecipeFilter(highlights = setOf(RecipeHighlight.HIGH_PROTEIN, RecipeHighlight.HIGH_FIBRE))

        assertEquals(listOf("Kraftriegel", "Shake"), run(recipes, lines, highProtein).titles())
        assertEquals(listOf("Kraftriegel", "Porridge"), run(recipes, lines, highFibre).titles())
        assertEquals(listOf("Kraftriegel"), run(recipes, lines, both).titles())
    }

    @Test
    fun highlightFilter_followsTheSetThreshold() {
        // Per portion: Shake 40 g protein, Linsen 25 g.
        val recipes = listOf(recipe(1, "Shake"), recipe(2, "Linsen"))
        val lines = listOf(line(1, proteinPowder), line(2, lentils, grams = 200.0))
        val highProtein = RecipeFilter(highlights = setOf(RecipeHighlight.HIGH_PROTEIN))
        val lowered = RecipeThresholds().with(Threshold.PROTEIN, 25)!!

        assertEquals(listOf("Shake"), run(recipes, lines, highProtein).titles())
        assertEquals(
            listOf("Linsen", "Shake"),
            RecipeQuery.run(recipes, lines, ingredients, emptyMap(), highProtein, RecipeSort.TITLE, thresholds = lowered).titles(),
        )
    }

    @Test
    fun priceBand_fromThePricePerPortion() {
        val priced = ingredients + (tofu.id to tofu.copy(price = Price(pricePerKg = 10.0, priceDate = LocalDate.of(2026, 1, 1))))
        // 2 servings: 300 g tofu is 1,50 €, 500 g 2,50 €, 1 kg 5,00 € per portion; Reis has no price.
        val recipes = listOf(recipe(1, "A"), recipe(2, "B"), recipe(3, "C"), recipe(4, "D"))
        val lines = listOf(line(1, tofu, 300.0), line(2, tofu, 500.0), line(3, tofu, 1000.0), line(4, riceDry))

        val items = RecipeQuery.run(recipes, lines, priced, emptyMap(), RecipeFilter(), RecipeSort.TITLE, today = LocalDate.of(2026, 6, 1))

        assertEquals(listOf(PriceBand.LOW, PriceBand.MID, PriceBand.HIGH, null), items.map { it.priceBand })
    }

    @Test
    fun hasLines_falseWithoutIngredients() {
        val items = run(listOf(recipe(1, "Leer"), recipe(2, "Reis")), listOf(line(2, riceDry)))

        assertEquals(listOf(false, true), items.map { it.hasLines })
    }

    @Test
    fun highlightAndDishFilter_findHighProteinSnacks() {
        val recipes = listOf(recipe(1, "Shake").copy(dish = Dish.SNACK), recipe(2, "Seitan"), recipe(3, "Apfel").copy(dish = Dish.SNACK))
        val lines = listOf(line(1, proteinPowder), line(2, proteinPowder), line(3, riceDry))
        val chips = listOf(RecipeChip.OfDish(Dish.SNACK), RecipeChip.WithHighlight(RecipeHighlight.HIGH_PROTEIN))

        assertEquals(listOf("Shake"), run(recipes, lines, RecipeFilter.of(chips)).titles())
    }

    @Test
    fun filterOfChips_highlightsCombine() {
        val chips = RecipeChip.HIGHLIGHTS.fold(ChipSelection<RecipeChip>()) { selection, chip -> selection.toggle(chip) }

        assertEquals(RecipeChip.HIGHLIGHTS, chips.active)
        assertEquals(RecipeHighlight.entries.toSet(), RecipeFilter.of(chips.active).highlights)
    }

    @Test
    fun defaultChips_mainDishOnlyWhenOneExists() {
        val main = recipe(1, "Dal")
        val snack = recipe(2, "Porridge").copy(dish = Dish.SNACK)

        assertEquals(listOf(RecipeChip.OfDish(Dish.MAIN)), RecipeChip.defaults(listOf(main, snack)))
        assertEquals(listOf(RecipeChip.OfDish(Dish.MAIN)), RecipeChip.defaults(listOf(main)))
        assertEquals(emptyList<RecipeChip>(), RecipeChip.defaults(listOf(snack)))
        assertEquals(emptyList<RecipeChip>(), RecipeChip.defaults(emptyList()))
    }

    @Test
    fun noIngredientFilter_showsAllWithZeroMatches() {
        val result = run(listOf(recipe(1, "A")), listOf(line(1, salt)))

        assertEquals(0, result.single().matchedIngredients)
    }

    @Test
    fun byTitle_blankQuery_listsAllAToZ() {
        val result = RecipeQuery.byTitle(listOf(recipe(1, "Zucchini-Pasta"), recipe(2, "Äpfel im Ofen"), recipe(3, "bohnen-Chili")), " ")

        assertEquals(listOf("Äpfel im Ofen", "bohnen-Chili", "Zucchini-Pasta"), result.map { it.title })
    }

    @Test
    fun byTitle_matchesAnywhereIgnoringCase() {
        val result = RecipeQuery.byTitle(listOf(recipe(1, "Linsen-Dal"), recipe(2, "Rote Linsensuppe"), recipe(3, "Curry")), " LINSEN")

        assertEquals(listOf("Linsen-Dal", "Rote Linsensuppe"), result.map { it.title })
    }

    @Test
    fun byTitle_matchesEveryWordInAnyOrder() {
        val recipes = listOf(recipe(1, "Curry mit roten Linsen"), recipe(2, "Linsen-Curry"), recipe(3, "Linsensuppe"), recipe(4, "Gemüse-Curry"))

        assertEquals(listOf("Curry mit roten Linsen", "Linsen-Curry"), RecipeQuery.byTitle(recipes, "  linsen  CURRY ").map { it.title })
    }

    @Test
    fun search_setsTheChipsAside() {
        val chips = listOf(RecipeChip.OfDish(Dish.MAIN), RecipeChip.QUICK)

        assertEquals(RecipeFilter(title = "porridge"), RecipeFilter.of(chips, search = "porridge"))
        assertEquals(RecipeFilter(), RecipeFilter.of(chips, search = ""))
        assertEquals(RecipeFilter(maxTotalMinutes = 30, dishes = setOf(Dish.MAIN)), RecipeFilter.of(chips))
    }

    @Test
    fun titleFilter_keepsTheSort() {
        val recipes = listOf(recipe(1, "Linsen-Curry", minutes = 45), recipe(2, "Curry mit Tofu", minutes = 20), recipe(3, "Dal", minutes = 10))

        assertEquals(
            listOf("Curry mit Tofu", "Linsen-Curry"),
            run(recipes, filter = RecipeFilter(title = "curry"), sort = RecipeSort.TOTAL_TIME).titles(),
        )
    }
}

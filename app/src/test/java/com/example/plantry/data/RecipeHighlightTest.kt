package com.example.plantry.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RecipeHighlightTest {

    private val defaults = RecipeThresholds()

    @Test
    fun of_atEachThreshold_hasAll() {
        val stats = RecipeStats(plantPoints = 5.0, proteinPerPortion = 30.0, carbsPerPortion = 50.0, kcalPerPortion = 600.0, fibrePerPortion = 10.0)

        assertEquals(RecipeHighlight.entries.toSet(), RecipeHighlight.of(stats, hasLines = true, defaults))
    }

    @Test
    fun of_justMissingEachThreshold_hasNone() {
        val stats = RecipeStats(plantPoints = 4.25, proteinPerPortion = 29.4, carbsPerPortion = 49.4, kcalPerPortion = 600.5, fibrePerPortion = 9.4)

        assertEquals(emptySet<RecipeHighlight>(), RecipeHighlight.of(stats, hasLines = true, defaults))
    }

    @Test
    fun of_judgesTheRoundedNumbersShown() {
        // Shown as 30 g, 50 g, 5 points, 600 kcal and 10 g.
        val stats = RecipeStats(plantPoints = 4.75, proteinPerPortion = 29.5, carbsPerPortion = 49.5, kcalPerPortion = 600.4, fibrePerPortion = 9.5)

        assertEquals(RecipeHighlight.entries.toSet(), RecipeHighlight.of(stats, hasLines = true, defaults))
    }

    @Test
    fun of_followsTheSetThresholds() {
        val stats = RecipeStats(plantPoints = 3.0, proteinPerPortion = 25.0, carbsPerPortion = 40.0, kcalPerPortion = 700.0, fibrePerPortion = 8.0)
        val lowered = RecipeThresholds(
            mapOf(Threshold.PLANT_POINTS to 3, Threshold.PROTEIN to 25, Threshold.CARBS to 40, Threshold.FIBRE to 8, Threshold.KCAL to 700),
        )

        assertEquals(emptySet<RecipeHighlight>(), RecipeHighlight.of(stats, hasLines = true, defaults))
        assertEquals(RecipeHighlight.entries.toSet(), RecipeHighlight.of(stats, hasLines = true, lowered))
    }

    @Test
    fun of_withoutLines_hasNone() {
        assertEquals(emptySet<RecipeHighlight>(), RecipeHighlight.of(RecipeStats(0.0, 0.0, 0.0, 0.0, 0.0), hasLines = false, defaults))
    }

    @Test
    fun of_zeroOrMissingKcal_isNotLowCalorie() {
        val zero = RecipeStats(plantPoints = 0.0, proteinPerPortion = 0.0, carbsPerPortion = 0.0, kcalPerPortion = 0.0, fibrePerPortion = 0.0)
        val missing = RecipeStats(plantPoints = 0.0, proteinPerPortion = 0.0, carbsPerPortion = 0.0)

        assertEquals(emptySet<RecipeHighlight>(), RecipeHighlight.of(zero, hasLines = true, defaults))
        assertEquals(emptySet<RecipeHighlight>(), RecipeHighlight.of(missing, hasLines = true, defaults))
    }
}

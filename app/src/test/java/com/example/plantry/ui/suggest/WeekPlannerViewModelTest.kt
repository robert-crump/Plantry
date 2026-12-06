package com.example.plantry.ui.suggest

import com.example.plantry.data.RecipeSnapshot
import com.example.plantry.data.RecipeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekPlannerViewModelTest {

    private fun card(id: Long, newPoints: Double = 0.0) =
        SuggestionCard(id, RecipeSnapshot("Rezept $id", RecipeStats(0.0, 0.0, 0.0)), null, newPoints)

    private fun ids(cards: List<SuggestionCard>) = cards.map { it.recipeId }

    @Test
    fun replaceUnticked_keepsTheTickedInPlace() {
        val cards = listOf(card(1), card(2), card(3), card(4))

        val result = WeekPlannerViewModel.replaceUnticked(cards, ticked = setOf(2, 4), fresh = listOf(card(7), card(8)))

        assertEquals(listOf(7L, 2L, 8L, 4L), ids(result))
    }

    @Test
    fun replaceUnticked_tooFewFresh_dropsTheRest_tooMany_goLast() {
        val cards = listOf(card(1), card(2), card(3))

        assertEquals(listOf(7L, 2L), ids(WeekPlannerViewModel.replaceUnticked(cards, setOf(2), listOf(card(7)))))
        assertEquals(listOf(7L, 8L, 9L), ids(WeekPlannerViewModel.replaceUnticked(emptyList(), emptySet(), listOf(card(7), card(8), card(9)))))
    }

    @Test
    fun reachesGoal_againstThePlannedWeeksExpectedPoints() {
        val plan = WeekPlan(cards = listOf(card(1, 4.0), card(2, 2.0)), expectedPoints = 27.0)

        assertTrue(plan.reachesGoal(card(1, 4.0)))
        assertFalse(plan.reachesGoal(card(2, 2.0)))
        // Already at the goal: nothing brings you there any more.
        assertFalse(plan.copy(expectedPoints = 30.0).reachesGoal(card(1, 4.0)))
    }
}

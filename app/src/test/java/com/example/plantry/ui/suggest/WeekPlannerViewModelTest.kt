package com.example.plantry.ui.suggest

import com.example.plantry.data.RecipeSnapshot
import com.example.plantry.data.RecipeStats
import org.junit.Assert.assertEquals
import org.junit.Test

class WeekPlannerViewModelTest {

    private fun card(id: Long) = SuggestionCard(id, RecipeSnapshot("Rezept $id", RecipeStats(0.0, 0.0, 0.0)), null, 0.0)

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
}

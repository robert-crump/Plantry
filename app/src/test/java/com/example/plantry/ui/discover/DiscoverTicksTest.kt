package com.example.plantry.ui.discover

import androidx.lifecycle.SavedStateHandle
import com.example.plantry.data.RecipeSnapshot
import com.example.plantry.data.RecipeStats
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class DiscoverTicksTest {

    private fun handle(nextWeek: Boolean, vararg ticked: Long) = SavedStateHandle(
        mapOf(DiscoverViewModel.NEXT_WEEK to nextWeek, DiscoverViewModel.TICKED to ticked),
    )

    private fun ticks(handle: SavedStateHandle) = handle.get<LongArray>(DiscoverViewModel.TICKED)!!

    @Test
    fun showWeek_anotherWeek_clearsTheTicks() {
        val handle = handle(nextWeek = false, 1, 2)

        DiscoverViewModel.showWeek(handle, nextWeek = true)

        assertEquals(true, handle.get<Boolean>(DiscoverViewModel.NEXT_WEEK))
        assertArrayEquals(LongArray(0), ticks(handle))
    }

    @Test
    fun showWeek_theWeekShown_keepsTheTicks() {
        val handle = handle(nextWeek = true, 1, 2)

        DiscoverViewModel.showWeek(handle, nextWeek = true)

        assertArrayEquals(longArrayOf(1, 2), ticks(handle))
    }

    @Test
    fun comingFromAnotherTab_backToThisWeek_unlessTicked() {
        val ticked = handle(nextWeek = true, 3)
        DiscoverViewModel.showThisWeekUnlessTicked(ticked)
        assertEquals(true, ticked.get<Boolean>(DiscoverViewModel.NEXT_WEEK))
        assertArrayEquals(longArrayOf(3), ticks(ticked))

        val untouched = handle(nextWeek = true)
        DiscoverViewModel.showThisWeekUnlessTicked(untouched)
        assertEquals(false, untouched.get<Boolean>(DiscoverViewModel.NEXT_WEEK))
    }

    @Test
    fun schedule_byDate_sharedDaysKeepTheTickOrder() {
        val monday = LocalDate.of(2026, 10, 12)
        fun recipe(id: Long, date: LocalDate) = ScheduledRecipe(id, RecipeSnapshot("Rezept $id", RecipeStats(0.0, 0.0, 0.0)), date)

        val sorted = ScheduleViewModel.byDate(
            listOf(recipe(1, monday.plusDays(2)), recipe(2, monday), recipe(3, monday.plusDays(2)), recipe(4, monday)),
            tickOrder = listOf(3L, 4L, 1L, 2L),
        )

        assertEquals(listOf(4L, 2L, 3L, 1L), sorted.map { it.recipeId })
    }
}

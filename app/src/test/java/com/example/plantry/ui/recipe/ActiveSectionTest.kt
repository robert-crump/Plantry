package com.example.plantry.ui.recipe

import com.example.plantry.ui.recipe.DetailSection.INFO
import com.example.plantry.ui.recipe.DetailSection.INGREDIENTS
import com.example.plantry.ui.recipe.DetailSection.NOTES
import com.example.plantry.ui.recipe.DetailSection.NUTRITION
import com.example.plantry.ui.recipe.DetailSection.STEPS
import org.junit.Assert.assertEquals
import org.junit.Test

class ActiveSectionTest {
    private val anchors = listOf(
        SectionAnchor(INGREDIENTS, 2),
        SectionAnchor(STEPS, 4),
        SectionAnchor(NUTRITION, 6),
        SectionAnchor(NOTES, 8),
        SectionAnchor(INFO, 10),
    )

    private fun active(first: Int, last: Int, tops: Map<Int, Int>, bottom: Boolean = false) =
        activeSection(anchors, first, last, tops, stickyBottom = 100, atBottom = bottom)

    @Test
    fun `before the first heading reaches the tabs the first tab is active`() {
        assertEquals(INGREDIENTS, active(0, 2, mapOf(2 to 600)))
    }

    @Test
    fun `a heading that reached the tab row is active`() {
        assertEquals(STEPS, active(3, 6, mapOf(4 to 100, 6 to 500)))
    }

    @Test
    fun `a heading just below the tab row is not active yet`() {
        assertEquals(INGREDIENTS, active(1, 5, mapOf(2 to 100, 4 to 101)))
    }

    @Test
    fun `headings scrolled out above count as passed`() {
        assertEquals(NUTRITION, active(7, 9, mapOf(8 to 400)))
    }

    @Test
    fun `at the bottom the last visible heading wins even below the tab row`() {
        assertEquals(INFO, active(7, 11, mapOf(8 to 150, 10 to 300), bottom = true))
    }

    @Test
    fun `at the bottom a final section whose heading is off screen does not win`() {
        assertEquals(NOTES, active(7, 9, mapOf(8 to 150), bottom = true))
    }
}

package com.example.plantry.ui.recipe

import com.example.plantry.data.PageEdit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeEditUiStateTest {

    private val loaded = RecipeForm(title = "Croque", servings = "2")

    @Test
    fun newRecipe_withEmptyForm_hasNoChanges() {
        assertFalse(RecipeEditUiState().hasChanges)
    }

    @Test
    fun newRecipe_withInput_hasChanges() {
        assertTrue(RecipeEditUiState(form = RecipeForm(title = "Croque")).hasChanges)
    }

    @Test
    fun savedRecipe_asLoaded_hasNoChanges() {
        assertFalse(RecipeEditUiState(form = loaded, loadedForm = loaded).hasChanges)
    }

    @Test
    fun savedRecipe_edited_hasChanges() {
        assertTrue(RecipeEditUiState(form = loaded.copy(title = "Croque Monsieur"), loadedForm = loaded).hasChanges)
    }

    @Test
    fun savedRecipe_editedBackToLoaded_hasNoChanges() {
        val retyped = loaded.copy(servings = "3").copy(servings = "2")
        assertFalse(RecipeEditUiState(form = retyped, loadedForm = loaded).hasChanges)
    }

    @Test
    fun scan_alwaysHasChanges() {
        assertTrue(RecipeEditUiState(scanning = true).hasChanges)
    }

    @Test
    fun skippedScan_withItsPhoto_hasChanges() {
        assertTrue(RecipeEditUiState(photo = ByteArray(1), photoChanged = true).hasChanges)
    }

    @Test
    fun savedRecipe_withItsPages_hasNoChanges() {
        assertFalse(RecipeEditUiState(form = loaded, loadedForm = loaded, pages = pages).hasChanges)
    }

    @Test
    fun removedPage_hasChanges_andIsNoLongerShown() {
        val state = RecipeEditUiState(form = loaded, loadedForm = loaded, pages = pages, pageEdits = listOf(PageEdit(0), PageEdit(2)))

        assertTrue(state.hasChanges)
        assertEquals(listOf<Byte>(0, 2), state.shownPhotos.map { it.single() })
    }

    @Test
    fun movedOrTurnedPage_hasChanges() {
        val moved = listOf(PageEdit(1), PageEdit(0), PageEdit(2))
        val turned = listOf(PageEdit(0), PageEdit(1, quarterTurns = 1), PageEdit(2))

        assertTrue(RecipeEditUiState(form = loaded, loadedForm = loaded, pages = pages, pageEdits = moved).hasChanges)
        assertTrue(RecipeEditUiState(form = loaded, loadedForm = loaded, pages = pages, pageEdits = turned).hasChanges)
    }

    @Test
    fun pagesPutBackAsStored_haveNoChanges() {
        val asStored = listOf(PageEdit(0), PageEdit(1), PageEdit(2))

        assertFalse(RecipeEditUiState(form = loaded, loadedForm = loaded, pages = pages, pageEdits = asStored).hasChanges)
    }

    @Test
    fun turningAPage_fourTimes_putsItBack() {
        val stored = RecipeEditUiState(form = loaded, loadedForm = loaded, pages = pages)

        val once = stored.withPageTurned(1)
        assertEquals(listOf(0, 1, 0), once.shownPages.map { it.quarterTurns })
        assertTrue(once.hasChanges)

        val fourTimes = once.withPageTurned(1).withPageTurned(1).withPageTurned(1)
        assertFalse(fourTimes.hasChanges)
    }

    @Test
    fun movingAPage_keepsItsTurns_andMovingItBack_hasNoChanges() {
        val stored = RecipeEditUiState(form = loaded, loadedForm = loaded, pages = pages)

        val moved = stored.withPageTurned(2).withPageMoved(2, 0)
        assertEquals(listOf(PageEdit(2, 1), PageEdit(0), PageEdit(1)), moved.shownPages)

        assertFalse(stored.withPageMoved(0, 2).withPageMoved(2, 0).hasChanges)
    }

    @Test
    fun removingAMovedPage_removesThatOne() {
        val state = RecipeEditUiState(form = loaded, loadedForm = loaded, pages = pages).withPageMoved(2, 0).withPageRemoved(0)

        assertEquals(listOf<Byte>(0, 1), state.shownPhotos.map { it.single() })
    }

    private val pages = List(3) { ByteArray(1) { _ -> it.toByte() } }
}

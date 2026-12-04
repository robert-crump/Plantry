package com.example.plantry.data

import com.example.plantry.data.backup.FakePhotoStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeRepositoryTest {

    private val dao = FakeRecipeDao()
    private val repository = RecipeRepository(
        dao,
        IngredientRepository(FakeIngredientDao()),
        RecipePhotoRepository(FakePhotoStore()),
        BookSession(),
        transaction = Transaction.None,
    )

    private val sweetPotato = RecipeIngredientDraft(300.0, LineUnit.Grams, ingredientId = 1, wording = "1 große Süßkartoffel")
    private val lentils = RecipeIngredientDraft(200.0, LineUnit.Grams, ingredientId = 2)

    private fun draft(
        servings: Int = 4,
        lines: List<RecipeIngredientDraft> = listOf(sweetPotato, lentils),
    ) = RecipeDraft(
        title = "Linsen-Dal",
        source = "Kochbuch",
        page = 42,
        servings = servings,
        totalTimeMinutes = 30,
        lines = lines,
    )

    @Test
    fun create_storesAllFieldsAndTrimsText() = runTest {
        val id = repository.create(draft().copy(title = "  Linsen-Dal ", source = " Kochbuch  "))

        assertEquals(
            Recipe(
                id = id,
                title = "Linsen-Dal",
                source = "Kochbuch",
                page = 42,
                servings = 4,
                totalTimeMinutes = 30,
                modified = false,
            ),
            repository.getRecipe(id),
        )
    }

    @Test
    fun update_replacesFieldsOfExistingRecipe() = runTest {
        val id = repository.create(draft())

        repository.update(id, draft().copy(title = "Chili", page = null, servings = 6))

        val updated = repository.getRecipe(id)!!
        assertEquals("Chili", updated.title)
        assertNull(updated.page)
        assertEquals(6, updated.servings)
        assertEquals(1, repository.observeRecipes().first().size)
    }

    @Test
    fun create_storesLinesInOrderWithTrimmedWordingAndIsNotModified() = runTest {
        val id = repository.create(draft(lines = listOf(sweetPotato.copy(wording = " 1 Süßkartoffel "), lentils.copy(wording = " "))))

        assertEquals(
            listOf(sweetPotato.copy(wording = "1 Süßkartoffel"), lentils),
            repository.getLines(id).map { it.toDraft() },
        )
        assertEquals(listOf(0, 1), repository.getLines(id).map { it.position })
        assertFalse(repository.getRecipe(id)!!.modified)
    }

    @Test
    fun update_withSameLines_doesNotFlagModified() = runTest {
        val id = repository.create(draft())

        repository.update(id, draft().copy(title = "Dal", servings = 2))

        assertFalse(repository.getRecipe(id)!!.modified)
    }

    @Test
    fun update_withEditedLine_replacesLinesAndFlagsModified() = runTest {
        val id = repository.create(draft())

        repository.update(id, draft(lines = listOf(sweetPotato, lentils.copy(amount = 300.0))))

        assertEquals(listOf(300.0, 300.0), repository.getLines(id).map { it.amount })
        assertTrue(repository.getRecipe(id)!!.modified)
    }

    @Test
    fun update_withAddedOrDeletedLine_flagsModified() = runTest {
        val added = repository.create(draft())
        val deleted = repository.create(draft())

        repository.update(added, draft(lines = listOf(sweetPotato, lentils, sweetPotato)))
        repository.update(deleted, draft(lines = listOf(lentils)))

        assertTrue(repository.getRecipe(added)!!.modified)
        assertTrue(repository.getRecipe(deleted)!!.modified)
        assertEquals(listOf(lentils), repository.getLines(deleted).map { it.toDraft() })
    }

    @Test
    fun update_staysModifiedOnceFlagged() = runTest {
        val id = repository.create(draft())
        repository.update(id, draft(lines = listOf(lentils)))

        repository.update(id, draft(lines = listOf(lentils)).copy(title = "Dal"))

        assertTrue(repository.getRecipe(id)!!.modified)
    }

    @Test
    fun setNotes_storesTrimmedText_blankClears() = runTest {
        val id = repository.create(draft())

        repository.setNotes(id, "  Nächstes Mal halb so viel Chili.\nSpargel → Zucchini \n")
        assertEquals("Nächstes Mal halb so viel Chili.\nSpargel → Zucchini", repository.getRecipe(id)!!.notes)

        repository.setNotes(id, " \n ")
        assertEquals("", repository.getRecipe(id)!!.notes)
    }

    @Test
    fun setSteps_parsesLines_blankClears() = runTest {
        val id = repository.create(draft())

        repository.setSteps(id, "1. Zwiebel würfeln \n\n  2) Anbraten\nAblöschen\n")
        assertEquals(listOf("Zwiebel würfeln", "Anbraten", "Ablöschen"), repository.getRecipe(id)!!.steps)

        repository.setSteps(id, " \n ")
        assertEquals(emptyList<String>(), repository.getRecipe(id)!!.steps)
    }

    @Test
    fun update_keepsNotes() = runTest {
        val id = repository.create(draft())
        repository.setNotes(id, "Mehr Zitrone")

        repository.update(id, draft().copy(title = "Dal"))

        assertEquals("Mehr Zitrone", repository.getRecipe(id)!!.notes)
    }

    /**
     * A [Recipe] field the editor's [RecipeDraft] doesn't have is wiped by [RecipeRepository.update]
     * unless it is kept there, as [Recipe.notes] is. A new such field fails here until it is kept
     * (with a test like [update_keepsNotes]) and added to this list.
     */
    @Test
    fun update_keepsEveryFieldTheEditorDoesNotOwn() {
        fun fieldsOf(type: Class<*>) =
            type.declaredFields.filterNot { java.lang.reflect.Modifier.isStatic(it.modifiers) }.map { it.name }.toSet()

        val notInEditor = fieldsOf(Recipe::class.java) - fieldsOf(RecipeDraft::class.java)

        assertEquals(setOf("id", "modified", "notes"), notInEditor)
    }

    @Test
    fun delete_removesRecipe()= runTest {
        val keep = repository.create(draft().copy(title = "Chili"))
        val remove = repository.create(draft())

        repository.delete(remove)

        assertNull(repository.getRecipe(remove))
        assertEquals(listOf(keep), repository.observeRecipes().first().map { it.id })
    }

    @Test
    fun observeRecipe_emitsCurrentState() = runTest {
        val id = repository.create(draft())

        assertEquals("Linsen-Dal", repository.observeRecipe(id).first()?.title)
        repository.delete(id)
        assertNull(repository.observeRecipe(id).first())
    }
}

/** In-memory [RecipeDao] mirroring Room's id generation, ordering and cascading line deletes. */
internal class FakeRecipeDao : RecipeDao {
    private val recipes = MutableStateFlow<Map<Long, Recipe>>(emptyMap())
    private val lines = MutableStateFlow<List<RecipeIngredient>>(emptyList())
    private var nextId = 1L
    private var nextLineId = 1L

    override fun observeAll(): Flow<List<Recipe>> =
        recipes.map { all -> all.values.sortedBy { it.title.lowercase() } }

    override fun observeById(id: Long): Flow<Recipe?> = recipes.map { it[id] }

    override suspend fun getById(id: Long): Recipe? = recipes.value[id]

    override suspend fun insert(recipe: Recipe): Long {
        val id = nextId++
        recipes.value += id to recipe.copy(id = id)
        return id
    }

    override suspend fun update(recipe: Recipe) {
        if (recipe.id in recipes.value) recipes.value += recipe.id to recipe
    }

    override suspend fun updateNotes(id: Long, notes: String) {
        recipes.value[id]?.let { recipes.value += id to it.copy(notes = notes) }
    }

    override suspend fun updateSteps(id: Long, steps: String) {
        recipes.value[id]?.let { recipes.value += id to it.copy(steps = CookingSteps.Converter().fromText(steps)) }
    }

    override suspend fun deleteById(id: Long) {
        recipes.value -= id
        deleteLines(id)
    }

    override fun observeLines(recipeId: Long): Flow<List<RecipeLine>> =
        observeAllLines().map { all -> all.filter { it.recipeId == recipeId }.sortedBy { it.position } }

    override suspend fun getLines(recipeId: Long): List<RecipeLine> = observeLines(recipeId).first()

    override suspend fun getAllLines(): List<RecipeLine> = observeAllLines().first()

    /** Without units, so lines in g and ml only have grams. */
    override fun observeAllLines(): Flow<List<RecipeLine>> = lines.map { all ->
        all.map { RecipeLine(it.id, it.recipeId, it.position, it.amount, it.unit, it.ingredientId, it.wording) }
    }

    override suspend fun insertLines(lines: List<RecipeIngredient>) {
        this.lines.value += lines.map { it.copy(id = nextLineId++) }
    }

    override suspend fun deleteLines(recipeId: Long) {
        lines.value = lines.value.filter { it.recipeId != recipeId }
    }
}

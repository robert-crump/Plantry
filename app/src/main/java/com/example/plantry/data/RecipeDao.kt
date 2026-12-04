package com.example.plantry.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RecipeDao {

    @Query("SELECT * FROM recipes ORDER BY title COLLATE NOCASE")
    fun observeAll(): Flow<List<Recipe>>

    @Query("SELECT * FROM recipes WHERE id = :id")
    fun observeById(id: Long): Flow<Recipe?>

    @Query("SELECT * FROM recipes WHERE id = :id")
    suspend fun getById(id: Long): Recipe?

    @Insert
    suspend fun insert(recipe: Recipe): Long

    @Update
    suspend fun update(recipe: Recipe)

    @Query("UPDATE recipes SET notes = :notes WHERE id = :id")
    suspend fun updateNotes(id: Long, notes: String)

    /** [steps] as stored, see [CookingSteps.text]; the converter only applies to the entity's field. */
    @Query("UPDATE recipes SET steps = :steps WHERE id = :id")
    suspend fun updateSteps(id: Long, steps: String)

    @Query("DELETE FROM recipes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("$LINES WHERE ri.recipeId = :recipeId ORDER BY ri.position")
    fun observeLines(recipeId: Long): Flow<List<RecipeLine>>

    @Query("$LINES WHERE ri.recipeId = :recipeId ORDER BY ri.position")
    suspend fun getLines(recipeId: Long): List<RecipeLine>

    @Query(LINES)
    suspend fun getAllLines(): List<RecipeLine>

    @Query(LINES)
    fun observeAllLines(): Flow<List<RecipeLine>>

    @Insert
    suspend fun insertLines(lines: List<RecipeIngredient>)

    @Query("DELETE FROM recipe_ingredients WHERE recipeId = :recipeId")
    suspend fun deleteLines(recipeId: Long)

    /** Inserts [recipe] with [lines] and returns the new recipe id. */
    @Transaction
    suspend fun insertWithLines(recipe: Recipe, lines: List<RecipeIngredientDraft>): Long {
        val id = insert(recipe)
        insertLines(lines.toEntities(id))
        return id
    }

    /** Updates [recipe] and replaces all of its lines with [lines]. */
    @Transaction
    suspend fun updateWithLines(recipe: Recipe, lines: List<RecipeIngredientDraft>) {
        update(recipe)
        deleteLines(recipe.id)
        insertLines(lines.toEntities(recipe.id))
    }

    companion object {
        /** The lines with the grams per unit of their ingredient, see [RecipeLine]; g and ml match no unit row. */
        const val LINES = "SELECT ri.*, u.gramsPerUnit AS unitGrams FROM recipe_ingredients ri " +
            "LEFT JOIN ingredient_units u ON u.ingredientId = ri.ingredientId AND u.unit = ri.unit"
    }
}

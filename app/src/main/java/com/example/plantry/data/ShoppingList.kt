package com.example.plantry.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Collator
import java.util.Locale

/**
 * A recipe on the Einkaufsliste; each recipe is on it at most once. Its ingredients are scaled to
 * [servings], or taken as written while that is null. Deleting the recipe removes it.
 */
@Entity(
    tableName = "shopping_recipes",
    foreignKeys = [
        ForeignKey(entity = Recipe::class, parentColumns = ["id"], childColumns = ["recipeId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class ShoppingRecipe(@PrimaryKey val recipeId: Long, val servings: Int? = null)

/**
 * A ticked item of the Einkaufsliste: the ingredient with the [amounts] it was ticked for (see
 * [ShoppingItem.amountsKey]). It only counts while the item's amounts are still the same, so an item
 * whose amounts change is unticked again.
 */
@Entity(
    tableName = "shopping_ticks",
    foreignKeys = [
        ForeignKey(entity = Ingredient::class, parentColumns = ["id"], childColumns = ["ingredientId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class ShoppingTick(@PrimaryKey val ingredientId: Long, val amounts: String)

@Dao
interface ShoppingDao {
    @Query("SELECT * FROM shopping_recipes ORDER BY recipeId")
    fun observeRecipes(): Flow<List<ShoppingRecipe>>

    @Query("SELECT * FROM shopping_ticks ORDER BY ingredientId")
    fun observeTicks(): Flow<List<ShoppingTick>>

    @Query("SELECT * FROM shopping_recipes ORDER BY recipeId")
    suspend fun getRecipes(): List<ShoppingRecipe>

    @Query("SELECT * FROM shopping_ticks ORDER BY ingredientId")
    suspend fun getTicks(): List<ShoppingTick>

    /** Ids of the recipes in [ids] that are on the list. */
    @Query("SELECT recipeId FROM shopping_recipes WHERE recipeId IN (:ids)")
    suspend fun listed(ids: Collection<Long>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRecipes(recipes: List<ShoppingRecipe>)

    @Query("UPDATE shopping_recipes SET servings = :servings WHERE recipeId = :recipeId")
    suspend fun setServings(recipeId: Long, servings: Int?)

    @Query("DELETE FROM shopping_recipes WHERE recipeId IN (:ids)")
    suspend fun deleteRecipes(ids: Collection<Long>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTicks(ticks: List<ShoppingTick>)

    @Query("DELETE FROM shopping_ticks WHERE ingredientId = :ingredientId")
    suspend fun deleteTick(ingredientId: Long)

    @Query("DELETE FROM shopping_recipes")
    suspend fun deleteAllRecipes()

    @Query("DELETE FROM shopping_ticks")
    suspend fun deleteAllTicks()
}

/** One amount of an item in one unit, e.g. 2 Zehen. */
data class ShoppingAmount(val amount: Double, val unit: LineUnit) {
    /** E.g. "2 Zehen", "½ Dose", "250 g". */
    val text: String get() = "${LineAmount.amount(amount, unit)} ${LineAmount.word(unit, amount)}"
}

/** An ingredient of the recipes on the list, with its amounts summed per unit. */
data class ShoppingItem(
    val ingredientId: Long,
    val name: String,
    val section: StoreSection,
    /** One per unit, counted units first, then g and ml; empty when every line has no amount. */
    val amounts: List<ShoppingAmount>,
    val ticked: Boolean,
    /** False when the ingredient has no price yet; see [ShoppingListContent.missingPrices]. */
    val priced: Boolean = true,
) {
    /** E.g. "2 Zehen + 10 g"; empty without amounts. */
    val amountText: String get() = amounts.joinToString(" + ") { it.text }

    /** What a tick is stored with, e.g. "CLOVE=2;G=10": it only counts while the amounts are the same. */
    val amountsKey: String get() = amountsKey(amounts)

    companion object {
        fun amountsKey(amounts: List<ShoppingAmount>): String = amounts.joinToString(";") {
            "${it.unit.code}=${BigDecimal.valueOf(it.amount).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()}"
        }
    }
}

/** A store section with its items, alphabetical. */
data class ShoppingSection(val section: StoreSection, val items: List<ShoppingItem>)

/** A recipe on the list, with the servings its ingredients are counted for. */
data class ShoppingListRecipe(val recipeId: Long, val title: String, val servings: Int) {
    val canAddServing: Boolean get() = servings < MAX_SERVINGS
    val canRemoveServing: Boolean get() = servings > MIN_SERVINGS

    companion object {
        const val MIN_SERVINGS = 1
        const val MAX_SERVINGS = 99
    }
}

/** The Einkaufsliste as shown: its recipes by title, and their ingredients by store section. */
data class ShoppingListContent(val recipes: List<ShoppingListRecipe>, val sections: List<ShoppingSection>) {
    /** The items still to buy, the cart's badge. */
    val openCount: Int get() = sections.sumOf { section -> section.items.count { !it.ticked } }

    val isEmpty: Boolean get() = recipes.isEmpty()

    /** "Preise fehlen": the items without a price, ticked or not, in the order shown above. */
    val missingPrices: List<ShoppingItem> get() = sections.flatMap { section -> section.items.filterNot { it.priced } }

    companion object {
        val EMPTY = ShoppingListContent(emptyList(), emptyList())

        /**
         * The [listed] recipes' lines summed per ingredient and unit, in [StoreSection] order and
         * alphabetical within a section; an item is ticked if [ticks] has it with its current amounts.
         * A recipe in [servings] has its lines scaled from its own servings to those. Recipes or
         * ingredients that are missing are skipped.
         */
        fun of(
            listed: Collection<Long>,
            recipes: List<Recipe>,
            lines: List<RecipeLine>,
            ingredients: Map<Long, Ingredient>,
            ticks: List<ShoppingTick>,
            servings: Map<Long, Int> = emptyMap(),
            locale: Locale = Locale.GERMAN,
        ): ShoppingListContent {
            val collator = Collator.getInstance(locale)
            val ids = listed.toSet()
            val listedRecipes = recipes.filter { it.id in ids }
            val shownRecipes = listedRecipes
                .map { ShoppingListRecipe(it.id, it.title, servings[it.id] ?: it.servings) }
                .sortedWith(compareBy(collator) { it.title })
            val recipeIds = shownRecipes.mapTo(mutableSetOf()) { it.recipeId }
            val factors = listedRecipes.associate { recipe ->
                val target = servings[recipe.id]
                recipe.id to if (target == null || recipe.servings <= 0) 1.0 else target.toDouble() / recipe.servings
            }
            val tickedAmounts = ticks.associate { it.ingredientId to it.amounts }
            val items = lines.filter { it.recipeId in recipeIds }
                .groupBy { it.ingredientId }
                .mapNotNull { (ingredientId, ingredientLines) ->
                    val ingredient = ingredients[ingredientId] ?: return@mapNotNull null
                    val amounts = ingredientLines.filter { it.amount > 0 }
                        .groupBy { it.unit }
                        .map { (unit, unitLines) -> ShoppingAmount(unitLines.sumOf { it.amount * factors.getValue(it.recipeId) }, unit) }
                        .sortedBy { unitOrder(it.unit) }
                    val key = ShoppingItem.amountsKey(amounts)
                    ShoppingItem(
                        ingredientId, ingredient.name.trim(), ingredient.storeSection, amounts, tickedAmounts[ingredientId] == key,
                        priced = ingredient.price != null,
                    )
                }
            val sections = items.groupBy { it.section }
                .toSortedMap()
                .map { (section, sectionItems) -> ShoppingSection(section, sectionItems.sortedWith(compareBy(collator) { it.name })) }
            return ShoppingListContent(shownRecipes, sections)
        }

        /** Counted units in [PieceUnit] order, then g, then ml. */
        private fun unitOrder(unit: LineUnit): Int = when (unit) {
            is LineUnit.Of -> unit.unit.ordinal
            LineUnit.Grams -> PieceUnit.entries.size
            LineUnit.Milliliters -> PieceUnit.entries.size + 1
        }
    }
}

/**
 * The Einkaufsliste: which recipes are on it and which of their ingredients are ticked off. Its
 * items are worked out from the recipes as they are now, see [ShoppingListContent.of]. Independent
 * of Geplant: cooking or unplanning a recipe leaves it on the list.
 */
class ShoppingList(
    private val dao: ShoppingDao,
    private val recipeRepository: RecipeRepository,
    private val ingredientRepository: IngredientRepository,
    private val transaction: Transaction,
) {
    fun observe(): Flow<ShoppingListContent> = combine(
        dao.observeRecipes(),
        dao.observeTicks(),
        recipeRepository.observeRecipes(),
        recipeRepository.observeAllLines(),
        ingredientRepository.observeBook(),
    ) { listed, ticks, recipes, lines, book ->
        ShoppingListContent.of(
            listed.map { it.recipeId }, recipes, lines, book.byId, ticks,
            servings = listed.mapNotNull { listedRecipe -> listedRecipe.servings?.let { listedRecipe.recipeId to it } }.toMap(),
        )
    }

    /** Whether the recipe is on the list. */
    fun observeListed(recipeId: Long): Flow<Boolean> = dao.observeRecipes().map { listed -> listed.any { it.recipeId == recipeId } }

    /** Puts the recipes on the list; returns those that weren't on it yet, for [remove] as undo. */
    suspend fun add(recipeIds: Collection<Long>): List<Long> = transaction {
        val already = dao.listed(recipeIds).toSet()
        val added = recipeIds.distinct().filter { it !in already }
        dao.insertRecipes(added.map(::ShoppingRecipe))
        added
    }

    suspend fun remove(recipeIds: Collection<Long>) = dao.deleteRecipes(recipeIds)

    /** Takes the recipe off; returns how it was on the list, for [putBack] as undo, or null if it wasn't. */
    suspend fun remove(recipeId: Long): ShoppingRecipe? = transaction {
        dao.getRecipes().find { it.recipeId == recipeId }?.also { dao.deleteRecipes(listOf(recipeId)) }
    }

    /** Undoes [remove] with the servings it had. */
    suspend fun putBack(recipe: ShoppingRecipe) = dao.insertRecipes(listOf(recipe))

    /** Counts the recipe's ingredients for [servings], within [ShoppingListRecipe.MIN_SERVINGS] and [ShoppingListRecipe.MAX_SERVINGS]. */
    suspend fun setServings(recipeId: Long, servings: Int) =
        dao.setServings(recipeId, servings.coerceIn(ShoppingListRecipe.MIN_SERVINGS, ShoppingListRecipe.MAX_SERVINGS))

    /** Ticks the item off for its current amounts, or unticks it. */
    suspend fun setTicked(item: ShoppingItem, ticked: Boolean) {
        if (ticked) dao.upsertTicks(listOf(ShoppingTick(item.ingredientId, item.amountsKey))) else dao.deleteTick(item.ingredientId)
    }

    /** What [clear] removed, for [restore]. */
    data class Cleared(val recipes: List<ShoppingRecipe>, val ticks: List<ShoppingTick>)

    /** "Einkaufsliste leeren": every recipe and every tick. */
    suspend fun clear(): Cleared = transaction {
        Cleared(dao.getRecipes(), dao.getTicks()).also {
            dao.deleteAllRecipes()
            dao.deleteAllTicks()
        }
    }

    /** Undoes [clear]; recipes deleted in the meantime stay gone. */
    suspend fun restore(cleared: Cleared) = transaction {
        dao.insertRecipes(cleared.recipes.filter { recipeRepository.getRecipe(it.recipeId) != null })
        val ingredients = ingredientRepository.observeBook().first().byId
        dao.upsertTicks(cleared.ticks.filter { it.ingredientId in ingredients })
    }
}

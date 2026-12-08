package com.example.plantry.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShoppingListContentTest {

    private val garlic = ingredient(1, "Knoblauch", StoreSection.PRODUCE)
    private val onion = ingredient(2, "Zwiebel", StoreSection.PRODUCE)
    private val rice = ingredient(3, "Reis", StoreSection.DRY_GOODS)
    private val feta = ingredient(4, "Feta", StoreSection.DAIRY_CHILLED)
    private val salt = ingredient(5, "Salz", StoreSection.OTHER)
    private val apple = ingredient(6, "Äpfel", StoreSection.PRODUCE)
    private val ingredients = listOf(garlic, onion, rice, feta, salt, apple).associateBy { it.id }

    private val curry = Recipe(10, "Curry", "", null, 2, totalTimeMinutes = null)
    private val dal = Recipe(11, "Dal", "", null, 2, totalTimeMinutes = null)
    private val chili = Recipe(12, "Chili", "", null, 2, totalTimeMinutes = null)
    private val recipes = listOf(curry, dal, chili)

    private var nextLineId = 1L
    private val lines = listOf(
        line(curry, garlic, 2.0, LineUnit.Of(PieceUnit.CLOVE)),
        line(curry, onion, 1.0, LineUnit.Of(PieceUnit.PIECE)),
        line(curry, rice, 150.0, LineUnit.Grams),
        line(curry, salt, 0.0, LineUnit.Grams),
        line(dal, garlic, 10.0, LineUnit.Grams),
        line(dal, garlic, 1.0, LineUnit.Of(PieceUnit.CLOVE)),
        line(dal, onion, 2.0, LineUnit.Of(PieceUnit.PIECE)),
        line(dal, apple, 0.5, LineUnit.Of(PieceUnit.PIECE)),
        line(chili, feta, 200.0, LineUnit.Grams),
    )

    @Test
    fun of_sumsEachIngredientPerUnit_countedUnitsFirst() {
        val content = ShoppingListContent.of(listOf(10L, 11L), recipes, lines, ingredients, emptyList())

        val items = content.sections.flatMap { it.items }.associateBy { it.name }
        assertEquals("3 Zehen + 10 g", items.getValue("Knoblauch").amountText)
        assertEquals("3 Stück", items.getValue("Zwiebel").amountText)
        assertEquals("150 g", items.getValue("Reis").amountText)
        assertEquals("½ Stück", items.getValue("Äpfel").amountText)
    }

    @Test
    fun of_leavesOutRecipesNotOnTheList() {
        val content = ShoppingListContent.of(listOf(12L), recipes, lines, ingredients, emptyList())

        assertEquals(listOf(ShoppingListRecipe(12, "Chili", servings = 2)), content.recipes)
        assertEquals(listOf("Feta"), content.sections.flatMap { it.items }.map { it.name })
    }

    @Test
    fun of_groupsByStoreSectionInStoreOrder_alphabeticalWithin() {
        val content = ShoppingListContent.of(listOf(10L, 11L, 12L), recipes, lines, ingredients, emptyList())

        assertEquals(
            listOf(StoreSection.PRODUCE, StoreSection.DRY_GOODS, StoreSection.DAIRY_CHILLED, StoreSection.OTHER),
            content.sections.map { it.section },
        )
        assertEquals(listOf("Äpfel", "Knoblauch", "Zwiebel"), content.sections.first().items.map { it.name })
        assertEquals(listOf("Chili", "Curry", "Dal"), content.recipes.map { it.title })
    }

    @Test
    fun of_scalesARecipeToItsServingsOnTheList() {
        val content = ShoppingListContent.of(listOf(10L, 11L), recipes, lines, ingredients, emptyList(), servings = mapOf(10L to 4, 11L to 3))

        val items = content.sections.flatMap { it.items }.associateBy { it.name }
        // Curry doubled (2 → 4), Dal × 1.5 (2 → 3).
        assertEquals("5½ Zehen + 15 g", items.getValue("Knoblauch").amountText)
        assertEquals("5 Stück", items.getValue("Zwiebel").amountText)
        assertEquals("300 g", items.getValue("Reis").amountText)
        assertEquals("¾ Stück", items.getValue("Äpfel").amountText)
        assertEquals(listOf(4, 3), content.recipes.map { it.servings })
    }

    @Test
    fun of_recipeWithoutServingsOnTheList_countsItsOwn() {
        val content = ShoppingListContent.of(listOf(10L), recipes, lines, ingredients, emptyList())

        assertEquals(2, content.recipes.single().servings)
        assertEquals("150 g", content.sections.flatMap { it.items }.single { it.name == "Reis" }.amountText)
    }

    @Test
    fun of_itemWithoutAmounts_showsNoAmount() {
        val content = ShoppingListContent.of(listOf(10L), recipes, lines, ingredients, emptyList())

        val salt = content.sections.flatMap { it.items }.single { it.name == "Salz" }
        assertEquals("", salt.amountText)
    }

    @Test
    fun tick_countsOnlyWhileTheAmountsAreTheSame() {
        val curryOnly = ShoppingListContent.of(listOf(10L), recipes, lines, ingredients, emptyList())
        val onions = curryOnly.sections.flatMap { it.items }.single { it.name == "Zwiebel" }
        val tick = ShoppingTick(onion.id, onions.amountsKey)

        val ticked = ShoppingListContent.of(listOf(10L), recipes, lines, ingredients, listOf(tick))
        val withDal = ShoppingListContent.of(listOf(10L, 11L), recipes, lines, ingredients, listOf(tick))

        assertTrue(ticked.sections.flatMap { it.items }.single { it.name == "Zwiebel" }.ticked)
        assertFalse(withDal.sections.flatMap { it.items }.single { it.name == "Zwiebel" }.ticked)
    }

    @Test
    fun openCount_countsTheUntickedItems() {
        val content = ShoppingListContent.of(listOf(12L), recipes, lines, ingredients, emptyList())
        val feta = content.sections.single().items.single()

        val ticked = ShoppingListContent.of(listOf(12L), recipes, lines, ingredients, listOf(ShoppingTick(feta.ingredientId, feta.amountsKey)))

        assertEquals(1, content.openCount)
        assertEquals(0, ticked.openCount)
    }

    @Test
    fun of_nothingListed_isEmpty() {
        val content = ShoppingListContent.of(emptyList(), recipes, lines, ingredients, emptyList())

        assertTrue(content.isEmpty)
        assertEquals(emptyList<ShoppingSection>(), content.sections)
    }

    @Test
    fun amountsKey_isTheSameForTheSameAmounts() {
        val key = ShoppingItem.amountsKey(listOf(ShoppingAmount(2.0, LineUnit.Of(PieceUnit.CLOVE)), ShoppingAmount(10.0, LineUnit.Grams)))

        assertEquals("CLOVE=2;G=10", key)
    }

    @Test
    fun missingPrices_listsUnpricedItemsInDisplayOrder_tickedOrNot() {
        val priced = ingredients + mapOf(
            garlic.id to garlic.copy(price = Price(8.0, java.time.LocalDate.of(2026, 1, 1))),
            rice.id to rice.copy(price = Price(2.0, java.time.LocalDate.of(2026, 1, 1))),
        )
        val unticked = ShoppingListContent.of(listOf(10L, 11L), recipes, lines, priced, emptyList())
        val onions = unticked.sections.flatMap { it.items }.single { it.name == "Zwiebel" }
        val content = ShoppingListContent.of(listOf(10L, 11L), recipes, lines, priced, listOf(ShoppingTick(onion.id, onions.amountsKey)))

        assertEquals(listOf("Äpfel", "Zwiebel", "Salz"), content.missingPrices.map { it.name })
        assertTrue(content.missingPrices.single { it.name == "Zwiebel" }.ticked)
    }

    private fun line(recipe: Recipe, ingredient: Ingredient, amount: Double, unit: LineUnit) =
        RecipeLine(id = nextLineId++, recipeId = recipe.id, position = 0, amount = amount, unit = unit, ingredientId = ingredient.id)

    private fun ingredient(id: Long, name: String, section: StoreSection) = Ingredient(
        id = id,
        name = name,
        fdcId = null,
        usdaDescription = null,
        nutrition = Nutrition(),
        storeSection = section,
        plantPoints = PlantPoints.ZERO,
    )
}

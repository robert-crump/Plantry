package com.example.plantry.ui.discover

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.plantry.R
import com.example.plantry.data.CookLogRepository
import com.example.plantry.data.Dish
import com.example.plantry.data.IngredientRepository
import com.example.plantry.data.MealPlan
import com.example.plantry.data.RecipeRepository
import com.example.plantry.data.RecipeSnapshot
import com.example.plantry.data.RecipeThresholds
import com.example.plantry.data.planner.WeekPlanDates
import com.example.plantry.data.settings.SettingsRepository
import com.example.plantry.ui.cooklog.PlanDayPickerDialog
import com.example.plantry.ui.cooklog.PlannedCardContent
import com.example.plantry.ui.currentLocale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** A recipe ticked on Entdecken with the day it is to be cooked. */
data class ScheduledRecipe(val recipeId: Long, val snapshot: RecipeSnapshot, val date: LocalDate)

/**
 * "Rezepte terminieren": a day for each recipe ticked on Entdecken ([recipeIds], in tick order) in
 * this week or, with [nextWeek], the next. The days start as [WeekPlanDates.defaults] and live in
 * [handle], so they survive opening a recipe and the process being killed.
 */
class ScheduleViewModel(
    private val recipeRepository: RecipeRepository,
    private val ingredientRepository: IngredientRepository,
    private val cookLogRepository: CookLogRepository,
    private val mealPlan: MealPlan,
    private val settingsRepository: SettingsRepository,
    private val recipeIds: List<Long>,
    private val nextWeek: Boolean,
    private val handle: SavedStateHandle,
    private val clock: () -> LocalDate = LocalDate::now,
) : ViewModel() {
    private val _recipes = MutableStateFlow<List<ScheduledRecipe>?>(null)

    /** Sorted by day, see [byDate]; null until loaded. */
    val recipes: StateFlow<List<ScheduledRecipe>?> = _recipes.asStateFlow()

    private val settings = settingsRepository.settings

    /** What the glance rows judge their hero stats by. */
    val thresholds: StateFlow<RecipeThresholds> = settings.map { it.thresholds }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), settings.value.thresholds)

    /** "Zutaten auf die Einkaufsliste", as last left. */
    val shop: StateFlow<Boolean> = settings.map { it.shopFromPlanner }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), settings.value.shopFromPlanner)

    fun setShop(enabled: Boolean) = settingsRepository.setShopFromPlanner(enabled)

    init {
        viewModelScope.launch {
            val recipes = recipeRepository.observeRecipes().first()
            val lines = recipeRepository.observeAllLines().first()
            val book = ingredientRepository.observeBook().first()
            val byId = recipes.associateBy { it.id }
            val found = recipeIds.mapNotNull { id -> byId[id] }
            val dates = handle.get<LongArray>(DATES)?.takeIf { it.size == found.size }?.map(LocalDate::ofEpochDay)
                ?: defaultDates(found.size, recipes.filter { it.dish == Dish.MAIN }.mapTo(mutableSetOf()) { it.id })
            _recipes.value = byDate(
                found.zip(dates) { recipe, date -> ScheduledRecipe(recipe.id, RecipeSnapshot.of(recipe, lines, book.byId, book.contents), date) },
            )
            store()
        }
    }

    /** The days a main dish isn't yet planned or cooked on; cooked counts so tonight isn't filled once dinner is logged. */
    private suspend fun defaultDates(count: Int, mains: Set<Long>): List<LocalDate> {
        val planned = mealPlan.observe().first().filter { it.recipeId in mains }.map { it.plannedOn }
        val cooked = cookLogRepository.observeHistory().first().filter { it.recipeId in mains }.map { it.cookedOn }
        return WeekPlanDates.defaults(clock(), count, (planned + cooked).toSet(), nextWeek)
    }

    fun setDate(recipeId: Long, date: LocalDate) {
        _recipes.update { list -> list?.let { byDate(it.map { r -> if (r.recipeId == recipeId) r.copy(date = date) else r }, recipeIds) } }
        store()
    }

    /** The days the picker offers, see [WeekPlanDates.range]. */
    fun range(): ClosedRange<LocalDate> = WeekPlanDates.range(clock(), nextWeek)

    /** The days in tick order, which is how they are restored. */
    private fun store() {
        val list = _recipes.value ?: return
        val dates = list.associate { it.recipeId to it.date }
        handle[DATES] = recipeIds.mapNotNull { dates[it]?.toEpochDay() }.toLongArray()
    }

    companion object {
        private const val DATES = "scheduleDates"

        /** By day; recipes sharing a day keep the order they were ticked in ([tickOrder]). */
        fun byDate(recipes: List<ScheduledRecipe>, tickOrder: List<Long> = recipes.map { it.recipeId }): List<ScheduledRecipe> =
            recipes.sortedWith(compareBy({ it.date }, { tickOrder.indexOf(it.recipeId) }))
    }
}

/**
 * "Rezepte terminieren", step two after Entdecken: the ticked recipes as on Geplant, by day. Tapping
 * the date badge picks another day; tapping the rest opens the recipe ([onRecipeClick]). "Speichern"
 * hands the recipes and days to [onSave], with whether "Zutaten auf die Einkaufsliste" is on; back
 * returns to Entdecken with the ticks kept.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    viewModel: ScheduleViewModel,
    onBack: () -> Unit,
    onRecipeClick: (Long) -> Unit,
    onSave: (plans: Map<Long, LocalDate>, shop: Boolean) -> Unit,
) {
    val recipes by viewModel.recipes.collectAsStateWithLifecycle()
    val shop by viewModel.shop.collectAsStateWithLifecycle()
    val thresholds by viewModel.thresholds.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.schedule_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                },
            )
        },
        bottomBar = {
            val current = recipes
            Column {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = shop, role = Role.Switch, onValueChange = viewModel::setShop)
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.schedule_add_to_shopping), Modifier.weight(1f))
                    Switch(checked = shop, onCheckedChange = null)
                }
                Button(
                    onClick = { current?.let { list -> onSave(list.associate { it.recipeId to it.date }, shop) } },
                    enabled = !current.isNullOrEmpty(),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.action_save)) }
            }
        },
    ) { padding ->
        val list = recipes ?: return@Scaffold
        val format = DateTimeFormatter.ofPattern("EEEE, d. MMMM", currentLocale())
        val changeDay = stringResource(R.string.schedule_change_day)
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(list, key = { it.recipeId }) { recipe ->
                Card(
                    onClick = { onRecipeClick(recipe.recipeId) },
                    modifier = Modifier.fillMaxWidth().animateItem(),
                    shape = RectangleShape,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    val day = recipe.date.format(format)
                    PlannedCardContent(
                        recipe.date,
                        recipe.snapshot,
                        thresholds,
                        badgeModifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { picking = recipe.recipeId }
                            .clearAndSetSemantics {
                                contentDescription = day
                                role = Role.Button
                                onClick(label = changeDay) {
                                    picking = recipe.recipeId
                                    true
                                }
                            },
                    )
                }
            }
        }
        picking?.let { recipeId ->
            list.firstOrNull { it.recipeId == recipeId }?.let { recipe ->
                PlanDayPickerDialog(
                    date = recipe.date,
                    range = viewModel.range(),
                    onPick = { viewModel.setDate(recipeId, it) },
                    onDismiss = { picking = null },
                )
            }
        }
    }
}

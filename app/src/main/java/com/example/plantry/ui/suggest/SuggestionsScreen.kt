package com.example.plantry.ui.suggest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.plantry.R
import com.example.plantry.data.Ingredient
import com.example.plantry.data.IngredientRepository
import com.example.plantry.data.MixContents
import com.example.plantry.data.MealPlan
import com.example.plantry.data.Recipe
import com.example.plantry.data.RecipeHighlight
import com.example.plantry.data.RecipeLine
import com.example.plantry.data.RecipeRepository
import com.example.plantry.data.RecipeSnapshot
import com.example.plantry.data.RecipeThresholds
import com.example.plantry.data.weekStart
import com.example.plantry.data.planner.RecipeSuggester
import com.example.plantry.data.planner.SuggestionRounds
import com.example.plantry.data.planner.WeekPlants
import com.example.plantry.data.planner.plantPointsGoalReachedWith
import com.example.plantry.data.settings.Settings
import com.example.plantry.ui.cooklog.PlanDatePickerDialog
import com.example.plantry.ui.cooklog.PlantPointsScore
import com.example.plantry.ui.cooklog.RecipeGlanceRow
import com.example.plantry.ui.cooklog.WeekPlantPointsScore
import com.example.plantry.ui.recipe.CompactCookingTimeChip
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

/** A suggested recipe as its card shows it. */
data class SuggestionCard(
    val recipeId: Long,
    val snapshot: RecipeSnapshot,
    val totalTimeMinutes: Int?,
    /** The plant points the recipe would add to this week, see [WeekPlants.newPoints]. */
    val newPlantPoints: Double,
) {
    companion object {
        /** Lines are matched to [recipe] by id; without [week] all of the recipe's plants are new. */
        fun of(
            recipe: Recipe,
            lines: List<RecipeLine>,
            ingredients: Map<Long, Ingredient>,
            contents: MixContents = emptyMap(),
            week: WeekPlants = WeekPlants(emptyList(), ingredients, contents),
        ): SuggestionCard {
            val recipeLines = lines.filter { it.recipeId == recipe.id }
            return SuggestionCard(
                recipeId = recipe.id,
                snapshot = RecipeSnapshot.of(recipe, recipeLines, ingredients, contents),
                totalTimeMinutes = recipe.totalTimeMinutes,
                newPlantPoints = week.newPoints(recipeLines.map { it.ingredientId }),
            )
        }
    }
}

/**
 * One round of the suggestions screen: the main dishes and, at times, the plant-points boost below
 * them, with this week's plant points as they were when the round was drawn: [weekPoints] those
 * cooked, [expectedPoints] with the planned meals too (see [WeekPlants.expectedPoints]).
 */
data class Suggestions(
    val cards: List<SuggestionCard>,
    val boost: SuggestionCard? = null,
    val weekPoints: Double = 0.0,
    val expectedPoints: Double = weekPoints,
) {
    /** Whether [card] would take this week, its planned meals included, to the plant-points goal. */
    fun reachesGoal(card: SuggestionCard): Boolean = plantPointsGoalReachedWith(expectedPoints, card.newPlantPoints)
}

class SuggestionsViewModel(
    private val suggester: RecipeSuggester,
    private val mealPlan: MealPlan,
    private val recipeRepository: RecipeRepository,
    private val ingredientRepository: IngredientRepository,
    settings: StateFlow<Settings>,
    /** A recipe the first round leaves out, e.g. the one a notification just proposed. */
    skipRecipeId: Long? = null,
    private val clock: () -> LocalDate = LocalDate::now,
) : ViewModel() {
    // Lives as long as the screen, so recipes already shown stay excluded until it is left.
    private val rounds = SuggestionRounds(alreadyShown = setOfNotNull(skipRecipeId)) { count, exclude ->
        suggester.suggest(clock(), count, exclude)
    }
    private val boostRounds = SuggestionRounds(count = 1, alreadyShown = setOfNotNull(skipRecipeId)) { count, exclude ->
        suggester.boost(clock(), count, exclude)
    }
    private var loading: Job? = null

    private val _suggestions = MutableStateFlow<Suggestions?>(null)

    /** Null until the first round is loaded, so the empty message doesn't flash. */
    val suggestions: StateFlow<Suggestions?> = _suggestions.asStateFlow()

    /** What the cards judge their hero stats by. */
    val thresholds: StateFlow<RecipeThresholds> = settings.map { it.thresholds }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), settings.value.thresholds)

    init {
        reroll()
    }

    /** Replaces all cards, the boost card too; ignored while a round is still loading. */
    fun reroll() {
        if (loading?.isActive == true) return
        loading = viewModelScope.launch {
            val planned = mealPlan.observe().first().mapTo(mutableSetOf()) { it.recipeId }
            val ids = rounds.next(planned)
            val boostId = boostRounds.next(planned).firstOrNull()
            val recipes = recipeRepository.observeRecipes().first().associateBy { it.id }
            val lines = recipeRepository.observeAllLines().first()
            val book = ingredientRepository.observeBook().first()
            val week = suggester.week(weekStart(clock()))
            fun card(id: Long) = recipes[id]?.let { SuggestionCard.of(it, lines, book.byId, book.contents, week) }
            _suggestions.value = Suggestions(ids.mapNotNull(::card), boostId?.let(::card), week.points, week.expectedPoints)
        }
    }

    fun today(): LocalDate = clock()
}

/**
 * Up to three suggested recipes, on the weekend while the week is short of its plant points one more
 * below them to boost those; "Neue Vorschläge" replaces them all. The top bar shows this week's plant
 * points, e.g. "22/30", and each card the ones it would add, e.g. "+4", green when they would reach
 * the goal. Tapping a card opens the recipe ([onRecipeClick]); its calendar button asks for the day
 * to cook it, and picking one hands it and the day to [onPlanned], which puts it on Geplant.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuggestionsScreen(
    viewModel: SuggestionsViewModel,
    onBack: () -> Unit,
    onRecipeClick: (recipeId: Long) -> Unit,
    onPlanned: (recipeId: Long, title: String, date: LocalDate) -> Unit,
) {
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val thresholds by viewModel.thresholds.collectAsStateWithLifecycle()
    var confirmId by rememberSaveable { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.suggest_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    suggestions?.let { WeekPlantPointsScore(it.weekPoints, Modifier.padding(end = 16.dp)) }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = { Text(stringResource(R.string.suggest_reroll), style = MaterialTheme.typography.titleMedium) },
                icon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null) },
                onClick = viewModel::reroll,
                modifier = Modifier.padding(8.dp),
            )
        },
    ) { padding ->
        val current = suggestions ?: return@Scaffold
        if (current.cards.isEmpty() && current.boost == null) {
            Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.suggest_none),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                // Room below the last card for the FAB.
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(current.cards, key = { it.recipeId }) { card ->
                    SuggestionCardView(
                        card,
                        thresholds,
                        onClick = { onRecipeClick(card.recipeId) },
                        leading = { PlanButton(onClick = { confirmId = card.recipeId }) },
                        plantPoints = { NewPlantPointsScore(card, current.reachesGoal(card)) },
                    )
                }
                current.boost?.let { card ->
                    item(key = "boost") {
                        Text(
                            stringResource(R.string.suggest_boost),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                    item(key = card.recipeId) {
                        SuggestionCardView(
                            card,
                            thresholds,
                            onClick = { onRecipeClick(card.recipeId) },
                            leading = { PlanButton(onClick = { confirmId = card.recipeId }) },
                            plantPoints = { NewPlantPointsScore(card, current.reachesGoal(card)) },
                        )
                    }
                }
            }
        }
    }

    val confirming = confirmId?.let { id -> suggestions?.let { it.cards + listOfNotNull(it.boost) }?.firstOrNull { it.recipeId == id } }
    if (confirming != null) {
        PlanDatePickerDialog(
            date = viewModel.today(),
            today = viewModel.today(),
            onPick = { date -> onPlanned(confirming.recipeId, confirming.snapshot.title, date) },
            onDismiss = { confirmId = null },
        )
    }
}

@Composable
private fun PlanButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.Filled.CalendarMonth, contentDescription = stringResource(R.string.plan_action))
    }
}

/** The plant points [card] would add to this week, e.g. "+4", green when they [reachGoal]. */
@Composable
private fun NewPlantPointsScore(card: SuggestionCard, reachGoal: Boolean) {
    val points = card.newPlantPoints.roundToInt()
    PlantPointsScore(
        text = "+$points",
        description = stringResource(
            if (points == 1) R.string.suggest_new_plant_points_one else R.string.suggest_new_plant_points_other,
            points,
        ),
        reached = reachGoal,
        modifier = Modifier.padding(start = 8.dp),
    )
}

/**
 * The compact suggestion card of Zufallsrezept and the week planner: [leading] (the calendar button or
 * a tick circle), centred beside the title on one line and [plantPoints] if given, then the hero values and the cooking
 * time. Tapping the card opens the recipe ([onClick]).
 */
@Composable
fun SuggestionCardView(
    card: SuggestionCard,
    thresholds: RecipeThresholds,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
    plantPoints: (@Composable () -> Unit)? = null,
) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 4.dp, end = 16.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            leading()
            Column(Modifier.weight(1f).padding(start = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        card.snapshot.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    plantPoints?.invoke()
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RecipeGlanceRow(
                        card.snapshot.stats,
                        RecipeHighlight.of(card.snapshot.stats, hasLines = true, thresholds),
                        Modifier.weight(1f),
                    )
                    CompactCookingTimeChip(card.totalTimeMinutes, Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

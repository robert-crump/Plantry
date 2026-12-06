package com.example.plantry.ui.suggest

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.plantry.R
import com.example.plantry.data.CookLogRepository
import com.example.plantry.data.Dish
import com.example.plantry.data.IngredientRepository
import com.example.plantry.data.MealPlan
import com.example.plantry.data.RecipeRepository
import com.example.plantry.data.RecipeThresholds
import com.example.plantry.data.planner.RecipeSuggester
import com.example.plantry.data.planner.SuggestionRounds
import com.example.plantry.data.planner.WeekPlanDates
import com.example.plantry.data.planner.WeekPlants
import com.example.plantry.data.planner.plantPointsGoalReachedWith
import com.example.plantry.data.settings.Settings
import com.example.plantry.ui.cooklog.PlanDayPickerDialog
import com.example.plantry.ui.currentLocale
import kotlinx.coroutines.Job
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

/**
 * The week planner as it stands: the suggested [cards] with the [ticked] ones, and once "Weiter" was
 * tapped ([choosingDates]) a day for each ticked one in [dates]. [expectedPoints] are the planned
 * week's plant points, cooked and planned, when the cards were last drawn (see [WeekPlants.expectedPoints]).
 */
data class WeekPlan(
    val cards: List<SuggestionCard> = emptyList(),
    val ticked: Set<Long> = emptySet(),
    val choosingDates: Boolean = false,
    val dates: Map<Long, LocalDate> = emptyMap(),
    val expectedPoints: Double = 0.0,
) {
    /** The ticked cards in the order they are shown. */
    val chosen: List<SuggestionCard> get() = cards.filter { it.recipeId in ticked }

    /** Whether [card] would take the planned week to the plant-points goal, as on Vorschlag. */
    fun reachesGoal(card: SuggestionCard): Boolean = plantPointsGoalReachedWith(expectedPoints, card.newPlantPoints)
}

/**
 * Plans this week or, with [nextWeek], the next: Entdecken's choice when the planner was opened. The
 * suggestions and their plant points are weighed against that week, and the days are filled in it.
 */
class WeekPlannerViewModel(
    private val suggester: RecipeSuggester,
    private val mealPlan: MealPlan,
    private val recipeRepository: RecipeRepository,
    private val ingredientRepository: IngredientRepository,
    private val cookLogRepository: CookLogRepository,
    settings: StateFlow<Settings>,
    val nextWeek: Boolean,
    private val clock: () -> LocalDate = LocalDate::now,
) : ViewModel() {
    private val rounds = SuggestionRounds(count = COUNT) { count, exclude ->
        suggester.suggest(clock(), count, exclude, POOL_SIZE, monday())
    }
    private var loading: Job? = null

    private val _plan = MutableStateFlow<WeekPlan?>(null)

    /** Null until the first suggestions are loaded, so the empty message doesn't flash. */
    val plan: StateFlow<WeekPlan?> = _plan.asStateFlow()

    /** What the cards judge their hero stats by. */
    val thresholds: StateFlow<RecipeThresholds> = settings.map { it.thresholds }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), settings.value.thresholds)

    init {
        reroll()
    }

    /**
     * "Neue Vorschläge": the cards that aren't ticked make way for new ones, each in its place; the
     * ticked ones stay. Ignored while suggestions are still loading.
     */
    fun reroll() {
        if (loading?.isActive == true) return
        loading = viewModelScope.launch {
            val current = _plan.value ?: WeekPlan()
            val planned = mealPlan.observe().first().mapTo(mutableSetOf()) { it.recipeId }
            val ids = rounds.next(planned + current.ticked, COUNT - current.ticked.size)
            val recipes = recipeRepository.observeRecipes().first().associateBy { it.id }
            val lines = recipeRepository.observeAllLines().first()
            val book = ingredientRepository.observeBook().first()
            val week = suggester.week(monday())
            val fresh = ids.mapNotNull { id -> recipes[id]?.let { SuggestionCard.of(it, lines, book.byId, book.contents, week) } }
            // The ticked cards keep the "+N" they were drawn with; nothing is worked out again on ticking.
            _plan.value = current.copy(
                cards = replaceUnticked(current.cards, current.ticked, fresh),
                expectedPoints = week.expectedPoints,
            )
        }
    }

    fun toggle(recipeId: Long) = _plan.update { plan ->
        plan?.copy(ticked = if (recipeId in plan.ticked) plan.ticked - recipeId else plan.ticked + recipeId)
    }

    /** "Weiter": a day for each ticked recipe, see [WeekPlanDates.defaults]. */
    fun chooseDates() {
        val plan = _plan.value?.takeIf { it.ticked.isNotEmpty() } ?: return
        viewModelScope.launch {
            val today = clock()
            val mains = recipeRepository.observeRecipes().first().filter { it.dish == Dish.MAIN }.mapTo(mutableSetOf()) { it.id }
            val planned = mealPlan.observe().first().filter { it.recipeId in mains }.map { it.plannedOn }
            // Cooked counts too, so this week's planner doesn't fill tonight once dinner is logged.
            val cooked = cookLogRepository.observeHistory().first().filter { it.recipeId in mains }.map { it.cookedOn }
            val chosen = plan.chosen
            val days = WeekPlanDates.defaults(today, chosen.size, (planned + cooked).toSet(), nextWeek)
            _plan.value = plan.copy(choosingDates = true, dates = chosen.map { it.recipeId }.zip(days).toMap())
        }
    }

    /** Back from the days to the suggestions, which keep their ticks. */
    fun backToSuggestions() = _plan.update { it?.copy(choosingDates = false) }

    fun setDate(recipeId: Long, date: LocalDate) = _plan.update { it?.copy(dates = it.dates + (recipeId to date)) }

    /** The days the planner offers, see [WeekPlanDates.range]. */
    fun range(): ClosedRange<LocalDate> = WeekPlanDates.range(clock(), nextWeek)

    private fun monday(): LocalDate = WeekPlanDates.monday(clock(), nextWeek)

    companion object {
        /** How many suggestions show at once. */
        const val COUNT = 8

        /** How many of the best main dishes they are drawn from. */
        const val POOL_SIZE = 15

        /** [fresh] in the places of the cards that aren't [ticked], in order; any left over go last. */
        fun replaceUnticked(cards: List<SuggestionCard>, ticked: Set<Long>, fresh: List<SuggestionCard>): List<SuggestionCard> {
            val next = fresh.iterator()
            val kept = cards.mapNotNull { card ->
                when {
                    card.recipeId in ticked -> card
                    next.hasNext() -> next.next()
                    else -> null
                }
            }
            return kept + next.asSequence().toList()
        }
    }
}

/**
 * "Diese Woche planen" or "Nächste Woche planen" ([WeekPlannerViewModel.nextWeek]) in two steps. First
 * up to eight suggested main dishes with tick circles, each with the plant points it would add to that
 * week ("+N", green when it would reach the goal); at the bottom, "Neue Vorschläge" replaces the ones
 * not ticked, and "Weiter" (once at least one is ticked) goes on to the days. There each ticked recipe
 * has a day chip, pre-filled from next Monday on, or from today for this week; tapping it picks another
 * day from today through that week's Sunday. "Speichern" hands the recipes and days to [onSave].
 * Tapping a card opens the recipe ([onRecipeClick]); back from the days returns to the suggestions
 * with their ticks.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekPlannerScreen(
    viewModel: WeekPlannerViewModel,
    onBack: () -> Unit,
    onRecipeClick: (recipeId: Long) -> Unit,
    onSave: (plans: Map<Long, LocalDate>) -> Unit,
) {
    val plan by viewModel.plan.collectAsStateWithLifecycle()
    val thresholds by viewModel.thresholds.collectAsStateWithLifecycle()
    val choosingDates = plan?.choosingDates == true
    BackHandler(enabled = choosingDates, onBack = viewModel::backToSuggestions)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val title = when {
                        choosingDates -> R.string.week_plan_dates_title
                        viewModel.nextWeek -> R.string.week_plan_title_next
                        else -> R.string.week_plan_title_this
                    }
                    Text(stringResource(title))
                },
                navigationIcon = {
                    IconButton(onClick = if (choosingDates) viewModel::backToSuggestions else onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                    }
                },
            )
        },
        bottomBar = bottomBar@{
            val current = plan ?: return@bottomBar
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (choosingDates) {
                    Spacer(Modifier.weight(1f))
                    Button(onClick = { onSave(current.chosen.associate { it.recipeId to current.dates.getValue(it.recipeId) }) }) {
                        Text(stringResource(R.string.action_save))
                    }
                } else {
                    OutlinedButton(onClick = viewModel::reroll) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text(stringResource(R.string.suggest_reroll))
                    }
                    Button(onClick = viewModel::chooseDates, enabled = current.ticked.isNotEmpty()) {
                        Text(stringResource(R.string.week_plan_next, current.ticked.size))
                    }
                }
            }
        },
    ) { padding ->
        val current = plan ?: return@Scaffold
        if (choosingDates) {
            DaysStep(current, viewModel.range(), padding, onDate = viewModel::setDate)
        } else if (current.cards.isEmpty()) {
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
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(current.cards, key = { it.recipeId }) { card ->
                    SuggestionCardView(
                        card,
                        thresholds,
                        onClick = { onRecipeClick(card.recipeId) },
                        leading = { TickCircle(card.recipeId in current.ticked, onToggle = { viewModel.toggle(card.recipeId) }) },
                        plantPoints = { NewPlantPointsScore(card, current.reachesGoal(card)) },
                    )
                }
            }
        }
    }
}

/** A round tick box: an empty ring, or a filled circle with a tick once [ticked]. */
@Composable
private fun TickCircle(ticked: Boolean, onToggle: () -> Unit) {
    IconToggleButton(checked = ticked, onCheckedChange = { onToggle() }) {
        Icon(
            if (ticked) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
            contentDescription = stringResource(R.string.week_plan_tick),
            modifier = Modifier.size(30.dp),
            tint = if (ticked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Each ticked recipe with its day as a chip; tapping the chip picks another day within [range]. */
@Composable
private fun DaysStep(plan: WeekPlan, range: ClosedRange<LocalDate>, padding: PaddingValues, onDate: (Long, LocalDate) -> Unit) {
    var picking by rememberSaveable { mutableStateOf<Long?>(null) }
    val format = DateTimeFormatter.ofPattern("EEE d.M.", currentLocale())
    LazyColumn(
        Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(plan.chosen, key = { it.recipeId }) { card ->
            val date = plan.dates.getValue(card.recipeId)
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        card.snapshot.title,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    AssistChip(
                        onClick = { picking = card.recipeId },
                        label = { Text(date.format(format)) },
                        leadingIcon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null) },
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }
    picking?.let { recipeId ->
        PlanDayPickerDialog(
            date = plan.dates.getValue(recipeId),
            range = range,
            onPick = { onDate(recipeId, it) },
            onDismiss = { picking = null },
        )
    }
}

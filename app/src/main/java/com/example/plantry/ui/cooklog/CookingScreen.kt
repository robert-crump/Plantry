package com.example.plantry.ui.cooklog

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.plantry.R
import com.example.plantry.data.CookLog
import com.example.plantry.data.CookLogRepository
import com.example.plantry.data.Cooked
import com.example.plantry.data.IngredientRepository
import com.example.plantry.data.PlanOrigin
import com.example.plantry.data.PlannedItem
import com.example.plantry.data.PlannedRecipe
import com.example.plantry.data.MealPlan
import com.example.plantry.data.RecipeHighlight
import com.example.plantry.data.RecipeRepository
import com.example.plantry.data.RecipeSnapshot
import com.example.plantry.data.RecipeStats
import com.example.plantry.data.RecipeThresholds
import com.example.plantry.data.ShoppingList
import com.example.plantry.data.groupByWeek
import com.example.plantry.data.weeklyPlantPoints
import com.example.plantry.data.settings.SettingsRepository
import com.example.plantry.ui.FabMenu
import com.example.plantry.ui.FabMenuAction
import com.example.plantry.ui.FabScrim
import com.example.plantry.ui.FastScrollbar
import com.example.plantry.ui.ShowMoreToggle
import com.example.plantry.ui.SnackbarBelowFab
import com.example.plantry.ui.collapsedCount
import com.example.plantry.ui.currentLocale
import com.example.plantry.ui.theme.highlightGreen
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

class CookingViewModel(
    private val repository: CookLogRepository,
    private val mealPlan: MealPlan,
    recipeRepository: RecipeRepository,
    ingredientRepository: IngredientRepository,
    private val settingsRepository: SettingsRepository,
    private val shoppingList: ShoppingList,
) : ViewModel() {
    /** The items on the Einkaufsliste still to buy, the cart's badge. */
    val shoppingOpenCount: StateFlow<Int> = shoppingList.observe().map { it.openCount }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Null until the first emission, so the empty state doesn't flash. */
    val entries: StateFlow<List<CookLog>?> = repository.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Each history week's plant points, keyed by its Monday, see [weeklyPlantPoints]. */
    val weeklyPlantPoints: StateFlow<Map<LocalDate, Double>> = combine(
        repository.observeHistory(),
        repository.observePlants(),
        ::weeklyPlantPoints,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Geplant, with each recipe's current stats; null until loaded. */
    val planned: StateFlow<List<PlannedItem>?> = combine(
        mealPlan.observe(),
        recipeRepository.observeRecipes(),
        recipeRepository.observeAllLines(),
        ingredientRepository.observeBook(),
    ) { planned, recipes, lines, book ->
        PlannedItem.of(planned, recipes, lines, book.byId, book.contents)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Whether to explain swiping Geplant cards, until the first swipe. */
    val showSwipeHint: StateFlow<Boolean> = settingsRepository.settings.map { !it.swipeHintSeen }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun swipeHintSeen() = settingsRepository.setSwipeHintSeen()

    /** What the planned cards and log entries judge their hero stats by. */
    val thresholds: StateFlow<RecipeThresholds> = settingsRepository.settings.map { it.thresholds }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), settingsRepository.settings.value.thresholds)

    private var seenPlans = mealPlan.plans.value

    /** The recipes on Geplant if something was planned (on another screen) since the last call, else null. */
    suspend fun takeNewPlans(): Set<Long>? {
        val plans = mealPlan.plans.value
        if (plans == seenPlans) return null
        seenPlans = plans
        return mealPlan.observe().first().mapTo(mutableSetOf()) { it.recipeId }
    }

    /** Takes the [planned] recipes off Geplant and deletes the history [entries]; confirmed, so no undo. */
    fun delete(planned: List<PlannedItem>, entries: List<CookLog>) {
        viewModelScope.launch { mealPlan.delete(planned.map { it.recipeId }, entries.map { it.id }) }
    }

    /** Logs each planned recipe on its planned day (today if still ahead) and takes it off Geplant; confirmed, so no undo. */
    fun done(items: List<PlannedItem>) {
        viewModelScope.launch { mealPlan.done(items.map { it.planned }) }
    }

    /** "Kocheintrag": logs the recipe on [date] and takes it off Geplant; [onDone] gets what to undo. */
    fun log(recipeId: Long, date: LocalDate, onDone: (Cooked) -> Unit) {
        viewModelScope.launch { mealPlan.cook(recipeId, date)?.let(onDone) }
    }

    fun undoCook(cooked: Cooked) {
        viewModelScope.launch { mealPlan.undoCook(cooked) }
    }

    /**
     * "Vorschlag" and "Planen": puts the recipe on Geplant for [date], or moves it there; [onDone]
     * gets the entry it replaced, for [undoPlan]. Counts as seen, since Speiseplan is already showing.
     */
    fun plan(recipeId: Long, date: LocalDate, origin: PlanOrigin?, onDone: (PlannedRecipe?) -> Unit) {
        viewModelScope.launch {
            val previous = mealPlan.plan(recipeId, date, origin)
            seenPlans = mealPlan.plans.value
            onDone(previous)
        }
    }

    fun undoPlan(recipeId: Long, previous: PlannedRecipe?, origin: PlanOrigin?) {
        viewModelScope.launch { mealPlan.undoPlan(recipeId, previous, origin) }
    }

    /**
     * The week planner's recipes on their days and, with [shop], on the Einkaufsliste; [onDone] gets
     * the entries they replaced and the recipes newly on the list, for [undoPlanAll].
     */
    fun planAll(plans: Map<Long, LocalDate>, shop: Boolean, onDone: (List<PlannedRecipe>, List<Long>) -> Unit) {
        viewModelScope.launch {
            val previous = mealPlan.planAll(plans)
            val listed = if (shop) shoppingList.add(plans.keys) else emptyList()
            seenPlans = mealPlan.plans.value
            onDone(previous, listed)
        }
    }

    fun undoPlanAll(recipeIds: Collection<Long>, previous: List<PlannedRecipe>, listed: List<Long>) {
        viewModelScope.launch {
            mealPlan.undoPlanAll(recipeIds, previous)
            shoppingList.remove(listed)
        }
    }

    /** Puts the planned [items] on the Einkaufsliste; [onDone] gets those that weren't on it yet, for [undoShopping]. */
    fun shop(items: List<PlannedItem>, onDone: (List<Long>) -> Unit) {
        viewModelScope.launch { onDone(shoppingList.add(items.map { it.recipeId })) }
    }

    fun undoShopping(recipeIds: List<Long>) {
        viewModelScope.launch { shoppingList.remove(recipeIds) }
    }
}

/** What the selection bar asks to confirm. */
private enum class SelectionAction { DONE, DELETE }

/**
 * A recipe and day picked on "Vorschlag" or "Planen", to plan with an undo snackbar; [origin] is set
 * when Vorschläge was opened from a proposal notification.
 */
data class JustPlanned(val recipeId: Long, val title: String, val date: LocalDate, val origin: PlanOrigin? = null)

/** The week planner's recipes and days; with [shop], their ingredients go on the Einkaufsliste too. */
data class JustPlannedWeek(val plans: Map<Long, LocalDate>, val shop: Boolean)

/** A recipe and day picked on the "Kocheintrag" screen, to log with an undo snackbar. */
data class JustLogged(val recipeId: Long, val date: LocalDate)

/**
 * The Speiseplan tab: Geplant on top as cards (hidden when empty), then the cooking history under
 * "Verlauf", newest first, in Monday–Sunday weeks with sticky headers showing the week's plant
 * points, each row with its own date badge. History rows show the recipe as it was when logged. A
 * week with more entries than fit collapsed (see [collapsedCount]) shows its newest ones and a toggle
 * for the rest; each week expands on its own. A "+" FAB, hidden while scrolling
 * down, opens "Planen" ([onPlan], pick a recipe, then a day from today), "Vorschlag" and
 * "Kocheintrag" ([onLog], pick a recipe, then a day up to today). [justPlanned] is planned once with
 * an undo snackbar, then [onJustPlannedShown] clears it; [justLogged] is logged once, then
 * [onJustLoggedShown] clears it; [justPlannedWeek], the week planner's recipes and days, likewise
 * with [onJustPlannedWeekShown]. A long press selects a card or row, like Gmail: taps then toggle,
 * and a bar on top offers "Gekocht" (Geplant only) and "Löschen", each confirmed in a dialog.
 * Tapping a Geplant card's date badge picks another day for it, with undo. The selection bar also puts the selected planned recipes on the Einkaufsliste. Outside selection,
 * the top bar's cart opens the Einkaufsliste ([onShoppingList]), with a red dot while anything is still to buy.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CookingScreen(
    viewModel: CookingViewModel,
    onRecipeClick: (Long) -> Unit,
    onSuggest: () -> Unit,
    onPlan: () -> Unit,
    onLog: () -> Unit,
    onShoppingList: () -> Unit,
    justPlanned: JustPlanned?,
    onJustPlannedShown: () -> Unit,
    justLogged: JustLogged?,
    onJustLoggedShown: () -> Unit,
    justPlannedWeek: JustPlannedWeek?,
    onJustPlannedWeekShown: () -> Unit,
) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val planned by viewModel.planned.collectAsStateWithLifecycle()
    val weeklyPlantPoints by viewModel.weeklyPlantPoints.collectAsStateWithLifecycle()
    val showSwipeHint by viewModel.showSwipeHint.collectAsStateWithLifecycle()
    val thresholds by viewModel.thresholds.collectAsStateWithLifecycle()
    val shoppingOpenCount by viewModel.shoppingOpenCount.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val loggedMessage = stringResource(R.string.cooked_logged)
    val undoLabel = stringResource(R.string.action_undo)
    val plannedMessage = stringResource(R.string.suggest_planned, justPlanned?.title.orEmpty())

    /** Replaces any snackbar still showing; [onUndo] runs if its action is tapped. */
    fun showUndo(message: String, onUndo: () -> Unit) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, actionLabel = undoLabel, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) onUndo()
        }
    }

    // Recipes just planned; Geplant scrolls into view once it shows them.
    var scrollToPlanned by remember { mutableStateOf<Set<Long>?>(null) }

    LaunchedEffect(justPlanned) {
        val planned = justPlanned ?: return@LaunchedEffect
        onJustPlannedShown()
        viewModel.plan(planned.recipeId, planned.date, planned.origin) { previous ->
            scrollToPlanned = setOf(planned.recipeId)
            showUndo(plannedMessage) { viewModel.undoPlan(planned.recipeId, previous, planned.origin) }
        }
    }

    val resources = LocalContext.current.resources
    LaunchedEffect(justPlannedWeek) {
        val week = justPlannedWeek?.takeIf { it.plans.isNotEmpty() } ?: return@LaunchedEffect
        val plans = week.plans
        onJustPlannedWeekShown()
        viewModel.planAll(plans, week.shop) { previous, listed ->
            scrollToPlanned = plans.keys
            val messageId = if (week.shop) R.plurals.week_plan_saved_shopping else R.plurals.week_plan_saved
            val message = resources.getQuantityString(messageId, plans.size, plans.size)
            showUndo(message) { viewModel.undoPlanAll(plans.keys, previous, listed) }
        }
    }

    LaunchedEffect(justLogged) {
        val logged = justLogged ?: return@LaunchedEffect
        onJustLoggedShown()
        viewModel.log(logged.recipeId, logged.date) { cooked ->
            showUndo(loggedMessage) { viewModel.undoCook(cooked) }
        }
    }

    // Ids of the selected Geplant recipes and history entries; whatever has disappeared since is ignored.
    var selectedPlanned by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    var selectedLogs by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    val selectedItems = planned.orEmpty().filter { it.recipeId in selectedPlanned }
    val selectedEntries = entries.orEmpty().filter { it.id in selectedLogs }
    val selectionCount = selectedItems.size + selectedEntries.size
    val selecting = selectionCount > 0
    var confirm by rememberSaveable { mutableStateOf<SelectionAction?>(null) }
    fun clearSelection() {
        selectedPlanned = emptySet()
        selectedLogs = emptySet()
    }
    fun finishSelection() {
        confirm = null
        clearSelection()
    }
    BackHandler(enabled = selecting, onBack = ::clearSelection)

    // The Geplant recipe whose date badge was tapped, to pick another day for.
    var pickingDate by rememberSaveable { mutableStateOf<Long?>(null) }
    pickingDate?.let { recipeId ->
        planned.orEmpty().firstOrNull { it.recipeId == recipeId }?.let { item ->
            PlanDatePickerDialog(
                date = item.planned.plannedOn,
                today = LocalDate.now(),
                onPick = { date ->
                    val message = resources.getString(R.string.suggest_planned, item.snapshot.title)
                    viewModel.plan(recipeId, date, origin = null) { previous ->
                        showUndo(message) { viewModel.undoPlan(recipeId, previous, origin = null) }
                    }
                },
                onDismiss = { pickingDate = null },
            )
        }
    }

    // Mondays of the history weeks showing all their entries; the others show their newest few.
    var expandedWeeks by rememberSaveable { mutableStateOf(emptySet<LocalDate>()) }

    var fabVisible by rememberSaveable { mutableStateOf(true) }
    var fabMenuOpen by rememberSaveable { mutableStateOf(false) }

    fun togglePlanned(recipeId: Long) {
        fabMenuOpen = false
        selectedPlanned = selectedPlanned.toggle(recipeId)
    }

    fun toggleLog(id: Long) {
        fabMenuOpen = false
        selectedLogs = selectedLogs.toggle(id)
    }

    if (selecting) {
        when (confirm) {
            SelectionAction.DONE -> ConfirmDialog(
                title = selectedItems.singleOrNull()?.let { stringResource(R.string.planned_done_title, it.snapshot.title) }
                    ?: pluralStringResource(R.plurals.planned_done_several_title, selectionCount, selectionCount),
                confirmLabel = stringResource(R.string.planned_done_action),
                onConfirm = {
                    viewModel.done(selectedItems)
                    finishSelection()
                },
                onDismiss = { confirm = null },
            )
            SelectionAction.DELETE -> ConfirmDialog(
                title = (selectedItems.map { it.snapshot.title } + selectedEntries.map { it.title }).singleOrNull()
                    ?.let { stringResource(R.string.cook_delete_one_title, it) }
                    ?: pluralStringResource(R.plurals.cook_delete_title, selectionCount, selectionCount),
                text = stringResource(R.string.cook_delete_message),
                confirmLabel = stringResource(R.string.action_delete),
                onConfirm = {
                    viewModel.delete(selectedItems, selectedEntries)
                    finishSelection()
                },
                onDismiss = { confirm = null },
            )
            null -> {}
        }
    }
    // Only actual scrolling counts, so dragging a list too short to scroll leaves the FAB alone.
    // Any scrolling closes the menu.
    val hideFab = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (consumed.y != 0f) fabMenuOpen = false
                if (consumed.y < 0) fabVisible = false else if (consumed.y > 0) fabVisible = true
                return Offset.Zero
            }
        }
    }
    SnackbarBelowFab(snackbar) { fabLift ->
        Scaffold(
            topBar = {
                if (selecting) {
                    SelectionTopBar(
                        selectionCount,
                        onClose = ::clearSelection,
                        onDone = if (selectedEntries.isEmpty()) ({ confirm = SelectionAction.DONE }) else null,
                        onShop = if (selectedEntries.isEmpty()) ({
                            val items = selectedItems
                            clearSelection()
                            viewModel.shop(items) { added ->
                                val message = if (added.isEmpty()) {
                                    resources.getString(R.string.shopping_already_listed)
                                } else {
                                    resources.getQuantityString(R.plurals.shopping_added, added.size, added.size)
                                }
                                if (added.isEmpty()) scope.launch {
                                    snackbar.currentSnackbarData?.dismiss()
                                    snackbar.showSnackbar(message, duration = SnackbarDuration.Short)
                                } else {
                                    showUndo(message) { viewModel.undoShopping(added) }
                                }
                            }
                        }) else null,
                        onDelete = { confirm = SelectionAction.DELETE },
                    )
                } else {
                    TopAppBar(
                        title = { Text(stringResource(R.string.cooking_title)) },
                        actions = {
                            ShoppingCartButton(shoppingOpenCount, onShoppingList)
                        },
                    )
                }
            },
            floatingActionButton = {
                FabMenu(
                    expanded = fabMenuOpen,
                    onExpandedChange = { fabMenuOpen = it },
                    visible = fabVisible && !selecting,
                    actions = listOf(
                        FabMenuAction(R.string.plan_action, Icons.Filled.CalendarMonth, onPlan),
                        FabMenuAction(R.string.suggest_action, Icons.Filled.AutoAwesome, onSuggest),
                        FabMenuAction(R.string.cook_log_action, Icons.Filled.EditNote, onLog),
                    ),
                    modifier = Modifier.padding(bottom = fabLift),
                )
            },
        ) { padding ->
            val list = entries ?: return@Scaffold
            val plannedItems = planned ?: return@Scaffold
            if (list.isEmpty() && plannedItems.isEmpty()) {
                Box(
                    Modifier.fillMaxSize().padding(padding).padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.cook_history_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FabScrim(fabMenuOpen, onDismiss = { fabMenuOpen = false })
                }
            } else {
                val layoutDirection = LocalLayoutDirection.current
                // Room below the last row for the FAB. The top inset is a plain padding, not content
                // padding, so the sticky header pins below the app bar instead of behind it.
                val listPadding = PaddingValues(
                    start = padding.calculateStartPadding(layoutDirection),
                    end = padding.calculateEndPadding(layoutDirection),
                    bottom = padding.calculateBottomPadding() + 88.dp,
                )
                // Runs each time Speiseplan is shown: a new plan brings Geplant into view, otherwise the
                // scroll position is kept.
                LaunchedEffect(Unit) {
                    viewModel.takeNewPlans()?.let { scrollToPlanned = it }
                }
                // Requested with the composition that first shows the new plans, so the next layout
                // starts at Geplant. scrollToItem would lay out the old items first: with Geplant still
                // empty it lands on "Verlauf", which the list then keeps in place as Geplant appears above.
                scrollToPlanned?.let { recipeIds ->
                    if (plannedItems.map { it.recipeId }.containsAll(recipeIds)) {
                        SideEffect {
                            listState.requestScrollToItem(0)
                            scrollToPlanned = null
                        }
                    }
                }
                val plannedLabel = stringResource(R.string.planned_title)
                val thisWeek = stringResource(R.string.cook_week_this)
                val lastWeek = stringResource(R.string.cook_week_last)
                val locale = currentLocale()
                // Refreshed with the list, so the week headers catch up when a new day starts.
                val today = remember(list) { LocalDate.now() }
                val weeks = remember(list) { groupByWeek(list) { it.cookedOn } }
                val swipeHint = showSwipeHint && plannedItems.isNotEmpty()
                // Each week's entries as shown: all of them once expanded, otherwise its newest few.
                val shownWeeks = remember(weeks, expandedWeeks) {
                    weeks.mapValues { (monday, week) -> if (monday in expandedWeeks) week else week.take(collapsedCount(week.size)) }
                }
                // One label per list item, in list order: "Geplant" over the planned section (title,
                // hint and cards), the month and year of each history entry (the "Verlauf" title,
                // each week header and its toggle take their first entry's). Also each week
                // header's index, keyed by its Monday.
                val (scrollLabels, weekHeaderIndex) = remember(plannedItems, swipeHint, weeks, shownWeeks, plannedLabel, locale) {
                    val headerIndex = mutableMapOf<LocalDate, Int>()
                    val labels = buildList {
                        if (plannedItems.isNotEmpty()) {
                            repeat(plannedItems.size + if (swipeHint) 2 else 1) { add(plannedLabel) }
                        }
                        list.firstOrNull()?.let { add(cookMonthYearLabel(it.cookedOn, locale)) }
                        weeks.forEach { (monday, week) ->
                            val weekLabel = cookMonthYearLabel(week.first().cookedOn, locale)
                            headerIndex[monday] = size
                            add(weekLabel)
                            shownWeeks.getValue(monday).forEach { add(cookMonthYearLabel(it.cookedOn, locale)) }
                            if (week.size > collapsedCount(week.size)) add(weekLabel)
                        }
                    }
                    labels to headerIndex
                }

                // Collapsing a week scrolled past its first entry brings its header back to the top,
                // so the list doesn't land weeks further down.
                fun toggleWeek(monday: LocalDate) {
                    if (monday in expandedWeeks) {
                        expandedWeeks = expandedWeeks - monday
                        val header = weekHeaderIndex.getValue(monday)
                        if (listState.firstVisibleItemIndex > header) scope.launch { listState.scrollToItem(header) }
                    } else {
                        expandedWeeks = expandedWeeks + monday
                    }
                }
                Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).nestedScroll(hideFab)) {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        state = listState,
                        contentPadding = listPadding,
                    ) {
                        if (plannedItems.isNotEmpty()) {
                            item(key = "planned-title") { SectionTitle(plannedLabel) }
                            if (swipeHint) item(key = "planned-hint") { SwipeHint() }
                            items(plannedItems, key = { "planned-${it.recipeId}" }) { item ->
                                PlannedCard(
                                    item,
                                    selected = item.recipeId in selectedPlanned,
                                    swipeEnabled = !selecting,
                                    onClick = { if (selecting) togglePlanned(item.recipeId) else onRecipeClick(item.recipeId) },
                                    onLongClick = { togglePlanned(item.recipeId) },
                                    onSwiped = viewModel::swipeHintSeen,
                                    onDone = { viewModel.done(listOf(item)) },
                                    thresholds = thresholds,
                                    onDateClick = if (selecting) null else ({ pickingDate = item.recipeId }),
                                )
                            }
                        }
                        if (list.isNotEmpty()) {
                            item(key = "history-title") { SectionTitle(stringResource(R.string.planned_history_title)) }
                        }
                        weeks.forEach { (monday, week) ->
                            stickyHeader(key = "week-$monday") {
                                WeekHeader(
                                    cookWeekLabel(monday, today, locale, thisWeek, lastWeek),
                                    weeklyPlantPoints[monday],
                                )
                            }
                            items(shownWeeks.getValue(monday), key = { it.id }) { entry ->
                                HistoryRow(
                                    entry,
                                    selected = entry.id in selectedLogs,
                                    // A deleted recipe has nothing to open.
                                    onClick = if (selecting) ({ toggleLog(entry.id) }) else entry.recipeId?.let { id -> { onRecipeClick(id) } },
                                    onLongClick = { toggleLog(entry.id) },
                                    thresholds = thresholds,
                                    modifier = Modifier.animateItem(),
                                )
                            }
                            val hidden = week.size - collapsedCount(week.size)
                            if (hidden > 0) {
                                item(key = "week-more-$monday") {
                                    ShowMoreToggle(
                                        expanded = monday in expandedWeeks,
                                        moreLabel = pluralStringResource(R.plurals.cook_week_more, hidden, hidden),
                                        onToggle = { toggleWeek(monday) },
                                        modifier = Modifier.animateItem(),
                                    )
                                }
                            }
                        }
                    }
                    FastScrollbar(
                        listState,
                        label = { scrollLabels.getOrNull(it) },
                        // Ends above the FAB.
                        modifier = Modifier.align(Alignment.TopEnd).fillMaxHeight().padding(bottom = listPadding.calculateBottomPadding()),
                    )
                    FabScrim(fabMenuOpen, onDismiss = { fabMenuOpen = false })
                }
            }
        }
    }
}

private fun Set<Long>.toggle(id: Long): Set<Long> = if (id in this) this - id else this + id

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
    )
}

/**
 * A week's header in the history: a thin line, then e.g. "Diese Woche" and, at the end, a leaf with
 * the week's [plantPoints] against the goal, e.g. "23/30", green and bold once reached (none while
 * still loading). Opaque, as it sticks at the top.
 */
@Composable
private fun WeekHeader(text: String, plantPoints: Double?) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        HorizontalDivider()
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val color = MaterialTheme.colorScheme.onSurfaceVariant
            Text(text, style = MaterialTheme.typography.titleSmall, color = color, modifier = Modifier.weight(1f))
            if (plantPoints != null) {
                WeekPlantPointsScore(plantPoints, Modifier.padding(vertical = 8.dp))
            }
        }
    }
}

/** "Wischen zum Abhaken · Gedrückt halten zum Auswählen" under the Geplant title, until the first swipe. */
@Composable
private fun SwipeHint() {
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Icon(Icons.Filled.Swipe, contentDescription = null, Modifier.size(16.dp), tint = color)
        Text(stringResource(R.string.planned_swipe_hint), style = MaterialTheme.typography.bodySmall, color = color)
    }
}

/**
 * The cart opening the Einkaufsliste, with a red dot badge while items are still to buy (none at 0).
 * The count is only in the content description. Not an IconButton: that clips its content to a circle.
 */
@Composable
private fun ShoppingCartButton(openCount: Int, onClick: () -> Unit) {
    val description = if (openCount > 0) {
        pluralStringResource(R.plurals.shopping_open_count, openCount, openCount)
    } else {
        stringResource(R.string.shopping_open)
    }
    Box(
        Modifier
            .minimumInteractiveComponentSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false, radius = 20.dp),
                role = Role.Button,
                onClickLabel = null,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        // BadgedBox puts a dot 6dp out of the icon's corner; the offset moves its center to where the filter
        // icon's count badge has it (4dp in from the right edge, level with the top of the glyph).
        BadgedBox(badge = { if (openCount > 0) Badge(Modifier.offset(x = (-4).dp, y = 6.dp).size(12.dp)) }) {
            Icon(Icons.Filled.ShoppingCart, contentDescription = null)
        }
    }
}

/**
 * The bar replacing the app bar while entries are selected; [onDone] and [onShop] are null unless
 * only Geplant entries are.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionTopBar(count: Int, onClose: () -> Unit, onDone: (() -> Unit)?, onShop: (() -> Unit)?, onDelete: () -> Unit) {
    TopAppBar(
        title = { Text(pluralStringResource(R.plurals.cook_selected, count, count)) },
        navigationIcon = {
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, stringResource(R.string.cook_selection_clear)) }
        },
        actions = {
            if (onShop != null) {
                IconButton(onClick = onShop) { Icon(Icons.Filled.AddShoppingCart, stringResource(R.string.shopping_add)) }
            }
            if (onDone != null) {
                IconButton(onClick = onDone) { Icon(Icons.Filled.Check, stringResource(R.string.planned_done_action)) }
            }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, stringResource(R.string.action_delete)) }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    text: String? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = text?.let { { Text(it) } },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/**
 * A gray band across the full width with a planned recipe, its date badge in line with the history's: its planned day as a date badge (a check while [selected]),
 * the name (wrapping) and its current stats. Swiped either way, unless [swipeEnabled] is off, it
 * asks whether the recipe was cooked and logs it ([onDone]) or springs back; [onSwiped] runs on
 * each swipe.
 */
@Composable
internal fun PlannedCard(
    item: PlannedItem,
    selected: Boolean,
    swipeEnabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSwiped: () -> Unit,
    onDone: () -> Unit,
    thresholds: RecipeThresholds = RecipeThresholds(),
    /** Tapping the date badge, to pick another day; null leaves the badge part of the card. */
    onDateClick: (() -> Unit)? = null,
) {
    // Held at the edge from the swipe until the dialog is cancelled, or after "Gekocht" until the card is gone.
    var held by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    if (asking) {
        ConfirmDialog(
            title = stringResource(R.string.planned_done_title, item.snapshot.title),
            confirmLabel = stringResource(R.string.planned_done_action),
            onConfirm = {
                asking = false
                onDone()
            },
            onDismiss = {
                asking = false
                held = false
            },
        )
    }
    DoneSwipeBox(
        held = held,
        enabled = swipeEnabled,
        onSwipe = {
            onSwiped()
            held = true
            asking = true
        },
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { this.selected = selected }
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
            shape = RectangleShape,
            colors = CardDefaults.cardColors(
                containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
        ) {
            val badgeModifier = if (onDateClick != null) {
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClickLabel = stringResource(R.string.schedule_change_day), role = Role.Button, onClick = onDateClick)
            } else {
                Modifier
            }
            PlannedCardContent(item.planned.plannedOn, item.snapshot, thresholds, selected, badgeModifier)
        }
    }
}

/**
 * What a Geplant card shows: the dark green date badge (a check while [selected]), the bold title and
 * the glance row. [badgeModifier] lets "Rezepte terminieren" make the badge tappable.
 */
@Composable
internal fun PlannedCardContent(
    date: LocalDate,
    snapshot: RecipeSnapshot,
    thresholds: RecipeThresholds,
    selected: Boolean = false,
    badgeModifier: Modifier = Modifier,
) {
    Row(
        Modifier.padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        DateBadge(date, selected, planned = true, modifier = badgeModifier)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                snapshot.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            RecipeGlanceRow(snapshot.stats, heroes(snapshot.stats, thresholds))
        }
    }
}

/** How far the finger has to drag (of the card's width) to act. */
private const val SwipeFraction = 0.6f

/** How far the card moves per finger movement, so it feels heavy. */
private const val SwipeResistance = 0.6f

/**
 * [content] dragged either way follows the finger at [SwipeResistance] over a green background with
 * a check centred in the uncovered strip. Let go after the finger travelled [SwipeFraction] of its
 * width, it slides to the edge and calls [onSwipe], then stays there while [held]; let go earlier,
 * it springs back. A flick counts for nothing. Crossing the threshold, either way, ticks and pops
 * the icon.
 */
@Composable
private fun DoneSwipeBox(
    held: Boolean,
    enabled: Boolean,
    onSwipe: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    content: @Composable () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    // Not saveable on purpose: a card coming back has the same key and must start settled. Set right
    // away while dragging, so a quick swipe is judged by where it really ended.
    var offset by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf<Job?>(null) }
    fun settle(to: Float, then: () -> Unit = {}) {
        settling?.cancel()
        settling = scope.launch {
            animate(offset, to) { value, _ -> offset = value }
            then()
        }
    }
    var width by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    val armed by remember { derivedStateOf { width > 0 && abs(offset) >= width * SwipeFraction * SwipeResistance } }
    val direction by remember { derivedStateOf { sign(offset) } }
    LaunchedEffect(Unit) {
        snapshotFlow { armed }
            .drop(1)
            .collect { if (dragging) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) }
    }
    LaunchedEffect(held) {
        if (!held && offset != 0f) settle(0f)
    }
    val dragState = rememberDraggableState { delta ->
        offset = (offset + delta * SwipeResistance).coerceIn(-width.toFloat(), width.toFloat())
    }
    Box(
        modifier
            .onSizeChanged { width = it.width }
            .draggable(
                dragState,
                Orientation.Horizontal,
                enabled = enabled && !held,
                onDragStarted = {
                    settling?.cancel()
                    dragging = true
                },
                onDragStopped = {
                    dragging = false
                    if (armed) settle(sign(offset) * width, onSwipe) else settle(0f)
                },
            ),
    ) {
        if (direction != 0f) {
            val scale by animateFloatAsState(if (armed) 1.2f else 1f, label = "swipe icon")
            val right = direction > 0
            Box(Modifier.matchParentSize().clip(shape).background(highlightGreen)) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    // The surface colour contrasts with both the light and the dark green.
                    tint = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .align(if (right) Alignment.CenterStart else Alignment.CenterEnd)
                        // Read while placing, so dragging doesn't recompose.
                        .offset {
                            val inset = ((abs(offset) - SwipeIconSize.toPx()) / 2).roundToInt()
                            IntOffset(if (right) inset else -inset, 0)
                        }
                        .size(SwipeIconSize)
                        .scale(scale),
                )
            }
        }
        Box(Modifier.offset { IntOffset(offset.roundToInt(), 0) }) { content() }
    }
}

private val SwipeIconSize = 24.dp

/**
 * The hero stats of a planned or cooked recipe, by today's thresholds. Its zeros never pass one, so
 * a recipe that had no ingredients shows only the leaf.
 */
internal fun heroes(stats: RecipeStats, thresholds: RecipeThresholds) = RecipeHighlight.of(stats, hasLines = true, thresholds)

/** A history entry, its date badge a check while [selected]; [onClick] is null when there is nothing to open. */
@Composable
private fun HistoryRow(
    entry: CookLog,
    selected: Boolean,
    onClick: (() -> Unit)?,
    onLongClick: () -> Unit,
    thresholds: RecipeThresholds,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface)
            .semantics { this.selected = selected }
            .combinedClickable(onClick = onClick ?: {}, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        DateBadge(entry.cookedOn, selected)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                entry.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            RecipeGlanceRow(entry.stats, heroes(entry.stats, thresholds))
        }
    }
}

/**
 * Day number over the abbreviated month in the device locale, e.g. "23" over "Okt"; a check in a circle while [selected].
 * A [planned] day is filled in the dark primary green, so planned recipes stand out from the history.
 */
@Composable
internal fun DateBadge(date: LocalDate, selected: Boolean, planned: Boolean = false, modifier: Modifier = Modifier) {
    if (selected) {
        SelectedCheck(44.dp, modifier)
        return
    }
    Column(
        modifier
            .size(44.dp)
            .background(
                if (planned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                RoundedCornerShape(12.dp),
            ),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val color = if (planned) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
        Text(
            date.dayOfMonth.toString(),
            style = MaterialTheme.typography.titleMedium.copy(lineHeight = 18.sp),
            fontWeight = FontWeight.Bold,
            color = color,
        )
        Text(
            cookMonthLabel(date, currentLocale()),
            style = MaterialTheme.typography.labelSmall.copy(lineHeight = 12.sp),
            color = color,
        )
    }
}

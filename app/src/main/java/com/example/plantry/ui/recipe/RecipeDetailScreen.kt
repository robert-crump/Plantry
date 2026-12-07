package com.example.plantry.ui.recipe

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RemoveShoppingCart
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.plantry.R
import com.example.plantry.data.CookingSteps
import com.example.plantry.data.IngredientRepository
import com.example.plantry.data.Nutrient
import com.example.plantry.data.MealPlan
import com.example.plantry.data.PriceBand
import com.example.plantry.data.Recipe
import com.example.plantry.data.RecipeHighlight
import com.example.plantry.data.RecipeFacts
import com.example.plantry.data.RecipeNutrition
import com.example.plantry.data.RecipePhotoRepository
import com.example.plantry.data.RecipePrice
import com.example.plantry.data.RecipeRepository
import com.example.plantry.data.RecipeStats
import com.example.plantry.data.ShoppingList
import com.example.plantry.data.StoreSection
import com.example.plantry.data.resolve
import com.example.plantry.data.settings.Settings
import com.example.plantry.ui.HideOnScrollFab
import com.example.plantry.ui.ShowMoreToggle
import com.example.plantry.ui.collapsedCount
import com.example.plantry.ui.cooklog.PlanDatePickerDialog
import com.example.plantry.ui.cooklog.RecipeGlanceRow
import com.example.plantry.ui.ingredient.label
import com.example.plantry.ui.rememberFabVisibility
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RecipeDetailUiState(
    val recipe: Recipe,
    val lines: List<ShownLine>,
    val nutrition: RecipeNutrition,
    val price: RecipePrice,
    val stats: RecipeStats,
    val highlights: Set<RecipeHighlight>,
    /** Null without a price. */
    val priceBand: PriceBand?,
    /** The day it is planned for; null while it isn't on Geplant. */
    val plannedOn: LocalDate?,
)

/** A line as the recipe shows it, under its ingredient's store [section]. */
data class ShownLine(val ingredientId: Long, val text: String, val section: StoreSection)

class RecipeDetailViewModel(
    private val recipeId: Long,
    private val repository: RecipeRepository,
    ingredientRepository: IngredientRepository,
    private val mealPlan: MealPlan,
    private val photoRepository: RecipePhotoRepository,
    private val compressPhoto: suspend (Uri) -> ByteArray?,
    /** For the thresholds the highlights and price band are judged by. */
    settings: StateFlow<Settings>,
    private val shoppingList: ShoppingList,
    private val clock: () -> LocalDate = LocalDate::now,
) : ViewModel() {
    /** Whether the recipe is on the Einkaufsliste. */
    val listed: StateFlow<Boolean> = shoppingList.observeListed(recipeId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Puts the recipe on the Einkaufsliste, or takes it off if [listed]. */
    fun setListed(listed: Boolean) {
        viewModelScope.launch { if (listed) shoppingList.add(listOf(recipeId)) else shoppingList.remove(listOf(recipeId)) }
    }

    /** The photos of the cookbook pages, in order; null until read. */
    val photos: StateFlow<List<ByteArray>?> = photoRepository.observe(recipeId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Null until loaded, and after the recipe was deleted. */
    val state: StateFlow<RecipeDetailUiState?> = combine(
        repository.observeRecipe(recipeId),
        repository.observeLines(recipeId),
        ingredientRepository.observeBook(),
        mealPlan.observePlanned(recipeId),
        settings,
    ) { recipe, lines, book, planned, settings ->
        if (recipe == null) return@combine null
        val byId = book.byId
        val facts = RecipeFacts.of(recipe, lines, book)
        val stats = facts.stats
        val price = facts.price(clock())
        RecipeDetailUiState(
            recipe = recipe,
            // Grouped by store section, in recipe order within each.
            lines = lines.map { line ->
                val ingredient = byId[line.ingredientId]
                ShownLine(line.ingredientId, line.resolve(ingredient?.name.orEmpty()).text, ingredient?.storeSection ?: StoreSection.OTHER)
            }.sortedBy { it.section },
            nutrition = facts.nutrition,
            price = price,
            stats = stats,
            highlights = RecipeHighlight.of(stats, hasLines = lines.isNotEmpty(), settings.thresholds),
            priceBand = PriceBand.of(price, settings.thresholds),
            plannedOn = planned?.plannedOn,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun today(): LocalDate = clock()

    /** Puts the recipe on Geplant for [date], or moves it there. */
    fun plan(date: LocalDate) {
        viewModelScope.launch { mealPlan.plan(recipeId, date) }
    }

    /**
     * Keeps the photo at [uri] as the last page; [onDone] is called once [photos] shows it, or with
     * false when it could not be read.
     */
    fun addPhoto(uri: Uri, onDone: (added: Boolean) -> Unit) {
        viewModelScope.launch {
            val bytes = compressPhoto(uri) ?: return@launch onDone(false)
            val before = photos.value?.size ?: 0
            photoRepository.add(recipeId, bytes)
            photos.first { it != null && it.size > before }
            onDone(true)
        }
    }

    /** Replaces the Notizen; blank text clears them. */
    fun saveNotes(notes: String) {
        viewModelScope.launch { repository.setNotes(recipeId, notes) }
    }

    /** Replaces the Zubereitung with [text], one step per line; blank text clears it. */
    fun saveSteps(text: String) {
        viewModelScope.launch { repository.setSteps(recipeId, text) }
    }

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.delete(recipeId)
            onDeleted()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeDetailScreen(
    viewModel: RecipeDetailViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    /** With the ingredient id of a tapped ingredient line. */
    onIngredientClick: (Long) -> Unit = {},
    /** After "Planen", e.g. to ask for the reminder's notification permission. */
    onPlanned: () -> Unit = {},
    /**
     * Instead of planning here, gets the title and the day picked on "Planen", e.g. to plan it back
     * on Speiseplan when the recipe was opened from a suggestion.
     */
    onPlanPicked: ((title: String, date: LocalDate) -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val photos by viewModel.photos.collectAsStateWithLifecycle()
    val listed by viewModel.listed.collectAsStateWithLifecycle()
    val recipe = state?.recipe
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var pickPlanDate by rememberSaveable { mutableStateOf(false) }
    // The photo open over the whole screen, by its index in the roll.
    var openPhoto by rememberSaveable { mutableStateOf<Int?>(null) }
    var choosingPhotoSource by rememberSaveable { mutableStateOf(false) }
    var showPrice by rememberSaveable { mutableStateOf(false) }
    var editNotes by rememberSaveable { mutableStateOf(false) }
    var editSteps by rememberSaveable { mutableStateOf(false) }
    val photoRoll = rememberLazyListState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val unreadable = stringResource(R.string.photo_unreadable)
    val addedMessage = stringResource(R.string.shopping_added_one)
    val removedMessage = stringResource(R.string.shopping_removed)
    val undoLabel = stringResource(R.string.action_undo)

    /** Puts the recipe on the Einkaufsliste or takes it off, with undo. */
    fun toggleListed() {
        val listing = !listed
        viewModel.setListed(listing)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(if (listing) addedMessage else removedMessage, actionLabel = undoLabel, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.setListed(!listing)
        }
    }
    val photoSource = rememberPhotoSource { uri ->
        viewModel.addPhoto(uri) { added ->
            scope.launch {
                // The tile follows the new photo; scrolling to it shows the photo next to it.
                if (added) photoRoll.animateScrollToItem(viewModel.photos.value.orEmpty().size)
                else snackbar.showSnackbar(unreadable)
            }
        }
    }
    // Opening state of the Nährwerte rows; closed whenever the screen opens.
    var openNutrients by remember { mutableStateOf(emptySet<Nutrient>()) }
    val fab = rememberFabVisibility()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(recipe?.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (recipe != null) {
                        IconButton(onClick = ::toggleListed) {
                            if (listed) {
                                Icon(Icons.Filled.RemoveShoppingCart, stringResource(R.string.shopping_remove))
                            } else {
                                Icon(Icons.Filled.AddShoppingCart, stringResource(R.string.shopping_add))
                            }
                        }
                        OverflowMenu(onEdit = onEdit, onDelete = { confirmDelete = true })
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (state != null) {
                HideOnScrollFab(fab) {
                    ExtendedFloatingActionButton(
                        onClick = { pickPlanDate = true },
                        icon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null) },
                        text = { Text(stringResource(R.string.plan_action)) },
                    )
                }
            }
        },
    ) { padding ->
        val detail = state ?: return@Scaffold
        val current = detail.recipe
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .nestedScroll(fab.connection)
                .verticalScroll(rememberScrollState()),
        ) {
            photos?.let {
                PhotoRoll(
                    it,
                    onOpen = { index -> openPhoto = index },
                    modifier = Modifier.padding(top = 8.dp),
                    state = photoRoll,
                    onAdd = { choosingPhotoSource = true },
                )
            }
            // Without lines its zeros would say nothing.
            if (detail.lines.isNotEmpty()) {
                Row(
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RecipeGlanceRow(detail.stats, detail.highlights, Modifier.weight(1f), green = true)
                    detail.priceBand?.let { PriceBandChip(it, Modifier.padding(start = 8.dp)) }
                    CompactCookingTimeChip(current.totalTimeMinutes, Modifier.padding(start = 8.dp))
                }
            }
            MetadataCard(
                current,
                price = detail.price.takeIf { detail.lines.isNotEmpty() },
                onPriceClick = { showPrice = true },
            )

            TappableCard(
                R.string.recipe_section_notes,
                hint = R.string.recipe_notes_hint,
                editLabel = R.string.recipe_notes_edit,
                isEmpty = current.notes.isEmpty(),
                onClick = { editNotes = true },
            ) {
                Text(
                    current.notes,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                )
            }

            DetailCard {
                SectionTitle(R.string.recipe_section_lines)
                if (detail.lines.isEmpty()) {
                    Text(
                        stringResource(R.string.recipe_lines_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                IngredientList(detail.lines, onLineClick = { onIngredientClick(it.ingredientId) })
            }

            TappableCard(
                R.string.recipe_section_steps,
                hint = R.string.recipe_steps_add_hint,
                editLabel = R.string.recipe_steps_edit,
                isEmpty = current.steps.isEmpty(),
                onClick = { editSteps = true },
            ) {
                StepList(current.steps)
            }

            if (detail.lines.isNotEmpty()) {
                DetailCard {
                    SectionTitle(R.string.recipe_section_nutrition)
                    NutrientList(
                        detail.nutrition,
                        expanded = openNutrients,
                        onToggle = { openNutrients = if (it in openNutrients) openNutrients - it else openNutrients + it },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        val shown = photos.orEmpty()
        openPhoto?.takeIf { it in shown.indices }?.let { page ->
            PhotoViewer(shown, page, onPageChange = { openPhoto = it }, onClose = { openPhoto = null })
        }

        if (showPrice) {
            PriceSheet(
                detail.price,
                current.servings,
                onIngredientClick = {
                    showPrice = false
                    onIngredientClick(it)
                },
                onDismiss = { showPrice = false },
            )
        }

        if (choosingPhotoSource) {
            PhotoSourceSheet(
                onTakePhoto = {
                    choosingPhotoSource = false
                    photoSource.takePhoto()
                },
                onPickPhoto = {
                    choosingPhotoSource = false
                    photoSource.pickPhoto()
                },
                onDismiss = { choosingPhotoSource = false },
            )
        }

        if (pickPlanDate) {
            val today = viewModel.today()
            PlanDatePickerDialog(
                // A day that has already passed can't be picked again, so moving starts from today.
                date = detail.plannedOn?.takeIf { it >= today } ?: today,
                today = today,
                onPick = { date ->
                    if (onPlanPicked != null) {
                        onPlanPicked(current.title, date)
                    } else {
                        viewModel.plan(date)
                        onPlanned()
                    }
                },
                onDismiss = { pickPlanDate = false },
            )
        }

        if (editNotes) {
            TextDialog(
                R.string.recipe_section_notes,
                saved = current.notes,
                placeholder = R.string.recipe_notes_hint,
                discardMessage = R.string.recipe_notes_discard_message,
                lines = 4..12,
                onSave = {
                    viewModel.saveNotes(it)
                    editNotes = false
                },
                onDismiss = { editNotes = false },
            )
        }

        if (editSteps) {
            TextDialog(
                R.string.recipe_section_steps,
                saved = CookingSteps.text(current.steps),
                placeholder = R.string.recipe_steps_hint,
                discardMessage = R.string.recipe_steps_discard_message,
                lines = 6..16,
                onSave = {
                    viewModel.saveSteps(it)
                    editSteps = false
                },
                onDismiss = { editSteps = false },
            )
        }

        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text(stringResource(R.string.recipe_delete_title)) },
                text = { Text(stringResource(R.string.recipe_delete_message, current.title)) },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDelete = false
                        viewModel.delete(onDeleted = onBack)
                    }) { Text(stringResource(R.string.action_delete)) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDelete = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                },
            )
        }
    }
}

/** "Bearbeiten" and "Löschen" behind the overflow icon. */
@Composable
private fun OverflowMenu(onEdit: () -> Unit, onDelete: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Filled.MoreVert, stringResource(R.string.action_more))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_edit)) },
                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                onClick = {
                    expanded = false
                    onEdit()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_delete)) },
                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                onClick = {
                    expanded = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun DetailCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(bottom = 8.dp)) { content() }
    }
}

/**
 * The same for every Art: Arbeitszeit | Gesamtzeit, Portionen | Pflanzenpunkte, Art | Preis pro Portion,
 * then Quelle at full width. [plantPoints] null shows "—".
 */
@Composable
private fun MetadataCard(
    recipe: Recipe,
    /** Null without lines, which shows "—"; tapping the cell opens the [PriceSheet]. */
    price: RecipePrice?,
    onPriceClick: () -> Unit,
) {
    DetailCard {
        Column(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MetadataCell(R.string.recipe_active_time, Modifier.weight(1f)) { MinutesValue(recipe.activeTimeMinutes) }
                MetadataCell(R.string.recipe_total_time, Modifier.weight(1f)) { MinutesValue(recipe.totalTimeMinutes) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MetadataCell(R.string.recipe_servings, Modifier.weight(1f)) { MetadataValue(recipe.servings.toString()) }
                MetadataCell(R.string.recipe_dish, Modifier.weight(1f)) { MetadataValue(stringResource(recipe.dish.label)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (price == null) {
                    MetadataCell(R.string.recipe_price, Modifier.weight(1f)) { MetadataValue(stringResource(R.string.recipe_time_none)) }
                } else {
                    MetadataCell(
                        R.string.recipe_price,
                        Modifier
                            .weight(1f)
                            .clickable(onClickLabel = stringResource(R.string.recipe_price_open), onClick = onPriceClick),
                    ) { PricePerPortion(price) }
                }
            }
            MetadataCell(R.string.recipe_source, Modifier.fillMaxWidth()) { MetadataValue(sourceLabel(recipe)) }
        }
    }
}

@Composable
private fun MetadataCell(@StringRes label: Int, modifier: Modifier, value: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        value()
    }
}

@Composable
private fun MetadataValue(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge)
}

/** E.g. "25 Min.", or "—" without a time. */
@Composable
private fun MinutesValue(minutes: Int?) {
    MetadataValue(minutes?.let { stringResource(R.string.recipe_minutes, it) } ?: stringResource(R.string.recipe_time_none))
}

/**
 * Timer icon and only the Gesamtzeit, e.g. "60'", or "?" without one, even with an Arbeitszeit:
 * narrow enough to share a line with the stats. Screen readers hear "Gesamtzeit: 60 Min.".
 */
@Composable
internal fun CompactCookingTimeChip(totalMinutes: Int?, modifier: Modifier = Modifier) {
    val spoken = stringResource(
        R.string.recipe_total_time_spoken,
        totalMinutes?.let { stringResource(R.string.recipe_minutes, it) } ?: stringResource(R.string.recipe_cooking_time_missing),
    )
    OutlinedInfoChip(modifier.clearAndSetSemantics { contentDescription = spoken }) {
        Icon(Icons.Outlined.Timer, contentDescription = null, Modifier.size(16.dp))
        Text(
            totalMinutes?.let { stringResource(R.string.recipe_minutes_compact, it) } ?: stringResource(R.string.recipe_minutes_compact_missing),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/**
 * The price band as the whole scale, e.g. "€€€" with the last € faded for €€, so it reads as 2 of 3
 * and is as wide on every row. Shaped like [CompactCookingTimeChip], which it sits next to.
 */
@Composable
internal fun PriceBandChip(band: PriceBand, modifier: Modifier = Modifier) {
    val spoken = stringResource(R.string.recipe_price_band, band.symbol)
    val faded = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = FADED_ALPHA)
    val scale = buildAnnotatedString {
        append(band.symbol)
        withStyle(SpanStyle(color = faded)) { append(PriceBand.HIGH.symbol.drop(band.symbol.length)) }
    }
    OutlinedInfoChip(modifier.clearAndSetSemantics { contentDescription = spoken }) {
        Text(scale, style = MaterialTheme.typography.labelMedium)
    }
}

private const val FADED_ALPHA = 0.38f

@Composable
private fun OutlinedInfoChip(modifier: Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier,
        shape = MaterialTheme.shapes.small,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Top,
        ) {
            content()
        }
    }
}

/**
 * The lines one per line, under a header for each store section, see [ingredientListRows]. A long
 * list shows only its first lines, see [collapsedCount], and a toggle below them for the rest;
 * it starts collapsed whenever the screen opens. Each line is tappable.
 */
@Composable
private fun IngredientList(lines: List<ShownLine>, onLineClick: (ShownLine) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val collapsed = collapsedCount(lines.size)
    val hidden = lines.size - collapsed
    Column(
        Modifier
            .padding(vertical = 8.dp)
            .animateContentSize(),
    ) {
        val openLabel = stringResource(R.string.recipe_line_open)
        ingredientListRows(lines, if (expanded) lines.size else collapsed).forEach { row ->
            when (row) {
                is IngredientListRow.Header -> Text(
                    stringResource(row.section.label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                )
                is IngredientListRow.Line -> Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(onClickLabel = openLabel) { onLineClick(row.line) }
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(row.line.text, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (hidden > 0) {
            ShowMoreToggle(
                expanded,
                pluralStringResource(R.plurals.recipe_lines_more, hidden, hidden),
                onToggle = { expanded = !expanded },
            )
        }
    }
}

/** The cooking steps numbered in order, each one wrapping under its own text, not under its number. */
@Composable
private fun StepList(steps: List<String>) {
    Column(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        steps.forEachIndexed { index, step ->
            Row {
                Text(
                    "${index + 1}.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.widthIn(min = 28.dp),
                )
                Text(step, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/**
 * A section edited in place, such as the Notizen: always shown, with [content] or, while [isEmpty],
 * the [hint] to add some; tapping anywhere on it calls [onClick], e.g. to open a [TextDialog].
 */
@Composable
private fun TappableCard(
    @StringRes title: Int,
    @StringRes hint: Int,
    @StringRes editLabel: Int,
    isEmpty: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(editLabel), onClick = onClick)
                .padding(bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Box(Modifier.weight(1f)) { SectionTitle(title) }
                if (!isEmpty) {
                    Icon(
                        Icons.Filled.Edit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 16.dp).size(18.dp),
                    )
                }
            }
            if (isEmpty) {
                Text(
                    stringResource(hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                )
            } else {
                content()
            }
        }
    }
}

/**
 * Edits a [TappableCard]'s text, starting from [saved], in a field of [lines] lines. A tap outside
 * does nothing; Back or Abbrechen asks with [discardMessage] before dropping changed text.
 */
@Composable
private fun TextDialog(
    @StringRes title: Int,
    saved: String,
    @StringRes placeholder: Int,
    @StringRes discardMessage: Int,
    lines: IntRange,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(saved, selection = TextRange(saved.length)))
    }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val cancel: () -> Unit = { if (text.text != saved) confirmDiscard = true else onDismiss() }
    AlertDialog(
        onDismissRequest = cancel,
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(stringResource(placeholder)) },
                minLines = lines.first,
                maxLines = lines.last,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text.text) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = cancel) { Text(stringResource(R.string.action_cancel)) } },
    )
    LaunchedEffect(Unit) { focus.requestFocus() }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.recipe_discard_title)) },
            text = { Text(stringResource(discardMessage)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onDismiss()
                }) { Text(stringResource(R.string.action_discard)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

/** A row of the ingredient list: a store section's header or one of its lines. */
internal sealed interface IngredientListRow {
    data class Header(val section: StoreSection) : IngredientListRow

    data class Line(val line: ShownLine) : IngredientListRow
}

/**
 * The first [shown] of [lines] (grouped by section), each section's first one after its header.
 * Without headers when all lines share one section, which a header would only repeat.
 */
internal fun ingredientListRows(lines: List<ShownLine>, shown: Int): List<IngredientListRow> {
    val headers = lines.distinctBy { it.section }.size > 1
    return buildList {
        lines.take(shown).forEachIndexed { index, line ->
            if (headers && (index == 0 || lines[index - 1].section != line.section)) add(IngredientListRow.Header(line.section))
            add(IngredientListRow.Line(line))
        }
    }
}

@Composable
private fun SectionTitle(@StringRes text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp),
    )
}

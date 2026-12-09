package com.example.plantry.ui.recipe

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Share
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.toArgb
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.plantry.R
import com.example.plantry.data.CookLogRepository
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
import com.example.plantry.ui.cooklog.icon
import com.example.plantry.ui.cooklog.label
import com.example.plantry.ui.currentLocale
import com.example.plantry.ui.theme.highlightGreen
import com.example.plantry.ui.cooklog.PlanDatePickerDialog
import com.example.plantry.ui.ingredient.label
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
    cookLog: CookLogRepository,
    private val clock: () -> LocalDate = LocalDate::now,
) : ViewModel() {
    /** The day the recipe was cooked last; null while it never was. */
    val lastCooked: StateFlow<LocalDate?> = cookLog.observeLastCooked().map { it[recipeId] }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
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
    val listedState = stringResource(R.string.shopping_added_one)
    val removedMessage = stringResource(R.string.shopping_removed)
    val undoLabel = stringResource(R.string.action_undo)

    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary.toArgb()

    /** Shares the recipe as one image: photo, times, Zutaten and Zubereitung. */
    fun shareCard() {
        val detail = state ?: return
        val recipe = detail.recipe
        scope.launch {
            shareRecipeCard(
                context,
                RecipeCardContent(
                    title = recipe.title,
                    servings = recipe.servings,
                    totalMinutes = recipe.totalTimeMinutes,
                    activeMinutes = recipe.activeTimeMinutes,
                    lines = detail.lines.map { it.text },
                    steps = recipe.steps,
                    photo = photos?.firstOrNull(),
                ),
                accent,
            )
        }
    }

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
    val list = rememberLazyListState()
    // Bottom of the header title inside the header item; the app bar shows the title once it is above the top.
    var titleBottom by remember { mutableIntStateOf(Int.MAX_VALUE) }
    val titleGone by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > titleBottom } }
    val barTitleAlpha by animateFloatAsState(if (titleGone) 1f else 0f, label = "barTitle")
    var tabRowHeight by remember { mutableIntStateOf(0) }
    val lastCooked by viewModel.lastCooked.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(recipe?.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.alpha(barTitleAlpha))
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (recipe != null) {
                        IconButton(onClick = ::shareCard) {
                            Icon(Icons.Filled.Share, stringResource(R.string.action_share))
                        }
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Filled.Edit, stringResource(R.string.action_edit))
                        }
                        OverflowMenu(onDelete = { confirmDelete = true })
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val detail = state ?: return@Scaffold
        val current = detail.recipe
        val sections = buildList {
            add(DetailSection.INGREDIENTS)
            add(DetailSection.STEPS)
            if (detail.lines.isNotEmpty()) add(DetailSection.NUTRITION)
            add(DetailSection.NOTES)
            add(DetailSection.INFO)
        }
        // Item 0 is the header, 1 the tab row; every section is a heading item and a content item.
        val anchors = sections.mapIndexed { i, section -> SectionAnchor(section, 2 + i * 2) }
        val active by remember(anchors) {
            derivedStateOf {
                val info = list.layoutInfo
                val visible = info.visibleItemsInfo
                val lastVisible = visible.lastOrNull()?.index ?: 0
                activeSection(
                    anchors,
                    firstVisibleIndex = list.firstVisibleItemIndex,
                    lastVisibleIndex = lastVisible,
                    visibleTops = visible.associate { it.index to it.offset },
                    stickyBottom = tabRowHeight,
                    atBottom = lastVisible == info.totalItemsCount - 1 && !list.canScrollForward,
                )
            }
        }
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding),
            state = list,
        ) {
            item(key = "header") {
                Column {
                    photos?.let {
                        PhotoRoll(
                            it,
                            onOpen = { index -> openPhoto = index },
                            modifier = Modifier.padding(top = 8.dp),
                            state = photoRoll,
                            onAdd = { choosingPhotoSource = true },
                        )
                    }
                    Text(
                        current.title,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(start = 16.dp, end = 16.dp, top = 16.dp)
                            .onGloballyPositioned { titleBottom = it.positionInParent().y.toInt() + it.size.height },
                    )
                    // Without lines its zeros would say nothing.
                    if (detail.lines.isNotEmpty()) ValueTiles(detail.stats, detail.highlights)
                    InfoLine(
                        totalMinutes = current.totalTimeMinutes,
                        band = detail.priceBand,
                        servings = current.servings,
                        onPriceClick = { showPrice = true },
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(onClick = { pickPlanDate = true }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.CalendarMonth, contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                detail.plannedOn?.let { stringResource(R.string.plan_action_planned, plannedButtonDate(it)) }
                                    ?: stringResource(R.string.plan_action),
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                            )
                        }
                        // On the list the cart turns into a check mark; the label stays short enough for one line.
                        FilledTonalButton(onClick = ::toggleListed, modifier = Modifier.weight(1f)) {
                            Icon(if (listed) Icons.Filled.Check else Icons.Filled.ShoppingCart, contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(R.string.shopping_button),
                                maxLines = 1,
                                modifier = Modifier.semantics { if (listed) stateDescription = listedState },
                            )
                        }
                    }
                }
            }
            stickyHeader(key = "tabs") {
                Surface(Modifier.onSizeChanged { tabRowHeight = it.height }, color = MaterialTheme.colorScheme.surface) {
                    PrimaryScrollableTabRow(
                        selectedTabIndex = sections.indexOf(active).coerceAtLeast(0),
                        edgePadding = 8.dp,
                        containerColor = Color.Transparent,
                    ) {
                        anchors.forEach { anchor ->
                            Tab(
                                selected = anchor.section == active,
                                onClick = { scope.launch { list.animateScrollToItem(anchor.itemIndex, scrollOffset = -tabRowHeight) } },
                                text = { Text(stringResource(anchor.section.tab)) },
                            )
                        }
                    }
                }
            }
            sections.forEach { section ->
                item(key = "$section-title") { SectionHeading(if (section == DetailSection.NUTRITION) R.string.recipe_section_nutrition else section.tab) }
                item(key = "$section-content") {
                    when (section) {
                        DetailSection.INGREDIENTS -> {
                            if (detail.lines.isEmpty()) {
                                SectionHint(R.string.recipe_lines_empty)
                            } else {
                                IngredientList(detail.lines, onLineClick = { onIngredientClick(it.ingredientId) })
                            }
                        }
                        DetailSection.STEPS -> EditableText(
                            hint = R.string.recipe_steps_add_hint,
                            editLabel = R.string.recipe_steps_edit,
                            isEmpty = current.steps.isEmpty(),
                            onClick = { editSteps = true },
                        ) { StepList(current.steps) }
                        DetailSection.NUTRITION -> NutrientList(
                            detail.nutrition,
                            expanded = openNutrients,
                            onToggle = { openNutrients = if (it in openNutrients) openNutrients - it else openNutrients + it },
                        )
                        DetailSection.NOTES -> EditableText(
                            hint = R.string.recipe_notes_hint,
                            editLabel = R.string.recipe_notes_edit,
                            isEmpty = current.notes.isEmpty(),
                            onClick = { editNotes = true },
                        ) { Text(current.notes, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
                        DetailSection.INFO -> InfoList(
                            current,
                            lastCooked = lastCooked,
                            price = detail.price.takeIf { detail.lines.isNotEmpty() },
                            onPriceClick = { showPrice = true },
                        )
                    }
                }
            }
            item(key = "end") { Spacer(Modifier.height(24.dp)) }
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

/** "Löschen" behind the overflow icon. */
@Composable
private fun OverflowMenu(onDelete: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Filled.MoreVert, stringResource(R.string.action_more))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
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

/** "Fr., 12.12." */
@Composable
private fun plannedButtonDate(date: LocalDate): String {
    val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, currentLocale()).trimEnd('.')
    return "$weekday., ${date.dayOfMonth}.${date.monthValue}."
}

/** Pflanzenpunkte, Protein and Ballaststoffe per portion; a tile is filled green when its highlight is reached. */
@Composable
private fun ValueTiles(stats: RecipeStats, highlights: Set<RecipeHighlight>) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ValueTile(RecipeHighlight.PLANT_POINT_POWER, R.string.recipe_sort_plant_points, stats.roundedPlantPoints.toString(), highlights, Modifier.weight(1f))
        ValueTile(RecipeHighlight.HIGH_PROTEIN, R.string.nutrient_name_protein, stringResource(R.string.recipe_stats_grams, stats.roundedProtein), highlights, Modifier.weight(1f))
        ValueTile(
            RecipeHighlight.HIGH_FIBRE,
            R.string.nutrient_name_fibre,
            stats.roundedFibre?.let { stringResource(R.string.recipe_stats_grams, it) } ?: "–",
            highlights,
            Modifier.weight(1f),
        )
    }
}

@Composable
private fun ValueTile(
    highlight: RecipeHighlight,
    @StringRes name: Int,
    value: String,
    highlights: Set<RecipeHighlight>,
    modifier: Modifier,
) {
    val reached = highlight in highlights
    val green = highlightGreen
    val container = if (reached) green else MaterialTheme.colorScheme.surfaceContainerHigh
    val content = when {
        !reached -> MaterialTheme.colorScheme.onSurface
        green.luminance() > 0.5f -> Color.Black
        else -> Color.White
    }
    val label = stringResource(name)
    val spoken = if (reached) "$label: $value, ${stringResource(highlight.label)}" else "$label: $value"
    Surface(
        modifier.clearAndSetSemantics { contentDescription = spoken },
        shape = RoundedCornerShape(12.dp),
        color = container,
        contentColor = content,
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(highlight.icon, contentDescription = null, Modifier.size(18.dp))
                Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, softWrap = false)
            }
        }
    }
}

/** "45 Min. · €€ · 4 Portionen"; each part is left out where unknown, the price band opens the price sheet. */
@Composable
private fun InfoLine(totalMinutes: Int?, band: PriceBand?, servings: Int, onPriceClick: () -> Unit) {
    val parts = buildList<@Composable () -> Unit> {
        if (totalMinutes != null) add { Text(stringResource(R.string.recipe_minutes, totalMinutes), style = MaterialTheme.typography.bodyMedium) }
        if (band != null) {
            add {
                val spoken = stringResource(R.string.recipe_price_band, band.symbol)
                Text(
                    band.symbol,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(onClickLabel = stringResource(R.string.recipe_price_open), onClick = onPriceClick)
                        .wrapContentHeight(Alignment.CenterVertically)
                        .semantics { contentDescription = spoken },
                )
            }
        }
        add { Text(pluralStringResource(R.plurals.recipe_servings_count, servings, servings), style = MaterialTheme.typography.bodyMedium) }
    }
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
            parts.forEachIndexed { index, part ->
                if (index > 0) Text("·", style = MaterialTheme.typography.bodyMedium)
                part()
            }
        }
    }
}

/** A section's heading, titleMedium over a thin divider. */
@Composable
private fun SectionHeading(@StringRes text: Int) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp)) {
        Text(stringResource(text), style = MaterialTheme.typography.titleMedium)
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun SectionHint(@StringRes text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/** Label and value rows: Zuletzt gekocht, times, Portionen, Art, Preis pro Portion (opens the price sheet), Quelle. */
@Composable
private fun InfoList(recipe: Recipe, lastCooked: LocalDate?, price: RecipePrice?, onPriceClick: () -> Unit) {
    val none = stringResource(R.string.recipe_time_none)
    val minutes: @Composable (Int?) -> Unit = { m -> InfoValue(m?.let { stringResource(R.string.recipe_minutes, it) } ?: none) }
    Column(Modifier.padding(top = 4.dp)) {
        InfoRow(R.string.recipe_last_cooked) { InfoValue(lastCooked?.format(LAST_COOKED_FORMAT) ?: none) }
        InfoRow(R.string.recipe_active_time) { minutes(recipe.activeTimeMinutes) }
        InfoRow(R.string.recipe_total_time) { minutes(recipe.totalTimeMinutes) }
        InfoRow(R.string.recipe_servings) { InfoValue(recipe.servings.toString()) }
        InfoRow(R.string.recipe_dish) { InfoValue(stringResource(recipe.dish.label)) }
        if (price == null) {
            InfoRow(R.string.recipe_price) { InfoValue(none) }
        } else {
            InfoRow(R.string.recipe_price, Modifier.clickable(onClickLabel = stringResource(R.string.recipe_price_open), onClick = onPriceClick)) {
                PricePerPortion(price)
            }
        }
        InfoRow(R.string.recipe_source) { InfoValue(sourceLabel(recipe)) }
    }
}

private val LAST_COOKED_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy")

@Composable
private fun InfoRow(@StringRes label: Int, modifier: Modifier = Modifier, value: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        value()
    }
}

@Composable
private fun InfoValue(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.End)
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

/** The lines one per line, under a header for each store section, see [ingredientListRows]. Each line is tappable. */
@Composable
private fun IngredientList(lines: List<ShownLine>, onLineClick: (ShownLine) -> Unit) {
    Column(Modifier.padding(vertical = 4.dp)) {
        val openLabel = stringResource(R.string.recipe_line_open)
        ingredientListRows(lines, lines.size).forEach { row ->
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
    }
}

/** The cooking steps numbered in order, each one wrapping under its own text, not under its number. */
@Composable
private fun StepList(steps: List<String>) {
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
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
 * A section edited in place, such as the Notizen: [content], or, while [isEmpty], the [hint] to add
 * some; tapping anywhere on it calls [onClick], e.g. to open a [TextDialog].
 */
@Composable
private fun EditableText(
    @StringRes hint: Int,
    @StringRes editLabel: Int,
    isEmpty: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(editLabel), onClick = onClick)) {
        if (isEmpty) SectionHint(hint) else content()
    }
}

/**
 * Edits a section's text, starting from [saved], in a field of [lines] lines. A tap outside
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

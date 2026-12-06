package com.example.plantry.ui.discover

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.plantry.data.RecipePhotoRepository
import com.example.plantry.data.RecipeRepository
import com.example.plantry.data.planner.MorePlants
import com.example.plantry.data.planner.MorePlantsItem
import com.example.plantry.data.settings.Settings
import com.example.plantry.data.weekStart
import com.example.plantry.ui.cooklog.PlantPointsScore
import com.example.plantry.ui.currentLocale
import com.example.plantry.ui.recipe.formatPlantPoints
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Entdecken's "Mehr Pflanzen" for this week or, with [nextWeek], the next; [hasMainDishes] tells its
 * two empty states apart.
 */
data class DiscoverUiState(val nextWeek: Boolean, val morePlants: List<MorePlantsItem>, val hasMainDishes: Boolean)

/**
 * Follows recipes, Zutaten, the cook log and Geplant, so planning a recipe elsewhere updates the list.
 * The chosen week lives in [handle] under [NEXT_WEEK], so the nav host can set it from outside.
 */
class DiscoverViewModel(
    recipeRepository: RecipeRepository,
    ingredientRepository: IngredientRepository,
    cookLogRepository: CookLogRepository,
    mealPlan: MealPlan,
    settings: StateFlow<Settings>,
    private val photos: RecipePhotoRepository,
    private val handle: SavedStateHandle,
    private val today: () -> LocalDate = LocalDate::now,
) : ViewModel() {

    fun selectWeek(nextWeek: Boolean) {
        handle[NEXT_WEEK] = nextWeek
    }

    /** Null until the first emission, so no empty state flashes on opening. */
    val state: StateFlow<DiscoverUiState?> = combine(
        combine(recipeRepository.observeRecipes(), recipeRepository.observeAllLines(), ::Pair),
        ingredientRepository.observeBook(),
        combine(cookLogRepository.observeHistory(), cookLogRepository.observePlants(), cookLogRepository.observeLastCooked(), ::Triple),
        combine(mealPlan.observe(), settings, handle.getStateFlow(NEXT_WEEK, false), ::Triple),
    ) { (recipes, lines), book, (entries, plants, lastCooked), (planned, settings, nextWeek) ->
        val today = today()
        val monday = weekStart(today).let { if (nextWeek) it.plusWeeks(1) else it }
        DiscoverUiState(
            nextWeek = nextWeek,
            morePlants = MorePlants.of(
                monday = monday,
                today = today,
                recipes = recipes,
                lines = lines,
                book = book,
                entries = entries,
                plants = plants,
                planned = planned,
                lastCooked = lastCooked,
                cooldownDays = settings.cooldownDays,
            ),
            hasMainDishes = recipes.any { it.dish == Dish.MAIN },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The recipe's first photo, null without one. */
    suspend fun photo(recipeId: Long): ByteArray? = photos.first(recipeId)

    companion object {
        /** Saved-state key: whether "Mehr Pflanzen" shows next week; false (this week) when absent. */
        const val NEXT_WEEK = "discoverNextWeek"
    }
}

/**
 * The Entdecken tab: the "Diese/Nächste Woche planen" card ([onPlanWeek] opens the week planner for the
 * chosen week) and below it the main dishes that bring this or next week the most new plants; a tap opens the recipe ([onRecipeClick]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    viewModel: DiscoverViewModel,
    onPlanWeek: () -> Unit,
    onRecipeClick: (Long) -> Unit,
    onOpenRecipes: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_discover)) }) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PlanWeekCard(nextWeek = state?.nextWeek ?: false, onPlanWeek, Modifier.padding(horizontal = 16.dp))
            state?.let { MorePlantsSection(it, viewModel::selectWeek, viewModel::photo, onRecipeClick, onOpenRecipes) }
        }
    }
}

@Composable
private fun PlanWeekCard(nextWeek: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ElevatedCard(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(Icons.Filled.EditCalendar, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(if (nextWeek) R.string.week_plan_title_next else R.string.week_plan_title_this), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.discover_plan_week_summary),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@Composable
private fun MorePlantsSection(
    state: DiscoverUiState,
    onSelectWeek: (Boolean) -> Unit,
    loadPhoto: suspend (Long) -> ByteArray?,
    onRecipeClick: (Long) -> Unit,
    onOpenRecipes: () -> Unit,
) {
    Column {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
            listOf(false to R.string.cook_week_this, true to R.string.discover_week_next).forEachIndexed { index, (nextWeek, label) ->
                SegmentedButton(
                    selected = state.nextWeek == nextWeek,
                    onClick = { onSelectWeek(nextWeek) },
                    shape = SegmentedButtonDefaults.itemShape(index, 2),
                ) { Text(stringResource(label)) }
            }
        }
        Text(
            stringResource(if (state.nextWeek) R.string.discover_more_plants_title_next else R.string.discover_more_plants_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 4.dp).semantics { heading() },
        )
        when {
            !state.hasMainDishes -> Column(
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                EmptyText(stringResource(R.string.discover_no_main_dishes))
                OutlinedButton(onClick = onOpenRecipes) { Text(stringResource(R.string.discover_to_recipes)) }
            }
            state.morePlants.isEmpty() -> EmptyText(
                stringResource(if (state.nextWeek) R.string.discover_more_plants_empty_next else R.string.discover_more_plants_empty),
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            else -> state.morePlants.forEach { item ->
                MorePlantsRow(item, state.nextWeek, loadPhoto, onClick = { onRecipeClick(item.recipe.id) })
            }
        }
    }
}

@Composable
private fun EmptyText(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

@Composable
private fun MorePlantsRow(item: MorePlantsItem, nextWeek: Boolean, loadPhoto: suspend (Long) -> ByteArray?, onClick: () -> Unit) {
    val points = formatPlantPoints(item.newPoints, currentLocale())
    ListItem(
        headlineContent = { Text(item.recipe.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(plantNames(item), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingContent = { RecipeThumbnail(item.recipe.id, loadPhoto) },
        trailingContent = {
            PlantPointsScore(
                text = "+$points",
                description = stringResource(if (nextWeek) R.string.discover_new_plant_points_next else R.string.discover_new_plant_points, points),
                reached = true,
            )
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/** The first [SHOWN_PLANT_NAMES] new plants, then how many more, e.g. "Linsen, Koriander, Süßkartoffel, +3". */
@Composable
private fun plantNames(item: MorePlantsItem): String {
    val names = item.newPlants.take(SHOWN_PLANT_NAMES).map { it.name }
    val more = item.newPlants.size - names.size
    return (if (more > 0) names + stringResource(R.string.discover_more_plant_names, more) else names).joinToString(", ")
}

private const val SHOWN_PLANT_NAMES = 3

/** The recipe's first photo, cropped square and decoded small; a dish icon while loading or without one. */
@Composable
private fun RecipeThumbnail(recipeId: Long, loadPhoto: suspend (Long) -> ByteArray?) {
    val sizePx = with(LocalDensity.current) { THUMBNAIL_SIZE.roundToPx() }
    val bitmap by produceState<ImageBitmap?>(null, recipeId) {
        value = loadPhoto(recipeId)?.let { bytes -> withContext(Dispatchers.Default) { decodeSmall(bytes, sizePx) } }
    }
    Box(
        Modifier.size(THUMBNAIL_SIZE).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Filled.Restaurant, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val THUMBNAIL_SIZE = 56.dp

/** Decodes [bytes] at the largest power-of-two step down that still covers [sizePx] on the short side. */
private fun decodeSmall(bytes: ByteArray, sizePx: Int): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= sizePx) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
}

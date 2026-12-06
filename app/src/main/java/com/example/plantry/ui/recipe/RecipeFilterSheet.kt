package com.example.plantry.ui.recipe

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.plantry.R
import com.example.plantry.data.Ingredient
import com.example.plantry.data.IngredientSuggestions
import com.example.plantry.data.RecipeChip
import com.example.plantry.ui.ToggleChip
import com.example.plantry.ui.cooklog.label

/**
 * The recipe list's filters: Art, Zeit and Highlights as chips, Zutaten one level down with a
 * search. Taps apply at once; the button shows how many recipes are left and closes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecipeFilterSheet(
    state: RecipeListUiState,
    onToggle: (RecipeChip) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pickIngredients by rememberSaveable { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        if (pickIngredients) {
            BackHandler { pickIngredients = false }
            IngredientPicker(
                ingredients = state.choosableIngredients,
                selected = state.filter.ingredientIds,
                onToggle = { onToggle(RecipeChip.WithIngredient(it)) },
                onBack = { pickIngredients = false },
            )
        } else {
            FilterOverview(state, onToggle, onReset, onIngredients = { pickIngredients = true }, onDone = onDismiss)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterOverview(
    state: RecipeListUiState,
    onToggle: (RecipeChip) -> Unit,
    onReset: () -> Unit,
    onIngredients: () -> Unit,
    onDone: () -> Unit,
) {
    val active = state.activeChips
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 24.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.recipe_filter_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (state.canReset) {
                IconButton(onClick = onReset) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = stringResource(R.string.recipe_filter_reset))
                }
            }
        }
        Section(stringResource(R.string.recipe_filter_section_dish)) {
            RecipeChip.DISHES.forEach { chip -> ToggleChip(stringResource(chip.dish.label), chip in active) { onToggle(chip) } }
        }
        Section(stringResource(R.string.recipe_filter_section_time)) {
            ToggleChip(stringResource(R.string.recipe_filter_quick), RecipeChip.QUICK in active) { onToggle(RecipeChip.QUICK) }
            ToggleChip(stringResource(R.string.recipe_filter_easy), RecipeChip.EASY in active) { onToggle(RecipeChip.EASY) }
        }
        Section(stringResource(R.string.recipe_filter_section_highlights)) {
            RecipeChip.HIGHLIGHTS.forEach { chip -> ToggleChip(stringResource(chip.highlight.label), chip in active) { onToggle(chip) } }
        }
        val chosen = active.filterIsInstance<RecipeChip.WithIngredient>().mapNotNull { state.ingredientNames[it.ingredientId] }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onIngredients).padding(start = 24.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.recipe_filter_section_ingredients), style = MaterialTheme.typography.titleSmall)
            Text(
                chosen.joinToString(", "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 16.dp),
            )
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
        Button(onClick = onDone, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
            Text(pluralStringResource(R.plurals.recipe_filter_show, state.items.size, state.items.size))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Section(title: String, chips: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(vertical = 4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
    }
}

/**
 * The search and the ingredients with a checkbox: those chosen when it opened on top, the rest
 * A–Z, so a row doesn't move away when it is ticked; while searching, the matches in their order.
 */
@Composable
private fun IngredientPicker(
    ingredients: List<Ingredient>,
    selected: Set<Long>,
    onToggle: (Long) -> Unit,
    onBack: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val pinned = remember { selected.toSet() }
    val ordered = remember(ingredients) { ingredients.sortedBy { it.id !in pinned } }
    val shown = if (query.isBlank()) ordered else IngredientSuggestions.match(query, ingredients, limit = Int.MAX_VALUE)
    Column(Modifier.fillMaxWidth().fillMaxHeight().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
            }
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.recipe_filter_ingredients_title), style = MaterialTheme.typography.titleLarge)
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.recipe_filter_ingredients_search)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        )
        if (shown.isEmpty()) {
            Text(
                stringResource(R.string.recipe_filter_ingredients_none),
                Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
            items(shown, key = { it.id }) { ingredient ->
                Row(
                    Modifier.fillMaxWidth().clickable { onToggle(ingredient.id) }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = ingredient.id in selected, onCheckedChange = { onToggle(ingredient.id) })
                    Text(ingredient.name)
                }
            }
        }
    }
}

/** The chip's label as the list's row of active filters shows it. */
@Composable
internal fun RecipeChip.label(ingredientNames: Map<Long, String>): String = when (this) {
    is RecipeChip.OfDish -> stringResource(dish.label)
    is RecipeChip.WithHighlight -> stringResource(highlight.label)
    is RecipeChip.WithIngredient -> ingredientNames[ingredientId].orEmpty()
    // Only QUICK and EASY exist.
    is RecipeChip.MaxTotalTime -> stringResource(R.string.recipe_filter_quick)
    is RecipeChip.MaxActiveTime -> stringResource(R.string.recipe_filter_easy)
}

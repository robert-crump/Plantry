package com.example.plantry.ui.shopping

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.plantry.R
import com.example.plantry.data.ShoppingItem
import com.example.plantry.data.ShoppingList
import com.example.plantry.data.ShoppingListContent
import com.example.plantry.data.ShoppingListRecipe
import com.example.plantry.data.ShoppingRecipe
import com.example.plantry.ui.ingredient.label
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ShoppingListViewModel(private val shoppingList: ShoppingList) : ViewModel() {
    /** Null until loaded, so the empty state doesn't flash. */
    val content: StateFlow<ShoppingListContent?> = shoppingList.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setTicked(item: ShoppingItem, ticked: Boolean) {
        viewModelScope.launch { shoppingList.setTicked(item, ticked) }
    }

    /** Takes the recipe off; [onRemoved] gets what to put back for undo. */
    fun remove(recipeId: Long, onRemoved: (ShoppingRecipe) -> Unit) {
        viewModelScope.launch { shoppingList.remove(recipeId)?.let(onRemoved) }
    }

    fun putBack(recipe: ShoppingRecipe) {
        viewModelScope.launch { shoppingList.putBack(recipe) }
    }

    fun setServings(recipeId: Long, servings: Int) {
        viewModelScope.launch { shoppingList.setServings(recipeId, servings) }
    }

    /** "Einkaufsliste leeren"; [onDone] gets what to put back for undo. */
    fun clear(onDone: (ShoppingList.Cleared) -> Unit) {
        viewModelScope.launch { onDone(shoppingList.clear()) }
    }

    fun restore(cleared: ShoppingList.Cleared) {
        viewModelScope.launch { shoppingList.restore(cleared) }
    }
}

/**
 * The Einkaufsliste: on top, collapsed, the recipes it is for (✕ takes one off, its title opens it,
 * − and + change the servings its ingredients are counted for); below, their ingredients by store section. Tapping an item ticks it off, crossed out and in
 * place. "Einkaufsliste leeren" in the overflow menu empties it at once, with undo. At the bottom,
 * "Preise fehlen" lists the items without a price; tapping one opens [onMissingPrice].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShoppingListScreen(
    viewModel: ShoppingListViewModel,
    onBack: () -> Unit,
    onRecipeClick: (Long) -> Unit,
    onMissingPrice: (ingredientId: Long) -> Unit,
) {
    val content by viewModel.content.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val undoLabel = stringResource(R.string.action_undo)
    val clearedMessage = stringResource(R.string.shopping_cleared)
    var recipesExpanded by rememberSaveable { mutableStateOf(false) }

    /** Replaces any snackbar still showing; [onUndo] runs if its action is tapped. */
    fun showUndo(message: String, onUndo: () -> Unit) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, actionLabel = undoLabel, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) onUndo()
        }
    }

    val resources = LocalContext.current.resources
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.shopping_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                },
                actions = {
                    if (content?.isEmpty == false) {
                        OverflowMenu(onClear = {
                            viewModel.clear { cleared -> showUndo(clearedMessage) { viewModel.restore(cleared) } }
                        })
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val list = content ?: return@Scaffold
        if (list.isEmpty) {
            Column(
                Modifier.fillMaxSize().padding(padding).padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(R.string.shopping_empty), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                Text(
                    stringResource(R.string.shopping_empty_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 16.dp)) {
            item(key = "recipes") {
                RecipesHeader(list.recipes.size, recipesExpanded) { recipesExpanded = !recipesExpanded }
            }
            if (recipesExpanded) {
                items(list.recipes, key = { "recipe-${it.recipeId}" }) { recipe ->
                    RecipeRow(
                        recipe,
                        onClick = { onRecipeClick(recipe.recipeId) },
                        onRemove = {
                            viewModel.remove(recipe.recipeId) { removed ->
                                showUndo(resources.getString(R.string.shopping_recipe_removed, recipe.title)) { viewModel.putBack(removed) }
                            }
                        },
                        onServingsChange = { viewModel.setServings(recipe.recipeId, it) },
                    )
                }
            }
            item(key = "divider") { HorizontalDivider(Modifier.padding(top = 8.dp)) }
            list.sections.forEach { section ->
                item(key = "section-${section.section}") {
                    Text(
                        stringResource(section.section.label),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                items(section.items, key = { "item-${it.ingredientId}" }) { item ->
                    ItemRow(item, onTicked = { viewModel.setTicked(item, it) })
                }
            }
            val missingPrices = list.missingPrices
            if (missingPrices.isNotEmpty()) {
                item(key = "missing-prices") {
                    Column {
                        HorizontalDivider(Modifier.padding(top = 16.dp))
                        Text(
                            stringResource(R.string.shopping_missing_prices),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                        )
                    }
                }
                items(missingPrices, key = { "missing-${it.ingredientId}" }) { item ->
                    MissingPriceRow(item.name, onClick = { onMissingPrice(item.ingredientId) })
                }
            }
        }
    }
}

/** "Einkaufsliste leeren" behind the overflow icon. */
@Composable
private fun OverflowMenu(onClear: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Filled.MoreVert, stringResource(R.string.action_more))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.shopping_clear)) },
                onClick = {
                    expanded = false
                    onClear()
                },
            )
        }
    }
}

/** "Für 3 Rezepte" with a chevron; tapping opens or closes the recipes. */
@Composable
private fun RecipesHeader(count: Int, expanded: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).heightIn(min = 48.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            pluralStringResource(R.plurals.shopping_for_recipes, count, count),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Icon(
            if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** ✕, the title (up to two lines; tapping opens the recipe) and, fixed on the right, − servings +. */
@Composable
private fun RecipeRow(recipe: ShoppingListRecipe, onClick: () -> Unit, onRemove: () -> Unit, onServingsChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onRemove) {
            Icon(Icons.Filled.Close, stringResource(R.string.shopping_remove_recipe, recipe.title))
        }
        Text(
            recipe.title,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(vertical = 4.dp),
        )
        IconButton(onClick = { onServingsChange(recipe.servings - 1) }, enabled = recipe.canRemoveServing) {
            Icon(Icons.Filled.Remove, stringResource(R.string.shopping_fewer_servings, recipe.title))
        }
        val servingsDescription = pluralStringResource(R.plurals.shopping_servings, recipe.servings, recipe.servings)
        Text(
            recipe.servings.toString(),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 24.dp).semantics { contentDescription = servingsDescription },
        )
        IconButton(onClick = { onServingsChange(recipe.servings + 1) }, enabled = recipe.canAddServing) {
            Icon(Icons.Filled.Add, stringResource(R.string.shopping_more_servings, recipe.title))
        }
    }
}

/** A square tick box, the name and the amounts; ticked, both are crossed out and greyed. The whole row toggles. */
@Composable
private fun ItemRow(item: ShoppingItem, onTicked: (Boolean) -> Unit) {
    val color = if (item.ticked) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onSurface
    val decoration = if (item.ticked) TextDecoration.LineThrough else null
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = item.ticked, role = Role.Checkbox, onValueChange = onTicked)
            .heightIn(min = 48.dp)
            .padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = item.ticked, onCheckedChange = null, modifier = Modifier.padding(12.dp))
        Box(Modifier.weight(1f)) {
            Text(item.name, color = color, textDecoration = decoration)
        }
        if (item.amountText.isNotEmpty()) {
            Text(
                item.amountText,
                color = if (item.ticked) color else MaterialTheme.colorScheme.onSurfaceVariant,
                textDecoration = decoration,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.End,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

/** An item of "Preise fehlen": its name and a chevron; tapping opens the ingredient to add a price. */
@Composable
private fun MissingPriceRow(name: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp).padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

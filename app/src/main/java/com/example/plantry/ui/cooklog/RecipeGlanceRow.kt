package com.example.plantry.ui.cooklog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BakeryDining
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.plantry.R
import com.example.plantry.data.PriceBand
import com.example.plantry.data.RecipeHighlight
import com.example.plantry.data.RecipeStats
import com.example.plantry.ui.theme.highlightGreen

/**
 * A recipe at a glance, per portion and rounded: the leaf with plant points, then only the "hero"
 * stats the recipe earns ([highlights]) in the order flame (kcal), [ProteinIcon] (protein),
 * croissant (carbs), grass (fibre), then the [priceBand], e.g. "🌱 7  💪 32g  🌾 12g  €€".
 *
 * [alsoShown] shows one more stat even when it isn't a hero, e.g. the one the list is sorted by.
 * Neutral by default, for lists; with [green] (the recipe screen) the heroes are green and bold, and
 * the leaf is when it reaches Pflanzenpunkte-Power. Compact, meant for its own line below a title.
 */
@Composable
fun RecipeGlanceRow(
    stats: RecipeStats,
    highlights: Set<RecipeHighlight>,
    modifier: Modifier = Modifier,
    alsoShown: RecipeHighlight? = null,
    priceBand: PriceBand? = null,
    green: Boolean = false,
) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Stat(
            RecipeHighlight.PLANT_POINT_POWER,
            stringResource(R.string.recipe_sort_plant_points),
            stats.roundedPlantPoints.toString(),
            hero = green && RecipeHighlight.PLANT_POINT_POWER in highlights,
            highlights,
        )
        GLANCE_HEROES.forEach { highlight ->
            if (highlight !in highlights && highlight != alsoShown) return@forEach
            val value = highlight.value(stats) ?: return@forEach
            Stat(highlight, stringResource(highlight.nutrientName), value, hero = green && highlight in highlights, highlights)
        }
        if (priceBand != null) {
            val description = stringResource(R.string.recipe_price_band, priceBand.symbol)
            Text(
                priceBand.symbol,
                style = MaterialTheme.typography.bodySmall,
                softWrap = false,
                modifier = Modifier.semantics { contentDescription = description },
            )
        }
    }
}

/** The stats after the leaf, in the order the row shows them. */
private val GLANCE_HEROES = listOf(
    RecipeHighlight.LOW_CALORIE,
    RecipeHighlight.HIGH_PROTEIN,
    RecipeHighlight.HIGH_CARB,
    RecipeHighlight.HIGH_FIBRE,
)

/** The rounded value as the row shows it, e.g. "32g"; null when not known (old cooking log entries). */
@Composable
private fun RecipeHighlight.value(stats: RecipeStats): String? = when (this) {
    RecipeHighlight.PLANT_POINT_POWER -> stats.roundedPlantPoints.toString()
    RecipeHighlight.LOW_CALORIE -> stats.roundedKcal?.let { stringResource(R.string.recipe_stats_kcal, it) }
    RecipeHighlight.HIGH_PROTEIN -> stringResource(R.string.recipe_stats_grams, stats.roundedProtein)
    RecipeHighlight.HIGH_CARB -> stringResource(R.string.recipe_stats_grams, stats.roundedCarbs)
    RecipeHighlight.HIGH_FIBRE -> stats.roundedFibre?.let { stringResource(R.string.recipe_stats_grams, it) }
}

private val RecipeHighlight.nutrientName: Int
    get() = when (this) {
        RecipeHighlight.PLANT_POINT_POWER -> R.string.recipe_sort_plant_points
        RecipeHighlight.LOW_CALORIE -> R.string.nutrient_name_kcal
        RecipeHighlight.HIGH_PROTEIN -> R.string.nutrient_name_protein
        RecipeHighlight.HIGH_CARB -> R.string.nutrient_name_carbs
        RecipeHighlight.HIGH_FIBRE -> R.string.nutrient_name_fibre
    }

/** The app's protein icon: Material Symbols "Exercise", which the Compose icon library lacks. */
val ProteinIcon: Painter
    @Composable get() = painterResource(R.drawable.ic_exercise)

/**
 * A [hero] stat is green and bold. An earned highlight's name joins the description whether green or
 * not, so screen readers say why the stat is there.
 */
@Composable
private fun Stat(
    highlight: RecipeHighlight,
    description: String,
    value: String,
    hero: Boolean,
    highlights: Set<RecipeHighlight>,
) {
    val label = if (highlight in highlights) "$description, ${stringResource(highlight.label)}" else description
    val green = highlightGreen
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            highlight.icon,
            contentDescription = label,
            Modifier.size(14.dp),
            tint = if (hero) green else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = if (hero) green else Color.Unspecified,
            fontWeight = if (hero) FontWeight.Bold else null,
            // Clipped rather than broken into a column of single digits when space runs out.
            softWrap = false,
        )
    }
}

/** The highlight's name, e.g. "Protein-Power", the same on its filter chip, in Settings and in About. */
val RecipeHighlight.label: Int
    get() = when (this) {
        RecipeHighlight.PLANT_POINT_POWER -> R.string.highlight_plant_point_power
        RecipeHighlight.HIGH_PROTEIN -> R.string.filter_protein
        RecipeHighlight.HIGH_CARB -> R.string.filter_carbs
        RecipeHighlight.HIGH_FIBRE -> R.string.filter_fibre
        RecipeHighlight.LOW_CALORIE -> R.string.highlight_low_calorie
    }

/** The glance row's icon for the stat behind the highlight. */
val RecipeHighlight.icon: Painter
    @Composable get() = when (this) {
        RecipeHighlight.PLANT_POINT_POWER -> rememberVectorPainter(Icons.Filled.Eco)
        RecipeHighlight.HIGH_PROTEIN -> ProteinIcon
        RecipeHighlight.HIGH_CARB -> rememberVectorPainter(Icons.Filled.BakeryDining)
        RecipeHighlight.HIGH_FIBRE -> rememberVectorPainter(Icons.Filled.Grass)
        RecipeHighlight.LOW_CALORIE -> rememberVectorPainter(Icons.Filled.LocalFireDepartment)
    }

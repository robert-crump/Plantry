package com.example.plantry.ui.cooklog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BakeryDining
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Grass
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.plantry.R
import com.example.plantry.data.RecipeHighlight
import com.example.plantry.data.RecipeStats
import com.example.plantry.ui.theme.highlightGreen

/**
 * A recipe at a glance, per portion and rounded: always the same three values in the same order,
 * plant points (leaf), protein ([ProteinIcon]) and fibre (grass), e.g. "🌱 12  💪 32g  🌾 11g".
 * A value whose highlight is in [highlights] is green and bold, the others plain grey, so near
 * misses show. Fibre is "–" where unknown (old cooking log entries).
 *
 * [alsoShowCarbs] appends carbs as a fourth, never green item, for the list sorted by them.
 * Compact, meant for its own line below a title.
 */
@Composable
fun RecipeGlanceRow(
    stats: RecipeStats,
    highlights: Set<RecipeHighlight>,
    modifier: Modifier = Modifier,
    alsoShowCarbs: Boolean = false,
) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GLANCE_VALUES.forEach { highlight ->
            val value = highlight.value(stats) ?: "–"
            Stat(highlight.icon, stringResource(highlight.nutrientName), highlight, value, hero = highlight in highlights, highlights)
        }
        if (alsoShowCarbs) {
            Stat(CarbsIcon, stringResource(R.string.nutrient_name_carbs), null, stringResource(R.string.recipe_stats_grams, stats.roundedCarbs), hero = false, highlights)
        }
    }
}

/** The values the row always shows, in its order. */
private val GLANCE_VALUES = listOf(
    RecipeHighlight.PLANT_POINT_POWER,
    RecipeHighlight.HIGH_PROTEIN,
    RecipeHighlight.HIGH_FIBRE,
)

/** The rounded value as the row shows it, e.g. "32g"; null when not known (old cooking log entries). */
@Composable
private fun RecipeHighlight.value(stats: RecipeStats): String? = when (this) {
    RecipeHighlight.PLANT_POINT_POWER -> stats.roundedPlantPoints.toString()
    RecipeHighlight.HIGH_PROTEIN -> stringResource(R.string.recipe_stats_grams, stats.roundedProtein)
    RecipeHighlight.HIGH_FIBRE -> stats.roundedFibre?.let { stringResource(R.string.recipe_stats_grams, it) }
}

private val RecipeHighlight.nutrientName: Int
    get() = when (this) {
        RecipeHighlight.PLANT_POINT_POWER -> R.string.recipe_sort_plant_points
        RecipeHighlight.HIGH_PROTEIN -> R.string.nutrient_name_protein
        RecipeHighlight.HIGH_FIBRE -> R.string.nutrient_name_fibre
    }

/** The app's protein icon: Material Symbols "Exercise", which the Compose icon library lacks. */
val ProteinIcon: Painter
    @Composable get() = painterResource(R.drawable.ic_exercise)

/** The app's carbs icon, a croissant. */
val CarbsIcon: Painter
    @Composable get() = rememberVectorPainter(Icons.Filled.BakeryDining)

/**
 * A [hero] stat is green and bold. An earned [highlight]'s name joins the description whether green
 * or not, so screen readers say why the stat is there.
 */
@Composable
private fun Stat(
    icon: Painter,
    description: String,
    highlight: RecipeHighlight?,
    value: String,
    hero: Boolean,
    highlights: Set<RecipeHighlight>,
) {
    val label = if (highlight != null && highlight in highlights) "$description, ${stringResource(highlight.label)}" else description
    val green = highlightGreen
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            icon,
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
        RecipeHighlight.HIGH_FIBRE -> R.string.filter_fibre
    }

/** The glance row's icon for the stat behind the highlight. */
val RecipeHighlight.icon: Painter
    @Composable get() = when (this) {
        RecipeHighlight.PLANT_POINT_POWER -> rememberVectorPainter(Icons.Filled.Eco)
        RecipeHighlight.HIGH_PROTEIN -> ProteinIcon
        RecipeHighlight.HIGH_FIBRE -> rememberVectorPainter(Icons.Filled.Grass)
    }

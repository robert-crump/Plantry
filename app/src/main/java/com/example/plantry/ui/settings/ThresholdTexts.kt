package com.example.plantry.ui.settings

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.plantry.R
import com.example.plantry.data.PriceBand
import com.example.plantry.data.RecipeHighlight
import com.example.plantry.data.RecipeThresholds
import com.example.plantry.data.Threshold
import com.example.plantry.ui.cooklog.label
import com.example.plantry.ui.currentLocale
import com.example.plantry.ui.ingredient.formatDecimal

/** The highlight this threshold starts; null for a price band. */
internal val Threshold.highlight: RecipeHighlight?
    get() = RecipeHighlight.entries.firstOrNull { it.threshold == this }

/** "Protein-Power", or "€€" for a price band. */
@Composable
internal fun Threshold.title(): String = when (this) {
    Threshold.PRICE_MID -> PriceBand.MID.symbol
    Threshold.PRICE_HIGH -> PriceBand.HIGH.symbol
    else -> stringResource(highlight!!.label)
}

/** What a highlight needs at [thresholds], e.g. "ab 30 g Protein je Portion". */
@Composable
internal fun RecipeHighlight.thresholdText(thresholds: RecipeThresholds): String {
    val value = thresholds[threshold]
    return when (this) {
        RecipeHighlight.PLANT_POINT_POWER -> stringResource(R.string.about_at_least_plant_points, value)
        RecipeHighlight.HIGH_PROTEIN -> perPortion(R.string.filter_amount_protein, value)
        RecipeHighlight.HIGH_CARB -> perPortion(R.string.filter_amount_carbs, value)
        RecipeHighlight.HIGH_FIBRE -> perPortion(R.string.filter_amount_fibre, value)
        RecipeHighlight.LOW_CALORIE -> stringResource(R.string.about_at_most_kcal_per_portion, value)
    }
}

/** Where each price band lies at [thresholds], e.g. "2 € bis unter 4 € je Portion" for €€. */
@Composable
internal fun PriceBand.rangeText(thresholds: RecipeThresholds): String = when (this) {
    PriceBand.LOW -> stringResource(R.string.about_price_below, thresholds.priceMid)
    PriceBand.MID -> stringResource(R.string.about_price_between, thresholds.priceMid, thresholds.priceHigh)
    PriceBand.HIGH -> stringResource(R.string.about_price_from, thresholds.priceHigh)
}

/** The Settings row's summary: what the highlight needs, or where the price band starts. */
@Composable
internal fun Threshold.summary(thresholds: RecipeThresholds): String = when (this) {
    Threshold.PRICE_MID -> stringResource(R.string.about_price_from, thresholds.priceMid)
    Threshold.PRICE_HIGH -> stringResource(R.string.about_price_from, thresholds.priceHigh)
    Threshold.PROTEIN -> stringResource(R.string.settings_threshold_protein, highlight!!.thresholdText(thresholds))
    else -> highlight!!.thresholdText(thresholds)
}

/** The unit the dialog's field asks for. */
internal val Threshold.unitLabel: Int
    @StringRes get() = when (this) {
        Threshold.PLANT_POINTS -> R.string.threshold_unit_plant_points
        Threshold.PROTEIN, Threshold.CARBS, Threshold.FIBRE -> R.string.threshold_unit_grams
        Threshold.KCAL -> R.string.threshold_unit_kcal
        Threshold.PRICE_MID, Threshold.PRICE_HIGH -> R.string.threshold_unit_euros
    }

@Composable
private fun perPortion(@StringRes amountLabel: Int, grams: Int): String = stringResource(
    R.string.about_at_least_per_portion,
    stringResource(amountLabel, formatDecimal(grams.toDouble(), currentLocale())),
)

package com.example.plantry.data

/**
 * What makes a recipe stand out, a "hero" stat, judged against the [RecipeThresholds] set in
 * Settings on the rounded numbers the glance row shows, so a hero never contradicts its threshold.
 * In the order the filter chips show them.
 */
enum class RecipeHighlight {
    /** "Pflanzenpunkte-Power": at least [RecipeThresholds.plantPoints] plant points. */
    PLANT_POINT_POWER,

    /** "Protein-Power": at least [RecipeThresholds.protein] g protein per portion. */
    HIGH_PROTEIN,

    /** "Carb-Loader": at least [RecipeThresholds.carbs] g carbs per portion, e.g. before a long ride. */
    HIGH_CARB,

    /** "Ballaststoff-Bombe": at least [RecipeThresholds.fibre] g fibre per portion. */
    HIGH_FIBRE,

    /** "Kalorienarm": at most [RecipeThresholds.kcal] kcal per portion. */
    LOW_CALORIE,
    ;

    /** The setting it is judged by. */
    val threshold: Threshold
        get() = when (this) {
            PLANT_POINT_POWER -> Threshold.PLANT_POINTS
            HIGH_PROTEIN -> Threshold.PROTEIN
            HIGH_CARB -> Threshold.CARBS
            HIGH_FIBRE -> Threshold.FIBRE
            LOW_CALORIE -> Threshold.KCAL
        }

    companion object {
        /**
         * None for a recipe without ingredient lines. Missing kcal or fibre (old cooking log
         * entries) earn nothing, and neither do 0 kcal, which would otherwise count as light.
         */
        fun of(stats: RecipeStats, hasLines: Boolean, thresholds: RecipeThresholds): Set<RecipeHighlight> {
            if (!hasLines) return emptySet()
            return buildSet {
                if (stats.roundedPlantPoints >= thresholds.plantPoints) add(PLANT_POINT_POWER)
                if (stats.roundedProtein >= thresholds.protein) add(HIGH_PROTEIN)
                if (stats.roundedCarbs >= thresholds.carbs) add(HIGH_CARB)
                stats.roundedFibre?.let { if (it >= thresholds.fibre) add(HIGH_FIBRE) }
                stats.roundedKcal?.let { if (it in 1..thresholds.kcal) add(LOW_CALORIE) }
            }
        }
    }
}

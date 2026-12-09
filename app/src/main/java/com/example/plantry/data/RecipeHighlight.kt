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

    /** "Ballaststoff-Bombe": at least [RecipeThresholds.fibre] g fibre per portion. */
    HIGH_FIBRE,
    ;

    /** The setting it is judged by. */
    val threshold: Threshold
        get() = when (this) {
            PLANT_POINT_POWER -> Threshold.PLANT_POINTS
            HIGH_PROTEIN -> Threshold.PROTEIN
            HIGH_FIBRE -> Threshold.FIBRE
        }

    companion object {
        /**
         * None for a recipe without ingredient lines. Missing fibre (old cooking log entries) earns
         * nothing.
         */
        fun of(stats: RecipeStats, hasLines: Boolean, thresholds: RecipeThresholds): Set<RecipeHighlight> {
            if (!hasLines) return emptySet()
            return buildSet {
                if (stats.roundedPlantPoints >= thresholds.plantPoints) add(PLANT_POINT_POWER)
                if (stats.roundedProtein >= thresholds.protein) add(HIGH_PROTEIN)
                stats.roundedFibre?.let { if (it >= thresholds.fibre) add(HIGH_FIBRE) }
            }
        }
    }
}

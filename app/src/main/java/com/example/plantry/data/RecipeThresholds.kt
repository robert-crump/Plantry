package com.example.plantry.data

/**
 * A number the user sets in Settings under "Rezept-Highlights": where a [RecipeHighlight] starts, or
 * where a [PriceBand] starts, in whole units. Stored by [storageKey].
 */
enum class Threshold(val storageKey: String, val default: Int, val range: IntRange) {
    /** Pflanzenpunkte-Power: at least this many plant points. */
    PLANT_POINTS("threshold_plant_points", 5, 1..30),

    /** Protein-Power: at least this many g protein per portion; also the suggestions' protein target. */
    PROTEIN("threshold_protein", 30, 1..100),

    /** Carb-Loader: at least this many g carbs per portion. */
    CARBS("threshold_carbs", 50, 1..200),

    /** Ballaststoff-Bombe: at least this many g fibre per portion. */
    FIBRE("threshold_fibre", 10, 1..50),

    /** Kalorienarm: at most this many kcal per portion. */
    KCAL("threshold_kcal", 600, 1..2000),

    /** €€ from this many € per portion; below [PRICE_HIGH]. */
    PRICE_MID("threshold_price_mid", 2, 1..20),

    /** €€€ from this many € per portion; above [PRICE_MID]. */
    PRICE_HIGH("threshold_price_high", 4, 2..50),
}

/** The current value of every [Threshold]; ones missing from [values] are at their default. */
class RecipeThresholds(values: Map<Threshold, Int> = emptyMap()) {
    private val values: Map<Threshold, Int> = Threshold.entries.associateWith { values[it] ?: it.default }

    operator fun get(threshold: Threshold): Int = values.getValue(threshold)

    override fun equals(other: Any?): Boolean = other is RecipeThresholds && values == other.values

    override fun hashCode(): Int = values.hashCode()

    override fun toString(): String = "RecipeThresholds($values)"

    val plantPoints: Int get() = get(Threshold.PLANT_POINTS)
    val protein: Int get() = get(Threshold.PROTEIN)
    val carbs: Int get() = get(Threshold.CARBS)
    val fibre: Int get() = get(Threshold.FIBRE)
    val kcal: Int get() = get(Threshold.KCAL)
    val priceMid: Int get() = get(Threshold.PRICE_MID)
    val priceHigh: Int get() = get(Threshold.PRICE_HIGH)

    /** What [threshold] may be set to now: its range, and for a price band below or above the other one. */
    fun allowed(threshold: Threshold): IntRange = when (threshold) {
        Threshold.PRICE_MID -> threshold.range.first..minOf(threshold.range.last, priceHigh - 1)
        Threshold.PRICE_HIGH -> maxOf(threshold.range.first, priceMid + 1)..threshold.range.last
        else -> threshold.range
    }

    /** With [threshold] at [value]; null when [allowed] rejects it. */
    fun with(threshold: Threshold, value: Int): RecipeThresholds? =
        if (value in allowed(threshold)) RecipeThresholds(values + (threshold to value)) else null

    companion object {
        /**
         * From stored values, e.g. a backup's: one out of its range falls back to its default, and
         * price bands that would overlap both do.
         */
        fun of(stored: Map<Threshold, Int?>): RecipeThresholds {
            val valid = stored.mapNotNull { (threshold, value) -> value?.takeIf { it in threshold.range }?.let { threshold to it } }.toMap()
            val thresholds = RecipeThresholds(valid)
            return if (thresholds.priceMid < thresholds.priceHigh) {
                thresholds
            } else {
                RecipeThresholds(valid - Threshold.PRICE_MID - Threshold.PRICE_HIGH)
            }
        }
    }
}

/** Google Maps-like € / €€ / €€€ for the cost of one portion. */
enum class PriceBand(val symbol: String) {
    LOW("€"),
    MID("€€"),
    HIGH("€€€"),
    ;

    companion object {
        /**
         * Judged on the estimate as it shows rounded to 10 cents, so "ca. 2,00 €" is never "€"; null
         * without a price. Gaps in the estimate don't matter: it can only be higher.
         */
        fun of(price: RecipePrice, thresholds: RecipeThresholds): PriceBand? {
            val euros = price.roundedPerPortion ?: return null
            return when {
                euros >= thresholds.priceHigh -> HIGH
                euros >= thresholds.priceMid -> MID
                else -> LOW
            }
        }
    }
}

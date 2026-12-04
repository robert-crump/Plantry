package com.example.plantry.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecipeThresholdsTest {

    @Test
    fun defaults() {
        val thresholds = RecipeThresholds()

        assertEquals(listOf(5, 30, 50, 10, 600, 2, 4), Threshold.entries.map { thresholds[it] })
    }

    @Test
    fun with_outsideItsRange_isRejected() {
        assertNull(RecipeThresholds().with(Threshold.PROTEIN, 0))
        assertNull(RecipeThresholds().with(Threshold.PROTEIN, 101))
        assertEquals(100, RecipeThresholds().with(Threshold.PROTEIN, 100)?.protein)
    }

    @Test
    fun with_priceBandsMayNotMeetOrCross() {
        val thresholds = RecipeThresholds()

        assertNull(thresholds.with(Threshold.PRICE_MID, 4))
        assertNull(thresholds.with(Threshold.PRICE_HIGH, 2))
        assertEquals(3, thresholds.with(Threshold.PRICE_MID, 3)?.priceMid)
        assertEquals(3, thresholds.with(Threshold.PRICE_HIGH, 3)?.priceHigh)
    }

    @Test
    fun allowed_priceBandsLeaveRoomForEachOther() {
        val thresholds = RecipeThresholds()

        assertEquals(1..3, thresholds.allowed(Threshold.PRICE_MID))
        assertEquals(3..50, thresholds.allowed(Threshold.PRICE_HIGH))
        assertEquals(1..100, thresholds.allowed(Threshold.PROTEIN))
    }

    @Test
    fun of_missingOrOutOfRange_isTheDefault() {
        val thresholds = RecipeThresholds.of(mapOf(Threshold.PROTEIN to 25, Threshold.CARBS to 0, Threshold.KCAL to null))

        assertEquals(25, thresholds.protein)
        assertEquals(50, thresholds.carbs)
        assertEquals(600, thresholds.kcal)
        assertEquals(10, thresholds.fibre)
    }

    @Test
    fun of_overlappingPriceBands_areBothTheDefault() {
        val thresholds = RecipeThresholds.of(mapOf(Threshold.PRICE_MID to 10, Threshold.PRICE_HIGH to 5))

        assertEquals(2, thresholds.priceMid)
        assertEquals(4, thresholds.priceHigh)
    }

    @Test
    fun priceBand_bySetBands() {
        val thresholds = RecipeThresholds()

        assertNull(PriceBand.of(price(null), thresholds))
        assertEquals(PriceBand.LOW, PriceBand.of(price(1.90), thresholds))
        assertEquals(PriceBand.MID, PriceBand.of(price(2.00), thresholds))
        assertEquals(PriceBand.MID, PriceBand.of(price(3.90), thresholds))
        assertEquals(PriceBand.HIGH, PriceBand.of(price(4.60), thresholds))
    }

    @Test
    fun priceBand_judgesTheEstimateAsShown() {
        // Shown as "ca. 2,00 €".
        assertEquals(PriceBand.MID, PriceBand.of(price(1.96), RecipeThresholds()))
    }

    private fun price(perPortion: Double?) = RecipePrice(perPortion, emptyList(), emptyList(), emptyList())
}

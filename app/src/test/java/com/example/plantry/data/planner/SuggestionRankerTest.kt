package com.example.plantry.data.planner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SuggestionRankerTest {

    private fun candidate(id: Long, days: Long? = null, protein: Double = 30.0) = Candidate(id, days, protein)

    @Test
    fun cooldown_risesWithDaysUntilCooldownPassed() {
        val term = CooldownTerm(cooldownDays = 20)

        assertEquals(0.25, term.weight(candidate(1, days = 5)), 1e-9)
        assertEquals(0.5, term.weight(candidate(1, days = 10)), 1e-9)
        assertEquals(1.0, term.weight(candidate(1, days = 20)), 1e-9)
        assertEquals(1.0, term.weight(candidate(1, days = 90)), 1e-9)
    }

    @Test
    fun cooldown_neverCookedIsMaximallyOverdue() {
        assertEquals(1.0, CooldownTerm(21).weight(candidate(1, days = null)), 1e-9)
    }

    @Test
    fun cooldown_cookedTodayIsNotBlocked() {
        assertEquals(ScoreTerm.MIN_WEIGHT, CooldownTerm(21).weight(candidate(1, days = 0)), 1e-9)
    }

    @Test
    fun protein_lowerInProportionToShortfall() {
        val term = ProteinTerm()

        assertEquals(1.0, term.weight(candidate(1, protein = 30.0)), 1e-9)
        assertEquals(1.0, term.weight(candidate(1, protein = 45.0)), 1e-9)
        assertEquals(0.5, term.weight(candidate(1, protein = 15.0)), 1e-9)
        assertEquals(ScoreTerm.MIN_WEIGHT, term.weight(candidate(1, protein = 0.0)), 1e-9)
    }

    @Test
    fun mainDishes_proteinTargetIsTheSetThreshold() {
        val candidates = listOf(candidate(1, protein = 25.0))

        assertEquals(1.0, SuggestionRanker.mainDishes(21, candidates, goalReached = false, proteinTarget = 25).rank(candidates).single().score, 1e-9)
        assertEquals(0.5, SuggestionRanker.mainDishes(21, candidates, goalReached = false, proteinTarget = 50).rank(candidates).single().score, 1e-9)
    }

    @Test
    fun plantPoints_inProportionToTheMostNewPoints() {
        val candidates = listOf(candidate(1).copy(newPlantPoints = 4.0), candidate(2).copy(newPlantPoints = 1.0), candidate(3))
        val term = PlantPointsTerm.of(candidates, goalReached = false)

        assertEquals(listOf(1.0, 0.25, ScoreTerm.MIN_WEIGHT), candidates.map(term::weight))
    }

    @Test
    fun plantPoints_oneForAllOnceTheGoalIsReached() {
        val candidates = listOf(candidate(1).copy(newPlantPoints = 4.0), candidate(2))
        val term = PlantPointsTerm.of(candidates, goalReached = true)

        assertEquals(listOf(1.0, 1.0), candidates.map(term::weight))
    }

    @Test
    fun plantPoints_oneForAllWhenNoneAddsAny() {
        val term = PlantPointsTerm.of(listOf(candidate(1), candidate(2)), goalReached = false)

        assertEquals(1.0, term.weight(candidate(1)), 1e-9)
    }

    @Test
    fun mainDishes_rankMoreNewPlantPointsHigher() {
        val candidates = listOf(candidate(1).copy(newPlantPoints = 1.0), candidate(2).copy(newPlantPoints = 5.0))

        val ranked = SuggestionRanker.mainDishes(21, candidates, goalReached = false).rank(candidates)

        assertEquals(listOf(2L, 1L), ranked.map { it.candidate.recipeId })
        assertEquals(0.2, ranked.last().score, 1e-9)
    }

    @Test
    fun boost_ignoresProtein() {
        val porridge = candidate(1, protein = 30.0).copy(newPlantPoints = 2.0)
        val smoothie = candidate(2, protein = 2.0).copy(newPlantPoints = 4.0)

        val ranked = SuggestionRanker.boost(21, listOf(porridge, smoothie)).rank(listOf(porridge, smoothie))

        assertEquals(listOf(2L, 1L), ranked.map { it.candidate.recipeId })
        assertEquals(listOf(1.0, 0.5), ranked.map { it.score })
    }

    @Test
    fun score_isProductOfTerms() {
        val ranker = SuggestionRanker(listOf(CooldownTerm(20), ProteinTerm()))

        assertEquals(0.5 * 0.5, ranker.score(candidate(1, days = 10, protein = 15.0)), 1e-9)
    }

    @Test
    fun score_acceptsAdditionalTerms() {
        val halveOdd = ScoreTerm { if (it.recipeId % 2 == 1L) 0.5 else 1.0 }
        val ranker = SuggestionRanker(listOf(ProteinTerm(), halveOdd))

        assertEquals(0.5, ranker.score(candidate(1)), 1e-9)
        assertEquals(1.0, ranker.score(candidate(2)), 1e-9)
    }

    @Test
    fun rank_bestFirst() {
        val ranker = SuggestionRanker.default(cooldownDays = 21)
        val ranked = ranker.rank(
            listOf(candidate(1, days = 2), candidate(2, days = null), candidate(3, days = 30, protein = 10.0)),
        )

        assertEquals(listOf(2L, 3L, 1L), ranked.map { it.candidate.recipeId })
    }

    @Test
    fun suggest_excludesMenuAndNeverRepeats() {
        val ranker = SuggestionRanker.default(21)
        val candidates = (1L..8L).map { candidate(it) }

        val picked = ranker.suggest(candidates, exclude = setOf(1, 2, 3), count = 5, random = Random(42))

        assertEquals(5, picked.size)
        assertEquals(picked.size, picked.toSet().size)
        assertTrue(picked.none { it in setOf(1L, 2L, 3L) })
    }

    @Test
    fun suggest_fewerCandidatesThanRequested() {
        val picked = SuggestionRanker.default(21).suggest(listOf(candidate(1), candidate(2)), emptySet(), 5, Random(1))

        assertEquals(setOf(1L, 2L), picked.toSet())
    }

    @Test
    fun suggest_sameSeedSameResult() {
        val ranker = SuggestionRanker.default(21)
        val candidates = (1L..20L).map { candidate(it, days = it) }

        assertEquals(
            ranker.suggest(candidates, emptySet(), 5, Random(7)),
            ranker.suggest(candidates, emptySet(), 5, Random(7)),
        )
    }

    @Test
    fun suggest_drawsOnlyFromTopOfPool() {
        val ranker = SuggestionRanker(listOf(CooldownTerm(100)), poolSize = 3)
        // Score rises with the id, so 8, 9 and 10 are the top 3.
        val candidates = (1L..10L).map { candidate(it, days = it * 10) }

        repeat(50) { seed ->
            val picked = ranker.suggest(candidates, emptySet(), 2, Random(seed))
            assertTrue(picked.toString(), picked.all { it in 8L..10L })
        }
    }

    @Test
    fun suggest_randomAmongTop_notAlwaysTheBest() {
        val ranker = SuggestionRanker.default(21)
        val candidates = (1L..10L).map { candidate(it) }

        val firstPicks = (0 until 50).map { seed -> ranker.suggest(candidates, emptySet(), 1, Random(seed)).single() }

        assertTrue(firstPicks.toSet().size > 1)
    }

    @Test
    fun suggest_prefersHigherScores() {
        val ranker = SuggestionRanker(listOf(ProteinTerm()))
        val strong = candidate(1, protein = 30.0)
        val weak = candidate(2, protein = 3.0)
        val random = Random(3)

        val picks = (0 until 1000).map { ranker.suggest(listOf(strong, weak), emptySet(), 1, random).single() }

        // Weights 1.0 vs 0.1: the strong recipe is drawn about 10 of 11 times.
        val strongShare = picks.count { it == 1L } / 1000.0
        assertEquals(10.0 / 11, strongShare, 0.05)
    }
}

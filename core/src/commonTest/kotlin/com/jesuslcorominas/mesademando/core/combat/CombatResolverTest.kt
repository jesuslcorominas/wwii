package com.jesuslcorominas.mesademando.core.combat

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.combat.BattleFixtures.attacker
import com.jesuslcorominas.mesademando.core.combat.BattleFixtures.battle
import com.jesuslcorominas.mesademando.core.combat.BattleFixtures.combined
import com.jesuslcorominas.mesademando.core.combat.BattleFixtures.defender
import com.jesuslcorominas.mesademando.core.combat.BattleFixtures.scaled
import com.jesuslcorominas.mesademando.core.combat.BattleFixtures.unitEliminated
import com.jesuslcorominas.mesademando.core.combat.BattleFixtures.unitRetreat
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.ruleset.CombatSystem
import com.jesuslcorominas.mesademando.core.ruleset.LoserOutcome
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CombatResolverTest {
    private fun ids(vararg names: String) = names.map(::CounterId)

    // Scaled die

    @Test
    fun scaledDieHigherTotalWinsAndEliminatesTheLosers() {
        val faces = ScriptedFaces(4, 3)
        val outcome = scaled.resolve(battle(listOf(attacker(1, 1)), listOf(defender(1, 1))), faces)

        assertEquals(CombatWinner.ATTACKER, outcome.winner)
        assertEquals(listOf(CombatRound(listOf(4), listOf(3), listOf(4), listOf(3))), outcome.rounds)
        assertEquals(ids("D-1"), outcome.eliminated)
        assertTrue(faces.allUsed)
    }

    @Test
    fun scaledDieTieIsThrownAgain() {
        val faces = ScriptedFaces(3, 3, 2, 5)
        val outcome = scaled.resolve(battle(listOf(attacker(1, 1)), listOf(defender(1, 1))), faces)

        assertEquals(CombatWinner.DEFENDER, outcome.winner)
        assertEquals(2, outcome.rounds.size)
        assertEquals(ids("A-1"), outcome.eliminated)
    }

    @Test
    fun scaledDieMultipliesTheFaceBySumOfFactors() {
        // Two attackers of 1 against one defender of 2 (a doubled mountain factor): 3x2 = 6 against 3x2 = 6,
        // then 2x2 = 4 against 4x2 = 8.
        val fight = battle(listOf(attacker(1, 1), attacker(2, 1)), listOf(defender(1, 2)))
        val outcome = scaled.resolve(fight, ScriptedFaces(3, 3, 2, 4))

        assertEquals(
            listOf(
                CombatRound(listOf(6), listOf(6), listOf(3), listOf(3)),
                CombatRound(listOf(4), listOf(8), listOf(2), listOf(4)),
            ),
            outcome.rounds,
        )
        assertEquals(ids("A-1", "A-2"), outcome.eliminated)
    }

    @Test
    fun scaledDieAddsABonusOnlyWhenEveryCounterOfTheSideHasIt() {
        val all = battle(listOf(attacker(1, 1)), listOf(defender(1, 1, bonus = 1), defender(0, 1, bonus = 2)))
        assertEquals(
            listOf(8),
            scaled
                .resolve(all, ScriptedFaces(5, 3))
                .rounds
                .single()
                .defender,
        )

        val some = battle(listOf(attacker(1, 1)), listOf(defender(1, 1, bonus = 1), defender(0, 1)))
        assertEquals(
            listOf(6),
            scaled
                .resolve(some, ScriptedFaces(5, 3))
                .rounds
                .single()
                .defender,
        )
    }

    @Test
    fun scaledDieCombinedPairRollsOnceWithTheFixedFactor() {
        val outcome = scaled.resolve(combined(3, defender(1, 2)), ScriptedFaces(3, 4))

        assertEquals(listOf(CombatRound(listOf(9), listOf(8), listOf(3), listOf(4))), outcome.rounds)
        assertEquals(ids("D-1"), outcome.eliminated)
    }

    @Test
    fun scaledDieLimitsCountersAndWantsEveryoneNextToEveryone() {
        val three = battle(listOf(attacker(1, 1), attacker(2, 1), attacker(0, 1, q = 1)), listOf(defender(1, 1)))
        assertEquals(CombatRejection.TooManyCounters(2, 3), scaled.participationIssue(three))

        // A-1 in (1,0) touches (0,1) and (1,1), not (2,1).
        val apart = battle(listOf(attacker(1, 1), attacker(2, 1)), listOf(defender(1, 1), defender(2, 1)))
        assertEquals(CombatRejection.NotAdjacent(CounterId("A-1"), HexCoord(2, 1)), scaled.participationIssue(apart))

        val twoAgainstTwo =
            battle(listOf(attacker(1, 1), attacker(2, 1, q = 1)), listOf(defender(0, 1), defender(1, 1)))
        assertNull(scaled.participationIssue(twoAgainstTwo))
    }

    @Test
    fun scaledDieNeedsTwoDifferentFaces() {
        assertFailsWith<IllegalArgumentException> { CombatSystem.ScaledDie(listOf(3, 3), null) }
    }

    // Unit rolls

    @Test
    fun unitRollsBestResultWinsAndEliminationRollsMustBeatTheLossFactor() {
        val faces = ScriptedFaces(7, 3, 6)
        val outcome = unitRetreat.resolve(battle(listOf(attacker(1, 5)), listOf(defender(1, 5))), faces)

        assertEquals(CombatWinner.ATTACKER, outcome.winner)
        assertEquals(listOf(CombatRound(listOf(12), listOf(8), listOf(7), listOf(3))), outcome.rounds)
        assertEquals(listOf(6), outcome.casualtyRolls)
        assertEquals(ids("D-1"), outcome.eliminated)
        assertTrue(faces.allUsed)
    }

    @Test
    fun unitRollsEliminationRollEqualToTheFactorRemovesNothing() {
        val outcome =
            unitRetreat.resolve(
                battle(listOf(attacker(1, 5)), listOf(defender(1, 5))),
                ScriptedFaces(7, 3, 5),
            )

        assertEquals(CombatWinner.ATTACKER, outcome.winner)
        assertEquals(emptyList(), outcome.eliminated)
    }

    @Test
    fun unitRollsTieHasNoEffect() {
        val faces = ScriptedFaces(4, 4)
        val outcome = unitRetreat.resolve(battle(listOf(attacker(1, 5)), listOf(defender(1, 5))), faces)

        assertNull(outcome.winner)
        assertEquals(emptyList(), outcome.casualtyRolls)
        assertEquals(emptyList(), outcome.eliminated)
        assertTrue(faces.allUsed)
    }

    @Test
    fun unitRollsCompareTheBestSingleResultNotTheSum() {
        // 1+5 and 9+5 against 8+5: the best attacker (14) beats 13. Two attackers fought, so two rolls, but
        // the only defender falls with the first.
        val fight = battle(listOf(attacker(1, 5), attacker(2, 5)), listOf(defender(1, 5)))
        val faces = ScriptedFaces(1, 9, 8, 9)
        val outcome = unitRetreat.resolve(fight, faces)

        assertEquals(CombatWinner.ATTACKER, outcome.winner)
        assertEquals(listOf(9), outcome.casualtyRolls)
        assertEquals(ids("D-1"), outcome.eliminated)
        assertTrue(faces.allUsed)
    }

    @Test
    fun unitRollsLosersFallInDeclaredOrder() {
        // The defender wins and throws once: the first declared attacker falls.
        val fight = battle(listOf(attacker(2, 5), attacker(1, 5)), listOf(defender(1, 5)))
        val outcome = unitRetreat.resolve(fight, ScriptedFaces(0, 1, 9, 9))

        assertEquals(CombatWinner.DEFENDER, outcome.winner)
        assertEquals(ids("A-2"), outcome.eliminated)
    }

    @Test
    fun unitRollsFailedRollStaysOnTheSameLoser() {
        // Defenders of 6 (naval) then 5: the first roll (6) does not beat 6, the second (7) removes the naval one.
        val fight =
            battle(
                listOf(attacker(1, 5), attacker(2, 5)),
                listOf(defender(1, 6, CounterType.NAVAL), defender(2, 5, q = 1)),
            )
        val outcome = unitRetreat.resolve(fight, ScriptedFaces(9, 9, 0, 0, 6, 7))

        assertEquals(ids("D-1"), outcome.eliminated)
        assertEquals(listOf(6, 7), outcome.casualtyRolls)
    }

    @Test
    fun unitRollsAddTheRollBonusOfEachDefender() {
        val outcome =
            unitRetreat.resolve(
                battle(listOf(attacker(1, 5)), listOf(defender(1, 5, bonus = 2))),
                ScriptedFaces(6, 4),
            )

        assertEquals(listOf(CombatRound(listOf(11), listOf(11), listOf(6), listOf(4))), outcome.rounds)
        assertNull(outcome.winner)
    }

    @Test
    fun unitRollsWithEliminatedLoserRemovesEveryLoserWithoutRolls() {
        val fight = battle(listOf(attacker(1, 5)), listOf(defender(1, 5), defender(0, 5)))
        val faces = ScriptedFaces(9, 0, 0)
        val outcome = unitEliminated.resolve(fight, faces)

        assertEquals(ids("D-1", "D-0"), outcome.eliminated)
        assertEquals(emptyList(), outcome.casualtyRolls)
        assertTrue(faces.allUsed)
    }

    @Test
    fun unitRollsCombinedPairLosesBothFromTheThreshold() {
        // The pair rolls once (0 + 7) against 9 + 5; the defender throws once: 8 reaches the threshold.
        val both = unitRetreat.resolve(combined(7, defender(1, 5)), ScriptedFaces(0, 9, 8))
        assertEquals(CombatWinner.DEFENDER, both.winner)
        assertEquals(listOf(CombatRound(listOf(7), listOf(14), listOf(0), listOf(9))), both.rounds)
        assertEquals(ids("A-1", "A-2"), both.eliminated)

        val none = unitRetreat.resolve(combined(7, defender(1, 5)), ScriptedFaces(0, 9, 7))
        assertEquals(emptyList(), none.eliminated)
    }

    @Test
    fun unitRollsCombinedPairThatWinsThrowsOncePerCounter() {
        val faces = ScriptedFaces(9, 0, 3, 6)
        val outcome = unitRetreat.resolve(combined(7, defender(1, 5)), faces)

        assertEquals(CombatWinner.ATTACKER, outcome.winner)
        assertEquals(listOf(3, 6), outcome.casualtyRolls)
        assertEquals(ids("D-1"), outcome.eliminated)
        assertTrue(faces.allUsed)
    }

    @Test
    fun unitRollsHaveNoLimitButEveryoneTouchesSomeone() {
        val many =
            battle(
                listOf(attacker(1, 5), attacker(2, 5), attacker(3, 5)),
                listOf(defender(1, 5), defender(2, 5)),
            )
        assertNull(unitRetreat.participationIssue(many))

        val lonelyAttacker = battle(listOf(attacker(1, 5), attacker(5, 5)), listOf(defender(1, 5)))
        assertEquals(
            CombatRejection.NotAdjacent(CounterId("A-5"), null),
            unitRetreat.participationIssue(lonelyAttacker),
        )

        val lonelyDefender = battle(listOf(attacker(1, 5)), listOf(defender(1, 5), defender(4, 5)))
        assertEquals(CombatRejection.NoAttackerNextTo(HexCoord(4, 1)), unitRetreat.participationIssue(lonelyDefender))
    }

    @Test
    fun resolversComeFromTheConfiguredSystem() {
        val scaledRules =
            com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
                .scaled()
                .config.combat
        val unitRules =
            com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
                .unitRolls()
                .config.combat

        assertTrue(CombatResolvers.of(scaledRules) is ScaledDieResolver)
        assertEquals(2, CombatResolvers.of(scaledRules).maxCountersPerSide)
        assertTrue(CombatResolvers.of(unitRules) is UnitRollsResolver)
        assertNull(CombatResolvers.of(unitRules).maxCountersPerSide)
        assertTrue(unitRules.loser is LoserOutcome.Retreat)
    }
}

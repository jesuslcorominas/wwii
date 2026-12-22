package com.jesuslcorominas.mesademando.core.combat

import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.combat.BattleFixtures.attacker
import com.jesuslcorominas.mesademando.core.combat.BattleFixtures.battle
import com.jesuslcorominas.mesademando.core.combat.BattleFixtures.combined
import com.jesuslcorominas.mesademando.core.combat.BattleFixtures.defender
import com.jesuslcorominas.mesademando.core.combat.BattleFixtures.scaled
import com.jesuslcorominas.mesademando.core.combat.BattleFixtures.unitEliminated
import com.jesuslcorominas.mesademando.core.combat.BattleFixtures.unitRetreat
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CombatOddsTest {
    private val exact = 1e-12

    @Test
    fun scaledDieEvenFightIsEven() {
        val odds = scaled.odds(battle(listOf(attacker(1, 1)), listOf(defender(1, 1))))

        assertEquals(0.5, odds.attackerWins, exact)
        assertEquals(0.5, odds.defenderWins, exact)
        assertEquals(0.0, odds.noEffect, exact)
        assertEquals(0.5, odds.defenderLosses[0], exact)
        assertEquals(0.5, odds.defenderLosses[1], exact)
    }

    @Test
    fun scaledDieAgainstADoubledDefenderByHand() {
        // Faces 2,3,3,4,4,5 against twice the same faces: of 36 pairs, only (5, 2) wins and (4, 2) twice ties.
        val odds = scaled.odds(battle(listOf(attacker(1, 1)), listOf(defender(1, 2))))

        assertEquals(1.0 / 34, odds.attackerWins, exact)
        assertEquals(33.0 / 34, odds.defenderWins, exact)
        assertEquals(1.0 / 34, odds.attackerLosses[0], exact)
        assertEquals(33.0 / 34, odds.attackerLosses[1], exact)
    }

    @Test
    fun unitRollsEvenFightByHand() {
        // Faces 0..9 on both sides: 45 pairs win, 45 lose, 10 tie. A winning roll above 5 is 6..9: 40 %.
        val odds = unitRetreat.odds(battle(listOf(attacker(1, 5)), listOf(defender(1, 5))))

        assertEquals(0.45, odds.attackerWins, exact)
        assertEquals(0.45, odds.defenderWins, exact)
        assertEquals(0.10, odds.noEffect, exact)
        assertEquals(0.45 * 0.4, odds.defenderLosses[1], exact)
        assertEquals(1 - 0.45 * 0.4, odds.defenderLosses[0], exact)
    }

    @Test
    fun unitRollsEliminatedLoserLosesEverything() {
        val odds = unitEliminated.odds(battle(listOf(attacker(1, 5)), listOf(defender(1, 5), defender(0, 5))))

        assertEquals(odds.attackerWins, odds.defenderLosses[2], exact)
        assertEquals(0.0, odds.defenderLosses[1], exact)
    }

    @Test
    fun combinedPairLosesBothWithTheTopRolls() {
        val odds = unitRetreat.odds(combined(7, defender(1, 5)))

        // The defender only removes the pair with 8 or 9, and then both fall.
        assertEquals(0.0, odds.attackerLosses[1], exact)
        assertEquals(odds.defenderWins * 0.2, odds.attackerLosses[2], exact)
    }

    @Test
    fun oddsMatchASeededSimulation() {
        val cases =
            listOf(
                scaled to battle(listOf(attacker(1, 1)), listOf(defender(1, 2))),
                scaled to battle(listOf(attacker(1, 1), attacker(2, 1)), listOf(defender(1, 1, bonus = 1))),
                scaled to combined(3, defender(1, 2)),
                unitRetreat to battle(listOf(attacker(1, 5)), listOf(defender(1, 5, bonus = 1))),
                unitRetreat to
                    battle(
                        listOf(attacker(1, 5), attacker(2, 5), attacker(3, 5)),
                        listOf(defender(1, 6, CounterType.NAVAL), defender(2, 5, bonus = 2)),
                    ),
                unitRetreat to combined(7, defender(1, 6, CounterType.NAVAL)),
                unitEliminated to battle(listOf(attacker(1, 5)), listOf(defender(1, 5), defender(0, 5))),
            )
        cases.forEachIndexed {
            index,
            (resolver, fight),
            ->
            checkAgainstSimulation(resolver, fight, seed = 1939L + index)
        }
    }

    private fun checkAgainstSimulation(
        resolver: CombatResolver,
        fight: Battle,
        seed: Long,
    ) {
        val runs = 40_000
        val source = SeededFaces(seed)
        var attackerWins = 0
        var defenderWins = 0
        val attackerLost = IntArray(fight.attackers.size + 1)
        val defenderLost = IntArray(fight.defenders.size + 1)
        val attackerIds = fight.attackers.map { it.id }.toSet()
        repeat(runs) {
            val outcome = resolver.resolve(fight, source)
            when (outcome.winner) {
                CombatWinner.ATTACKER -> attackerWins++
                CombatWinner.DEFENDER -> defenderWins++
                null -> Unit
            }
            val fallenAttackers = outcome.eliminated.count { it in attackerIds }
            attackerLost[fallenAttackers]++
            defenderLost[outcome.eliminated.size - fallenAttackers]++
        }
        val odds = resolver.odds(fight)
        // Four standard deviations of a frequency near one half over 40 000 runs.
        val tolerance = 0.01
        val label = "$fight with seed $seed"
        assertClose(odds.attackerWins, attackerWins.toDouble() / runs, tolerance, label)
        assertClose(odds.defenderWins, defenderWins.toDouble() / runs, tolerance, label)
        odds.attackerLosses.forEachIndexed {
            n,
            p,
            ->
            assertClose(p, attackerLost[n].toDouble() / runs, tolerance, label)
        }
        odds.defenderLosses.forEachIndexed {
            n,
            p,
            ->
            assertClose(p, defenderLost[n].toDouble() / runs, tolerance, label)
        }
        assertEquals(1.0, odds.attackerWins + odds.defenderWins + odds.noEffect, exact)
        assertEquals(1.0, odds.attackerLosses.sum(), 1e-9)
        assertEquals(1.0, odds.defenderLosses.sum(), 1e-9)
    }

    private fun assertClose(
        expected: Double,
        actual: Double,
        tolerance: Double,
        label: String,
    ) = assertTrue(abs(expected - actual) <= tolerance, "Expected $expected but simulated $actual in $label")
}

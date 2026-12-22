package com.jesuslcorominas.mesademando.core.combat

import com.jesuslcorominas.mesademando.core.ruleset.CombatSystem

/**
 * [CombatSystem.ScaledDie]: each side throws the die once and multiplies the face by the sum of its
 * factors; the higher total wins and every counter of the losing side is eliminated. A tie is thrown
 * again. A roll bonus goes to the face of a side only when every counter of that side has it (the
 * smallest bonus of the side), since there is one die per side. Every attacker must be next to every
 * defender, with at most [CombatSystem.ScaledDie.maxCountersPerSide] counters on each side.
 *
 * The losers are always eliminated: this system does not read `combat.loser`.
 */
class ScaledDieResolver(
    private val system: CombatSystem.ScaledDie,
) : CombatResolver {
    override val maxCountersPerSide: Int? get() = system.maxCountersPerSide

    override fun participationIssue(battle: Battle): CombatRejection? {
        val max = system.maxCountersPerSide
        if (max != null) {
            val most = maxOf(battle.attackers.size, battle.defenders.size)
            if (most > max) return CombatRejection.TooManyCounters(max, most)
        }
        return allAdjacent(battle)
    }

    override fun resolve(
        battle: Battle,
        source: FaceSource,
    ): BattleOutcome {
        val sides = Sides(battle)
        val rounds = mutableListOf<CombatRound>()
        while (true) {
            val attackerFace = source.roll(system.faces)
            val defenderFace = source.roll(system.faces)
            val attacker = sides.attackerTotal(attackerFace)
            val defender = sides.defenderTotal(defenderFace)
            rounds += CombatRound(listOf(attacker), listOf(defender), listOf(attackerFace), listOf(defenderFace))
            if (attacker != defender) {
                val winner = if (attacker > defender) CombatWinner.ATTACKER else CombatWinner.DEFENDER
                val losers = if (winner == CombatWinner.ATTACKER) battle.defenders else battle.attackers
                return BattleOutcome(winner, rounds, emptyList(), losers.map { it.id })
            }
        }
    }

    override fun odds(battle: Battle): CombatOdds {
        val sides = Sides(battle)
        val faces = system.faces
        var attackerAhead = 0
        var defenderAhead = 0
        for (attackerFace in faces) {
            val attacker = sides.attackerTotal(attackerFace)
            for (defenderFace in faces) {
                val defender = sides.defenderTotal(defenderFace)
                if (attacker > defender) {
                    attackerAhead++
                } else if (defender > attacker) {
                    defenderAhead++
                }
            }
        }
        // A tie is thrown again, so only the decisive pairs count. Two different faces make one exist.
        val decisive = (attackerAhead + defenderAhead).toDouble()
        val attackerWins = attackerAhead / decisive
        val defenderWins = defenderAhead / decisive
        return CombatOdds(
            attackerWins = attackerWins,
            defenderWins = defenderWins,
            noEffect = 0.0,
            attackerLosses = allOrNothing(battle.attackers.size, defenderWins),
            defenderLosses = allOrNothing(battle.defenders.size, attackerWins),
        )
    }

    /** Losing every one of [counters] with probability [lose], none otherwise. */
    private fun allOrNothing(
        counters: Int,
        lose: Double,
    ): List<Double> =
        List(counters + 1) { n ->
            if (n == 0) {
                1.0 - lose
            } else if (n == counters) {
                lose
            } else {
                0.0
            }
        }

    private class Sides(
        battle: Battle,
    ) {
        private val attackerSum = battle.attackingRollers.sumOf { it.factor }
        private val attackerBonus = battle.attackingRollers.minOf { it.rollBonus }
        private val defenderSum = battle.defenders.sumOf { it.factor }
        private val defenderBonus = battle.defenders.minOf { it.rollBonus }

        fun attackerTotal(face: Int): Int = (face + attackerBonus) * attackerSum

        fun defenderTotal(face: Int): Int = (face + defenderBonus) * defenderSum
    }
}

package com.jesuslcorominas.mesademando.core.combat

import com.jesuslcorominas.mesademando.core.ruleset.CombatSystem
import com.jesuslcorominas.mesademando.core.ruleset.LoserOutcome

/**
 * [CombatSystem.UnitRolls]: every rolling counter throws the die and adds its factor and bonus; the side
 * with the best single result wins and a tie has no effect. Then the winner throws once per counter of
 * its own that fought: each face above the loss factor of the next losing counter still standing
 * removes it (losers fall in declared order). In a combined attack the pair rolls once; if it loses and
 * a face reaches [bothAttackersLostFrom], both attackers fall.
 *
 * With [LoserOutcome.Eliminated] every loser falls and no elimination roll is thrown. With
 * [LoserOutcome.Retreat] the losers the rolls do not remove stay standing, and `Combat` makes them
 * retreat ([Retreat]).
 *
 * No limit on counters: every attacker must be next to some defender and every defender next to some
 * attacker.
 */
class UnitRollsResolver(
    private val system: CombatSystem.UnitRolls,
    private val loser: LoserOutcome,
    private val bothAttackersLostFrom: Int?,
) : CombatResolver {
    private val faces = system.faces

    override val maxCountersPerSide: Int? get() = null

    override fun participationIssue(battle: Battle): CombatRejection? = eachTouches(battle)

    override fun resolve(
        battle: Battle,
        source: FaceSource,
    ): BattleOutcome {
        val attackerFaces = battle.attackingRollers.map { source.roll(faces) }
        val defenderFaces = battle.defenders.map { source.roll(faces) }
        val attacker = battle.attackingRollers.mapIndexed { i, it -> attackerFaces[i] + it.factor + it.rollBonus }
        val defender = battle.defenders.mapIndexed { i, it -> defenderFaces[i] + it.factor + it.rollBonus }
        val rounds = listOf(CombatRound(attacker, defender, attackerFaces, defenderFaces))
        val winner =
            when {
                attacker.max() > defender.max() -> CombatWinner.ATTACKER
                defender.max() > attacker.max() -> CombatWinner.DEFENDER
                else -> return BattleOutcome(null, rounds, emptyList(), emptyList())
            }
        val casualties = Casualties(battle, winner)
        // Every loser falls anyway: no elimination roll would change anything.
        if (loser == LoserOutcome.Eliminated) {
            return BattleOutcome(winner, rounds, emptyList(), casualties.queue.map { it.id })
        }
        val rolls = mutableListOf<Int>()
        var fallen = 0
        repeat(casualties.rolls) {
            if (fallen == casualties.queue.size) return@repeat
            val face = source.roll(faces)
            rolls += face
            fallen += casualties.kills(face, fallen)
        }
        return BattleOutcome(winner, rounds, rolls, casualties.queue.take(fallen).map { it.id })
    }

    override fun odds(battle: Battle): CombatOdds {
        val attackerMax = maxDistribution(battle.attackingRollers)
        val defenderMax = maxDistribution(battle.defenders)
        var attackerWins = 0.0
        var defenderWins = 0.0
        for ((value, p) in attackerMax) {
            for ((other, q) in defenderMax) {
                if (value > other) {
                    attackerWins += p * q
                } else if (other > value) {
                    defenderWins += p * q
                }
            }
        }
        val noEffect = 1.0 - attackerWins - defenderWins
        val defenderFall = fallDistribution(Casualties(battle, CombatWinner.ATTACKER))
        val attackerFall = fallDistribution(Casualties(battle, CombatWinner.DEFENDER))
        return CombatOdds(
            attackerWins = attackerWins,
            defenderWins = defenderWins,
            noEffect = noEffect,
            attackerLosses = mix(attackerFall, defenderWins),
            defenderLosses = mix(defenderFall, attackerWins),
        )
    }

    /** Losing per [fall] with probability [lose], nothing otherwise. */
    private fun mix(
        fall: DoubleArray,
        lose: Double,
    ): List<Double> = fall.mapIndexed { n, p -> p * lose + if (n == 0) 1.0 - lose else 0.0 }

    /** Probability of each best result of [rollers]: the product of their cumulative distributions. */
    private fun maxDistribution(rollers: List<Fighter>): List<Pair<Int, Double>> {
        val values =
            rollers
                .flatMap { roller ->
                    faces.map { it + roller.factor + roller.rollBonus }
                }.distinct()
                .sorted()
        var below = 0.0
        return values.map { value ->
            val atMost =
                rollers.fold(1.0) { acc, roller ->
                    acc * faces.count { it + roller.factor + roller.rollBonus <= value } / faces.size
                }
            (value to atMost - below).also { below = atMost }
        }
    }

    /** Probability that exactly n losers fall, for n from 0 to all of them, given that the winner is known. */
    private fun fallDistribution(casualties: Casualties): DoubleArray {
        val size = casualties.queue.size
        // Every loser falls anyway, as in resolve: no roll is thrown.
        if (loser == LoserOutcome.Eliminated) return DoubleArray(size + 1).also { it[size] = 1.0 }
        var current = DoubleArray(size + 1).also { it[0] = 1.0 }
        repeat(casualties.rolls) {
            val next = DoubleArray(size + 1)
            for (fallen in 0..size) {
                val p = current[fallen]
                if (p == 0.0) continue
                if (fallen == size) {
                    next[fallen] += p
                    continue
                }
                for (face in faces) next[fallen + casualties.kills(face, fallen)] += p / faces.size
            }
            current = next
        }
        return current
    }

    /** The elimination rolls of [winner]: how many it throws and against which losing counters. */
    private inner class Casualties(
        battle: Battle,
        winner: CombatWinner,
    ) {
        val queue: List<Fighter> = if (winner == CombatWinner.ATTACKER) battle.defenders else battle.attackers
        val rolls: Int = if (winner == CombatWinner.ATTACKER) battle.attackers.size else battle.defenders.size
        private val combinedPairLoses = battle.kind == BattleKind.COMBINED && winner == CombatWinner.DEFENDER

        /** How many losers [face] removes when [fallen] have already fallen. */
        fun kills(
            face: Int,
            fallen: Int,
        ): Int {
            val both = bothAttackersLostFrom
            return when {
                combinedPairLoses && both != null && face >= both -> minOf(2, queue.size - fallen)
                face > queue[fallen].lossFactor -> 1
                else -> 0
            }
        }
    }
}

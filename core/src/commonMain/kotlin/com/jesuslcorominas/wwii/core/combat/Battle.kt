package com.jesuslcorominas.wwii.core.combat

import com.jesuslcorominas.wwii.core.catalog.CounterId
import com.jesuslcorominas.wwii.core.catalog.CounterType
import com.jesuslcorominas.wwii.core.map.HexCoord

/** What fights what in a combat. */
enum class BattleKind {
    /** Land and naval counters against land and naval counters. */
    SURFACE,

    /** Aircraft against aircraft. */
    AIR,

    /** One surface counter and one aircraft together against a single counter, with fixed factors. */
    COMBINED,
}

/**
 * A counter in a combat, with the values the combat system uses: [factor] for the combat roll (already
 * multiplied by a mountain, or the fixed factor of a combined attack), [rollBonus] added to its result
 * (mountain and river) and [lossFactor], the factor an elimination roll has to beat to remove it.
 */
data class Fighter(
    val id: CounterId,
    val type: CounterType,
    val hex: HexCoord,
    val factor: Int,
    val lossFactor: Int = factor,
    val rollBonus: Int = 0,
) {
    init {
        require(factor > 0 && lossFactor > 0) { "Combat factors must be positive" }
        require(rollBonus >= 0) { "A roll bonus must not be negative" }
    }
}

/**
 * A declared combat as pure data: no map, no preset and no diplomacy. The combat systems resolve it and
 * work out its odds. [attackers] are in the order of the action and [defenders] in the order of its
 * target hexes: casualties follow that order.
 */
data class Battle(
    val kind: BattleKind,
    val attackers: List<Fighter>,
    val defenders: List<Fighter>,
) {
    init {
        require(attackers.isNotEmpty() && defenders.isNotEmpty()) { "A combat needs counters on both sides" }
        require(kind != BattleKind.COMBINED || (attackers.size == 2 && defenders.size == 1)) {
            "A combined attack is two attackers against one defender"
        }
    }

    /**
     * The attackers that roll the combat die: in a combined attack the pair rolls once, with the factor of
     * the first; otherwise every attacker.
     */
    val attackingRollers: List<Fighter>
        get() = if (kind == BattleKind.COMBINED) attackers.take(1) else attackers
}

/** Which side won a combat. */
enum class CombatWinner {
    ATTACKER,
    DEFENDER,
}

/**
 * One throw of both sides: the result of each roller ([attacker], [defender]) after factors and
 * bonuses, and the face of the die each one threw ([attackerFaces], [defenderFaces], in the same order).
 * A scaled die has one result per side; unit rolls, one per rolling counter.
 */
data class CombatRound(
    val attacker: List<Int>,
    val defender: List<Int>,
    val attackerFaces: List<Int>,
    val defenderFaces: List<Int>,
) {
    init {
        require(attacker.size == attackerFaces.size && defender.size == defenderFaces.size) {
            "Each result of a combat round needs its face"
        }
    }
}

/**
 * How a combat ended: the [winner] (null when it had no effect), every round thrown (more than one when
 * ties are rolled again), the face of each elimination roll of the winner and the counters [eliminated],
 * in the order they fell.
 */
data class BattleOutcome(
    val winner: CombatWinner?,
    val rounds: List<CombatRound>,
    val casualtyRolls: List<Int>,
    val eliminated: List<CounterId>,
)

/** Where the faces of a combat come from: the game's dice in a game, a seeded generator in a simulation. */
fun interface FaceSource {
    /** Throws a die with these [faces] (each equally likely) and returns the value of the face. */
    fun roll(faces: List<Int>): Int
}

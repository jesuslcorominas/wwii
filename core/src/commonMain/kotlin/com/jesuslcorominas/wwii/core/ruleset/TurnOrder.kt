package com.jesuslcorominas.wwii.core.ruleset

import com.jesuslcorominas.wwii.core.nation.Side

/**
 * Order in which sides play each turn: the [RuleBlock.TURN_ORDER] block. A list of [segments], each one
 * in force from its first turn until the next segment starts. Turn numbers are campaign turns.
 */
data class TurnOrder(
    val segments: List<TurnOrderSegment>,
) {
    init {
        require(segments.isNotEmpty()) { "A turn order needs at least one segment" }
        require(segments.first().fromTurn == 1) { "The first segment of a turn order must start in turn 1" }
        require(segments.zipWithNext().all { (a, b) -> a.fromTurn < b.fromTurn }) {
            "Turn order segments must start in increasing turns"
        }
    }

    /** The rule in force in [turn]. The initial deployment (turn 0) follows the rule of turn 1. */
    fun ruleFor(turn: Int): TurnOrderRule = segments.last { it.fromTurn <= maxOf(turn, 1) }.rule
}

/** [rule] applies from [fromTurn] until the next segment. */
data class TurnOrderSegment(
    val fromTurn: Int,
    val rule: TurnOrderRule,
)

/** How the order of a turn is decided. */
sealed interface TurnOrderRule {
    /** The sides that play, in a reference order. */
    val sides: List<Side>

    /** [sides] always play in this order. */
    data class Fixed(
        override val sides: List<Side>,
    ) : TurnOrderRule {
        init {
            requireSides(sides)
        }
    }

    /**
     * Each turn the [sides] roll for initiative and play from the highest roll. Ties are broken by
     * [tieBreak]. [sides] gives the order used before any initiative has been rolled.
     */
    data class Initiative(
        override val sides: List<Side>,
        val tieBreak: InitiativeTieBreak,
    ) : TurnOrderRule {
        init {
            requireSides(sides)
        }
    }
}

/** How tied initiative rolls are ordered. */
enum class InitiativeTieBreak {
    /** Tied sides play in the reverse of the order they played in the previous turn. */
    REVERSE_PREVIOUS_ORDER,
}

private fun requireSides(sides: List<Side>) {
    require(sides.isNotEmpty()) { "A turn order rule needs at least one side" }
    require(sides.distinct().size == sides.size) { "Sides must not repeat in a turn order rule" }
    require(Side.NEUTRAL !in sides) { "Neutrals do not take turns" }
}

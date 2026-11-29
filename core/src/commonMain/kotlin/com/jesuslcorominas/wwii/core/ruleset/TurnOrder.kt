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
     * Each turn the [sides] roll a die with [faces] for initiative and play from the highest value. Ties
     * are broken by [tieBreak]. [sides] gives the order used before any initiative has been rolled (the
     * initial deployment, when the first segment is an initiative one).
     */
    data class Initiative(
        override val sides: List<Side>,
        val tieBreak: InitiativeTieBreak,
        /** Values of the faces of the die, in face order: a roll of n reads `faces[n - 1]`. */
        val faces: List<Int>,
    ) : TurnOrderRule {
        init {
            requireSides(sides)
            require(faces.size >= 2) { "An initiative die needs at least two faces" }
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

/** The initiative value one side got. */
data class InitiativeRoll(
    val side: Side,
    val value: Int,
)

/** How the initiative rolls of a turn become the order of play. */
object InitiativeOrder {
    /**
     * Sides of [rolls] from the highest value to the lowest. Tied sides follow [tieBreak] against
     * [previousOrder], the order of the turn before; a tied side missing from it goes after the ones in
     * it, in the order of [rolls].
     */
    fun resolve(
        rolls: List<InitiativeRoll>,
        previousOrder: List<Side>,
        tieBreak: InitiativeTieBreak,
    ): List<Side> {
        val tied =
            when (tieBreak) {
                // Later in the previous turn plays earlier now; sides that did not play go last.
                InitiativeTieBreak.REVERSE_PREVIOUS_ORDER ->
                    compareBy<InitiativeRoll> { it.side !in previousOrder }
                        .thenByDescending { previousOrder.indexOf(it.side) }
            }
        return rolls.sortedWith(compareByDescending<InitiativeRoll> { it.value }.then(tied)).map { it.side }
    }
}

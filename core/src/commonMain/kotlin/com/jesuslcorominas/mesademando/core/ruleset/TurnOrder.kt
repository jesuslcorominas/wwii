package com.jesuslcorominas.mesademando.core.ruleset

import com.jesuslcorominas.mesademando.core.nation.Side

/**
 * Order in which sides play each turn: the [RuleBlock.TURN_ORDER] block. A list of [segments], each one
 * in force from its first turn until the next segment starts. Turn numbers are campaign turns. Not a data
 * class so that it keeps its own copy of [segments] (see ADR 0027); equality and [copy] work as in one.
 */
class TurnOrder(
    segments: List<TurnOrderSegment>,
) {
    val segments: List<TurnOrderSegment> = segments.toList()

    init {
        require(this.segments.isNotEmpty()) { "A turn order needs at least one segment" }
        require(this.segments.first().fromTurn == 1) { "The first segment of a turn order must start in turn 1" }
        require(this.segments.zipWithNext().all { (a, b) -> a.fromTurn < b.fromTurn }) {
            "Turn order segments must start in increasing turns"
        }
    }

    /** The rule in force in [turn]. The initial deployment (turn 0) follows the rule of turn 1. */
    fun ruleFor(turn: Int): TurnOrderRule = segments.last { it.fromTurn <= maxOf(turn, 1) }.rule

    fun copy(segments: List<TurnOrderSegment> = this.segments): TurnOrder = TurnOrder(segments)

    override fun equals(other: Any?): Boolean = other is TurnOrder && segments == other.segments

    override fun hashCode(): Int = segments.hashCode()

    override fun toString(): String = "TurnOrder(segments=$segments)"
}

/** [rule] applies from [fromTurn] until the next segment. */
data class TurnOrderSegment(
    val fromTurn: Int,
    val rule: TurnOrderRule,
)

/**
 * How the order of a turn is decided. The variants are not data classes so that they keep their own copy
 * of their lists (see ADR 0027); equality and `copy` work as in one.
 */
sealed interface TurnOrderRule {
    /** The sides that play, in a reference order. */
    val sides: List<Side>

    /** [sides] always play in this order. */
    class Fixed(
        sides: List<Side>,
    ) : TurnOrderRule {
        override val sides: List<Side> = sides.toList()

        init {
            requireSides(this.sides)
        }

        fun copy(sides: List<Side> = this.sides): Fixed = Fixed(sides)

        override fun equals(other: Any?): Boolean = other is Fixed && sides == other.sides

        override fun hashCode(): Int = sides.hashCode()

        override fun toString(): String = "Fixed(sides=$sides)"
    }

    /**
     * Each turn the [sides] roll a die with [faces] for initiative and play from the highest value. Ties
     * are broken by [tieBreak]. [sides] gives the order used before any initiative has been rolled (the
     * initial deployment, when the first segment is an initiative one).
     */
    class Initiative(
        sides: List<Side>,
        val tieBreak: InitiativeTieBreak,
        /** Values of the faces of the die, in face order: a roll of n reads `faces[n - 1]`. */
        faces: List<Int>,
    ) : TurnOrderRule {
        override val sides: List<Side> = sides.toList()
        val faces: List<Int> = faces.toList()

        init {
            requireSides(this.sides)
            require(this.faces.size >= 2) { "An initiative die needs at least two faces" }
            require(this.faces.all { it > 0 }) { "Faces of an initiative die must be positive" }
        }

        fun copy(
            sides: List<Side> = this.sides,
            tieBreak: InitiativeTieBreak = this.tieBreak,
            faces: List<Int> = this.faces,
        ): Initiative = Initiative(sides, tieBreak, faces)

        override fun equals(other: Any?): Boolean =
            other is Initiative && sides == other.sides && tieBreak == other.tieBreak && faces == other.faces

        override fun hashCode(): Int = listOf(sides, tieBreak, faces).hashCode()

        override fun toString(): String = "Initiative(sides=$sides, tieBreak=$tieBreak, faces=$faces)"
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

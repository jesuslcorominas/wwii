package com.jesuslcorominas.mesademando.core.ruleset

/** Naval and air transport: the [RuleBlock.TRANSPORT] block. */
data class TransportRules(
    /** Land counters a naval counter can carry. */
    val navalCapacity: Int,
    /** Land counters an air counter can carry from airfield to airfield. */
    val airCapacity: Int,
    val embarkCost: EmbarkCost,
    /** Whether a naval counter in a strait can let land counters cross it, and how; null: it cannot. */
    val straitBridge: StraitBridge?,
) {
    init {
        require(navalCapacity >= 1) { "Naval capacity must be at least 1" }
        require(airCapacity >= 1) { "Air capacity must be at least 1" }
    }
}

/** What a land counter pays to go aboard and to land. */
sealed interface EmbarkCost {
    /** [boarding] movement points to go aboard and [landing] to get off. */
    data class Points(
        val boarding: Int,
        val landing: Int,
    ) : EmbarkCost {
        init {
            require(boarding >= 0 && landing >= 0) { "Embark costs must not be negative" }
        }
    }

    /** Going aboard or landing uses the counter's whole movement for the turn. */
    data object WholeMovement : EmbarkCost
}

/** A naval counter in a strait carries up to [countersPerTurn] land counters across, each paying [cost]. */
data class StraitBridge(
    val countersPerTurn: Int,
    val cost: Int,
) {
    init {
        require(countersPerTurn >= 1) { "A strait bridge must carry at least one counter" }
        require(cost >= 0) { "Strait bridge cost must not be negative" }
    }
}

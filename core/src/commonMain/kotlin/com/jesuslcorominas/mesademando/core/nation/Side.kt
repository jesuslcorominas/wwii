package com.jesuslcorominas.mesademando.core.nation

/**
 * The side a nation fights for. It is not part of the map: it depends on the ruleset and changes
 * during a game (neutrals entering the war), so whoever knows it passes a `(NationId) -> Side`
 * lookup to the map when grouping by side.
 */
enum class Side {
    AXIS,
    WESTERN_ALLIES,
    USSR,
    NEUTRAL,
}

/** Sides that fight: every side but [Side.NEUTRAL], in declaration order. */
val BELLIGERENT_SIDES: List<Side> = Side.entries.filter { it != Side.NEUTRAL }

/**
 * Whether this side and [other] fight together: the same belligerent side, or the western allies and
 * the USSR, who win together. Neutrals are allied with nobody, not even with each other.
 */
fun Side.isAlliedWith(other: Side): Boolean =
    when {
        this == Side.NEUTRAL || other == Side.NEUTRAL -> false
        this == other -> true
        else -> this in ALLIES && other in ALLIES
    }

private val ALLIES = setOf(Side.WESTERN_ALLIES, Side.USSR)

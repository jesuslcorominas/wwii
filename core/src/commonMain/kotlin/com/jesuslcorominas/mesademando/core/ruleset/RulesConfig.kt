package com.jesuslcorominas.mesademando.core.ruleset

import com.jesuslcorominas.mesademando.core.catalog.CounterType

/**
 * Every rule that can differ between rulesets, as plain data. Rules of the engine read it through
 * `Ruleset.config`; none of them asks which preset is being played.
 *
 * The config is saved whole with the game, so a replay always uses the values the game was played with,
 * even if a preset changes later. It is grouped in [RuleBlock]s, the unit a game can take from another
 * preset; [movement] and [victory] are not blocks.
 */
data class RulesConfig(
    val movement: MovementRules,
    val combat: CombatRules,
    val mountain: MountainRules,
    val passOver: PassOverRule,
    val transport: TransportRules,
    val turnOrder: TurnOrder,
    val cityCapture: CityCaptureRule,
    val cityVictory: CityVictoryRules,
    val specials: SpecialSelection,
    val warEntry: WarEntryRules,
    val victory: VictoryRules,
)

/**
 * Movement allowance of each counter type and what crossing a river costs. Not a data class so that it keeps
 * its own copy of [factors] (see ADR 0027); equality and [copy] work as in one.
 */
class MovementRules(
    factors: Map<CounterType, Int>,
    /** Extra movement points a land counter pays to cross a river side. */
    val riverCrossingCost: Int,
) {
    val factors: Map<CounterType, Int> = factors.toMap()

    init {
        requireFactorPerType(this.factors, "movement")
        require(riverCrossingCost >= 0) { "River crossing cost must not be negative" }
    }

    fun factorOf(type: CounterType): Int = factors.getValue(type)

    fun copy(
        factors: Map<CounterType, Int> = this.factors,
        riverCrossingCost: Int = this.riverCrossingCost,
    ): MovementRules = MovementRules(factors, riverCrossingCost)

    override fun equals(other: Any?): Boolean =
        other is MovementRules && factors == other.factors && riverCrossingCost == other.riverCrossingCost

    override fun hashCode(): Int = 31 * factors.hashCode() + riverCrossingCost

    override fun toString(): String = "MovementRules(factors=$factors, riverCrossingCost=$riverCrossingCost)"
}

/** Victory rules shared by every preset; the extra city conditions are in [CityVictoryRules]. */
data class VictoryRules(
    /** A side wins at the end of a turn if it has this many times the counters of the enemy. */
    val forceRatio: Int,
    val afterLastTurn: AfterLastTurn,
) {
    init {
        require(forceRatio >= 2) { "Force ratio must be at least 2" }
    }
}

/** What happens when the last turn of the campaign ends and nobody has won. */
enum class AfterLastTurn {
    /** The game ends in a draw. */
    DRAW,

    /** The game goes on, turn after turn, until a side wins. */
    KEEP_PLAYING,
}

internal fun requireFactorPerType(
    factors: Map<CounterType, Int>,
    what: String,
) {
    require(factors.keys == CounterType.entries.toSet()) { "Every counter type needs a $what factor" }
    require(factors.values.all { it > 0 }) { "The $what factors must be positive" }
}

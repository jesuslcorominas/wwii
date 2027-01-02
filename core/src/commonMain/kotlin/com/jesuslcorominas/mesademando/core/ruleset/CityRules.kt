package com.jesuslcorominas.mesademando.core.ruleset

import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.nation.Side

/** When an enemy city counts as taken: the [RuleBlock.CITY_CAPTURE] block. */
enum class CityCaptureRule {
    /** An enemy land counter is in it, or it is completely surrounded (by land, if it is on the coast). */
    OCCUPIED_OR_ENCIRCLED,

    /** An enemy land counter is in it at the end of the turn. */
    OCCUPIED_AT_END_OF_TURN,
}

/**
 * Extra ways of winning by holding cities: the [RuleBlock.CITY_VICTORY] block. Empty: none. Not a data class
 * so that it keeps its own copy of [conditions] (see ADR 0027); equality and [copy] work as in one.
 */
class CityVictoryRules(
    conditions: List<CityVictoryCondition>,
) {
    val conditions: List<CityVictoryCondition> = conditions.toList()

    fun copy(conditions: List<CityVictoryCondition> = this.conditions): CityVictoryRules = CityVictoryRules(conditions)

    override fun equals(other: Any?): Boolean = other is CityVictoryRules && conditions == other.conditions

    override fun hashCode(): Int = conditions.hashCode()

    override fun toString(): String = "CityVictoryRules(conditions=$conditions)"
}

/**
 * A victory condition about cities, by stable city id (never by name). The variants are not data classes so
 * that they keep their own copy of [cities] (see ADR 0027); equality and `copy` work as in one.
 */
sealed interface CityVictoryCondition {
    val cities: List<CityId>

    /** A side that controls every one of [cities] at the end of any turn wins. */
    class HoldAll(
        cities: List<CityId>,
    ) : CityVictoryCondition {
        override val cities: List<CityId> = cities.toList()

        init {
            requireCities(this.cities)
        }

        fun copy(cities: List<CityId> = this.cities): HoldAll = HoldAll(cities)

        override fun equals(other: Any?): Boolean = other is HoldAll && cities == other.cities

        override fun hashCode(): Int = cities.hashCode()

        override fun toString(): String = "HoldAll(cities=$cities)"
    }

    /**
     * When the campaign ends, a coalition that controls at least [minimum] of [cities] wins. With [sides], only a
     * coalition with one of those sides can meet it (a goal for one side of an uneven game); without them (null),
     * any coalition can.
     */
    class HoldAtLeastAtEnd(
        cities: List<CityId>,
        val minimum: Int,
        sides: Set<Side>? = null,
    ) : CityVictoryCondition {
        override val cities: List<CityId> = cities.toList()

        val sides: Set<Side>? = sides?.toSet()

        init {
            requireCities(this.cities)
            require(minimum in 1..this.cities.size) { "Minimum must be between 1 and the number of cities" }
            if (this.sides != null) {
                require(this.sides.isNotEmpty()) { "The sides of a city condition, when given, must not be empty" }
                require(Side.NEUTRAL !in this.sides) { "A neutral never wins: it cannot be a side of a city condition" }
            }
        }

        /** Whether [coalition] can meet this condition: any coalition without [sides], else one with one of them. */
        fun appliesTo(coalition: Collection<Side>): Boolean = sides == null || coalition.any { it in sides }

        fun copy(
            cities: List<CityId> = this.cities,
            minimum: Int = this.minimum,
            sides: Set<Side>? = this.sides,
        ): HoldAtLeastAtEnd = HoldAtLeastAtEnd(cities, minimum, sides)

        override fun equals(other: Any?): Boolean =
            other is HoldAtLeastAtEnd && cities == other.cities && minimum == other.minimum && sides == other.sides

        override fun hashCode(): Int = 31 * (31 * cities.hashCode() + minimum) + sides.hashCode()

        override fun toString(): String = "HoldAtLeastAtEnd(cities=$cities, minimum=$minimum, sides=$sides)"
    }
}

private fun requireCities(cities: List<CityId>) {
    require(cities.isNotEmpty()) { "A city condition needs at least one city" }
    require(cities.distinct().size == cities.size) { "Cities must not repeat in a city condition" }
}

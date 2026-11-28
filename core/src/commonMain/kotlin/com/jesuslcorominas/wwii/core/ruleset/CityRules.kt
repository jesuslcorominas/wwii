package com.jesuslcorominas.wwii.core.ruleset

import com.jesuslcorominas.wwii.core.map.CityId

/** When an enemy city counts as taken: the [RuleBlock.CITY_CAPTURE] block. */
enum class CityCaptureRule {
    /** An enemy land counter is in it, or it is completely surrounded (by land, if it is on the coast). */
    OCCUPIED_OR_ENCIRCLED,

    /** An enemy land counter is in it at the end of the turn. */
    OCCUPIED_AT_END_OF_TURN,
}

/** Extra ways of winning by holding cities: the [RuleBlock.CITY_VICTORY] block. Empty: none. */
data class CityVictoryRules(
    val conditions: List<CityVictoryCondition>,
)

/** A victory condition about cities, by stable city id (never by name). */
sealed interface CityVictoryCondition {
    val cities: List<CityId>

    /** A side that controls every one of [cities] at the end of any turn wins. */
    data class HoldAll(
        override val cities: List<CityId>,
    ) : CityVictoryCondition {
        init {
            requireCities(cities)
        }
    }

    /** When the campaign ends, a side that controls at least [minimum] of [cities] wins. */
    data class HoldAtLeastAtEnd(
        override val cities: List<CityId>,
        val minimum: Int,
    ) : CityVictoryCondition {
        init {
            requireCities(cities)
            require(minimum in 1..cities.size) { "Minimum must be between 1 and the number of cities" }
        }
    }
}

private fun requireCities(cities: List<CityId>) {
    require(cities.isNotEmpty()) { "A city condition needs at least one city" }
    require(cities.distinct().size == cities.size) { "Cities must not repeat in a city condition" }
}

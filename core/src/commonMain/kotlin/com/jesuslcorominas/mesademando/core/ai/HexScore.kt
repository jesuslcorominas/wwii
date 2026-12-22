package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.map.HexCoord

/**
 * How good a hex is for a counter of the playing side to stand on, for placing and moving: getting closer
 * to the cities it wants, taking an enemy city, guarding a threatened own city, standing in line with its
 * own counters on the front, and not standing alone against many.
 */
internal class HexScore(
    private val assessment: Assessment,
) {
    private val profile = assessment.profile
    private val side = assessment.side

    fun of(
        type: CounterType,
        hex: HexCoord,
        occupancy: Occupancy,
        self: CounterId?,
    ): Double =
        when (type) {
            CounterType.LAND -> land(hex, occupancy, self)
            CounterType.AIR -> air(hex, occupancy, self)
            CounterType.NAVAL -> naval(hex)
        }

    private fun land(
        hex: HexCoord,
        occupancy: Occupancy,
        self: CounterId?,
    ): Double {
        var score = profile.advanceWeight * ADVANCE * assessment.advanceValue(hex)
        val threat = assessment.threatAt(hex)
        val city = assessment.cityAt(hex)
        if (city != null) {
            val value = assessment.cityValue(city)
            if (!assessment.holds(city)) {
                val owner = assessment.state.ownerOf(city)
                if (owner != null &&
                    assessment.policy.mayAggress(owner)
                ) {
                    score += profile.advanceWeight * CAPTURE * value
                }
            } else if (threat > 0 && !occupancy.friendOn(hex, side, except = self)) {
                score += profile.defenseWeight * DEFEND * value * minOf(threat, MAX_THREAT)
            }
        }
        val friends = occupancy.friendsAround(hex, side, except = self)
        if (threat > 0) score += LINE * minOf(friends, MAX_LINE)
        val exposed = threat - 2 * (friends + 1)
        if (exposed > 0) score -= DANGER * exposed
        if (occupancy.at(hex).any { it != self }) score -= STACKED
        return score
    }

    private fun air(
        hex: HexCoord,
        occupancy: Occupancy,
        self: CounterId?,
    ): Double {
        var score = profile.advanceWeight * assessment.advanceValue(hex)
        val threat = assessment.threatAt(hex)
        val city = assessment.cityAt(hex)
        if (city != null && assessment.holds(city) && threat > 0) {
            score += profile.defenseWeight * AIR_DEFEND * assessment.cityValue(city)
        }
        if (threat > 0) score += LINE * minOf(occupancy.friendsAround(hex, side, except = self), MAX_LINE)
        if (occupancy.at(hex).any { it != self }) score -= STACKED
        return score
    }

    /** A naval counter is worth what the coast next to it is worth to the land counters. */
    private fun naval(hex: HexCoord): Double {
        val map = assessment.context.map
        return hex
            .neighbors()
            .filter { map.hex(it)?.isLand == true }
            .maxOfOrNull { assessment.advanceValue(it) + if (assessment.threatAt(it) > 0) NAVAL_FRONT else 0.0 }
            ?: 0.0
    }

    private companion object {
        const val ADVANCE = 4.0
        const val CAPTURE = 3.0
        const val DEFEND = 0.8
        const val AIR_DEFEND = 1.0
        const val LINE = 0.4
        const val DANGER = 0.6
        const val STACKED = 2.0
        const val NAVAL_FRONT = 0.3
        const val MAX_THREAT = 2
        const val MAX_LINE = 3
    }
}

/** With the chance of the profile, puts one of the next best choices of [ranked] first. */
internal fun <T> AiRandom.blunder(
    ranked: List<T>,
    permille: Int,
): List<T> {
    if (ranked.size < 2 || !chance(permille)) return ranked
    val swap = 1 + nextInt(minOf(BLUNDER_SPREAD, ranked.size - 1))
    val reordered = ranked.toMutableList()
    val chosen = reordered.removeAt(swap)
    reordered.add(0, chosen)
    return reordered
}

private const val BLUNDER_SPREAD = 2

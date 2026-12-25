package com.jesuslcorominas.mesademando.core.victory

import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side

/** What decided a finished game, with the names and figures of its final state ([Victory.explain]). */
sealed interface VictoryDetail {
    /** The losers surrendered: [conquered] are their major nations, in the order of the catalog. */
    data class Surrender(
        val conquered: List<NationId>,
    ) : VictoryDetail

    /** The [defeated] sides have no counter in play nor any to come. */
    data class Annihilation(
        val defeated: List<Side>,
    ) : VictoryDetail

    /** The winners have [counters] in play against the [enemyCounters] of the others. */
    data class ForceRatio(
        val counters: Int,
        val enemyCounters: Int,
    ) : VictoryDetail

    /** The winners hold all of [cities]. */
    data class KeyCities(
        val cities: List<CityId>,
    ) : VictoryDetail

    /** The winners reached a goal of the end of the campaign. */
    data class EndGoal(
        val standing: GoalStanding,
    ) : VictoryDetail

    /** The last turn ended without a winner: how each coalition stood in its goals, empty when there are none. */
    data class CampaignOver(
        val standings: List<GoalStanding>,
    ) : VictoryDetail

    /**
     * More than one coalition met the condition of [reason] at once; when it is a goal of the end of the
     * campaign, [standings] tells how each of them reached its own, and otherwise it is empty.
     */
    data class Simultaneous(
        val reason: VictoryReason,
        val standings: List<GoalStanding> = emptyList(),
    ) : VictoryDetail
}

/** How [coalition] stands in a goal of the end of the campaign: it holds [held] of [total] cities and needs [minimum]. */
data class GoalStanding(
    val coalition: List<Side>,
    val held: Int,
    val total: Int,
    val minimum: Int,
)

package com.jesuslcorominas.mesademando.ui.gameover

import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.victory.GoalStanding
import com.jesuslcorominas.mesademando.core.victory.VictoryDetail
import com.jesuslcorominas.mesademando.ui.components.Phrase
import com.jesuslcorominas.mesademando.ui.components.PhraseText
import com.jesuslcorominas.mesademando.ui.components.cityName
import com.jesuslcorominas.mesademando.ui.game.hud.nationName
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.condition_annihilation
import com.jesuslcorominas.mesademando.ui.resources.condition_end_goal
import com.jesuslcorominas.mesademando.ui.resources.condition_force_ratio
import com.jesuslcorominas.mesademando.ui.resources.condition_key_cities
import com.jesuslcorominas.mesademando.ui.resources.condition_surrender
import com.jesuslcorominas.mesademando.ui.resources.reason_annihilation
import com.jesuslcorominas.mesademando.ui.resources.reason_annihilation_lost
import com.jesuslcorominas.mesademando.ui.resources.reason_campaign_over
import com.jesuslcorominas.mesademando.ui.resources.reason_end_goal
import com.jesuslcorominas.mesademando.ui.resources.reason_end_goal_lost
import com.jesuslcorominas.mesademando.ui.resources.reason_force_ratio
import com.jesuslcorominas.mesademando.ui.resources.reason_force_ratio_lost
import com.jesuslcorominas.mesademando.ui.resources.reason_key_cities
import com.jesuslcorominas.mesademando.ui.resources.reason_simultaneous
import com.jesuslcorominas.mesademando.ui.resources.reason_standing
import com.jesuslcorominas.mesademando.ui.resources.reason_surrender
import com.jesuslcorominas.mesademando.ui.resources.reason_surrender_lost
import com.jesuslcorominas.mesademando.ui.resources.taken_last_turn
import org.jetbrains.compose.resources.StringResource

/**
 * Why the game ended as it did, in sentences with its names and figures: what decided it and, if any, the
 * cities taken in the last turn. Told from the winners, or from the person at the device when they lost.
 */
internal fun gameOverReasons(
    summary: GameOverSummary,
    context: GameContext,
): List<Phrase> {
    val turn = summary.turn
    val lost = summary.youWon == false

    fun told(
        won: StringResource,
        ifLost: StringResource,
    ) = if (lost) ifLost else won

    val decided =
        when (val detail = summary.detail) {
            is VictoryDetail.Surrender ->
                listOf(
                    Phrase(
                        told(Res.string.reason_surrender, Res.string.reason_surrender_lost),
                        names = detail.conquered.map { nationName(context, it) },
                        numbers = listOf(turn),
                    ),
                )
            is VictoryDetail.Annihilation ->
                listOf(
                    Phrase(
                        told(Res.string.reason_annihilation, Res.string.reason_annihilation_lost),
                        numbers = listOf(turn),
                    ),
                )
            is VictoryDetail.ForceRatio ->
                // The counters of whoever the sentence is about go first.
                listOf(
                    if (lost) {
                        Phrase(
                            PhraseText.Counted(Res.plurals.reason_force_ratio_lost, detail.enemyCounters),
                            numbers = listOf(turn, detail.enemyCounters, detail.counters),
                        )
                    } else {
                        Phrase(
                            PhraseText.Counted(Res.plurals.reason_force_ratio, detail.counters),
                            numbers = listOf(turn, detail.counters, detail.enemyCounters),
                        )
                    },
                )
            is VictoryDetail.KeyCities ->
                listOf(
                    Phrase(
                        Res.string.reason_key_cities,
                        of = summary.winners,
                        names = detail.cities.map(context.map::cityName),
                        numbers = listOf(turn),
                    ),
                )
            is VictoryDetail.EndGoal ->
                listOf(
                    Phrase(
                        told(Res.string.reason_end_goal, Res.string.reason_end_goal_lost),
                        numbers = listOf(turn) + figures(detail.standing),
                    ),
                )
            is VictoryDetail.CampaignOver ->
                listOf(Phrase(Res.string.reason_campaign_over, numbers = listOf(turn))) +
                    detail.standings.map(::standing)
            is VictoryDetail.Simultaneous ->
                listOf(
                    Phrase(
                        Res.string.reason_simultaneous,
                        term = conditionName(detail.reason),
                        numbers = listOf(turn),
                    ),
                ) + detail.standings.map(::standing)
            null -> emptyList()
        }
    val taken = summary.takenLastTurn.map(context.map::cityName)
    return if (taken.isEmpty()) decided else decided + Phrase(Res.string.taken_last_turn, names = taken)
}

private fun standing(standing: GoalStanding) =
    Phrase(Res.string.reason_standing, sides = standing.coalition, numbers = figures(standing))

private fun figures(standing: GoalStanding) = listOf(standing.held, standing.total, standing.minimum)

private fun conditionName(reason: VictoryReason): StringResource =
    when (reason) {
        VictoryReason.SURRENDER -> Res.string.condition_surrender
        VictoryReason.ANNIHILATION -> Res.string.condition_annihilation
        VictoryReason.FORCE_RATIO -> Res.string.condition_force_ratio
        VictoryReason.HOLD_ALL_CITIES -> Res.string.condition_key_cities
        VictoryReason.HOLD_CITIES_AT_END -> Res.string.condition_end_goal
    }

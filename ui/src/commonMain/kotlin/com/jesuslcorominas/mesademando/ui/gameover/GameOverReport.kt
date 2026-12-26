package com.jesuslcorominas.mesademando.ui.gameover

import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.setup.TurnPeriod
import com.jesuslcorominas.mesademando.core.victory.Victory
import com.jesuslcorominas.mesademando.core.victory.VictoryGoals
import com.jesuslcorominas.mesademando.ui.components.Phrase
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.ending_collapse_lost_body
import com.jesuslcorominas.mesademando.ui.resources.ending_collapse_lost_headline
import com.jesuslcorominas.mesademando.ui.resources.ending_collapse_won_body
import com.jesuslcorominas.mesademando.ui.resources.ending_collapse_won_headline
import com.jesuslcorominas.mesademando.ui.resources.ending_draw_body
import com.jesuslcorominas.mesademando.ui.resources.ending_draw_headline
import com.jesuslcorominas.mesademando.ui.resources.ending_goals_lost_body
import com.jesuslcorominas.mesademando.ui.resources.ending_goals_lost_headline
import com.jesuslcorominas.mesademando.ui.resources.ending_goals_won_body
import com.jesuslcorominas.mesademando.ui.resources.ending_goals_won_headline
import com.jesuslcorominas.mesademando.ui.resources.ending_surrender_lost_body
import com.jesuslcorominas.mesademando.ui.resources.ending_surrender_lost_headline
import com.jesuslcorominas.mesademando.ui.resources.ending_surrender_won_body
import com.jesuslcorominas.mesademando.ui.resources.ending_surrender_won_headline
import org.jetbrains.compose.resources.StringResource

/** How the end reads for the person at the device; with several people, as a [VICTORY] of the winners. */
internal enum class Outcome { VICTORY, DEFEAT, DRAW }

/** The news of the end: written in the data for this setup, or general ones by the reason of the victory. */
internal sealed interface Story {
    data class Written(
        val texts: EndingTexts,
    ) : Story

    data class General(
        val headline: StringResource,
        val body: StringResource,
    ) : Story
}

/** A side in the table of the details: what it holds and the cities its coalition needed, if there was a goal. */
internal data class SideReport(
    val side: Side,
    val counters: Int,
    val cities: Int,
    val goal: Int?,
)

/**
 * Everything the end of a game tells, worked out from its final state and apart from how it is shown: the news
 * for the screen and the facts for «More information».
 */
internal data class GameOverReport(
    val outcome: Outcome,
    /** Winning sides, empty on a draw. */
    val winners: List<Side>,
    /** Whether the winners have to be named: several people play at the device. */
    val namesWinners: Boolean,
    /** When the last turn took place, or null when the setup has no calendar. */
    val period: TurnPeriod?,
    val story: Story,
    /** The drawing that goes with the [story]. */
    val picture: Picture,
    /** What else the front page tells, at most two sentences and always true of the final state. */
    val briefs: List<Phrase>,
    val turn: Int,
    /** The rule that gave the victory, null on a draw. */
    val rule: VictoryReason?,
    /** How the rule was met, in sentences with its names and figures. */
    val reasons: List<Phrase>,
    val sides: List<SideReport>,
    /** Allied sides that add up their cities for the goal of the table. */
    val sharedGoals: List<List<Side>>,
    val objectiveCities: Int,
    /** The winner that weighed the most and its objective cities, when there are several winners. */
    val heaviestWinner: Pair<Side, Int>?,
) {
    companion object {
        fun of(
            session: GameSession,
            state: GameState,
            takenLastTurn: List<CityId> = emptyList(),
            endings: Endings? = null,
        ): GameOverReport {
            val context = session.context
            val summary = GameOverSummary.of(session, state, takenLastTurn)
            val outcome =
                when {
                    summary.isDraw -> Outcome.DRAW
                    summary.youWon == false -> Outcome.DEFEAT
                    else -> Outcome.VICTORY
                }
            val endGoals = VictoryGoals.of(context).endGoals

            val case =
                endings
                    ?.takeIf { it.setup == context.setup.id && !summary.isDraw }
                    ?.caseOf(state, summary.winners)

            fun goalOf(side: Side) =
                endGoals.firstOrNull { goal -> goal.coalitions?.any { side in it } ?: true }?.minimum
            return GameOverReport(
                outcome = outcome,
                winners = summary.winners,
                namesWinners = !summary.isDraw && summary.youWon == null,
                period =
                    context.setup.calendar
                        ?.takeIf { summary.turn >= 1 }
                        ?.periodOf(summary.turn),
                story = storyOf(outcome, summary, case, endings?.takeIf { it.setup == context.setup.id }?.draw),
                // Without one of its own, the quiet of the armistice: it is true of any end.
                picture = case?.picture ?: Picture.ARMISTICE,
                briefs = newsBriefs(summary, context, state, told = case?.cities.orEmpty()),
                turn = summary.turn,
                rule = summary.victoryReason,
                reasons = gameOverReasons(summary, context),
                sides =
                    summary.shares.map {
                        SideReport(
                            it.side,
                            it.countersInPlay,
                            it.objectiveCities,
                            goalOf(it.side),
                        )
                    },
                sharedGoals =
                    Victory.coalitions(context).filter { sides -> sides.size > 1 && goalOf(sides.first()) != null },
                objectiveCities = summary.objectiveCities,
                heaviestWinner = summary.heaviestWinner?.let { it.side to it.objectiveCities },
            )
        }

        private fun storyOf(
            outcome: Outcome,
            summary: GameOverSummary,
            case: Endings.Case?,
            draw: EndingTexts?,
        ): Story {
            if (outcome == Outcome.DRAW) {
                return draw?.let(Story::Written)
                    ?: Story.General(Res.string.ending_draw_headline, Res.string.ending_draw_body)
            }
            val lost = outcome == Outcome.DEFEAT
            return if (case != null) Story.Written(if (lost) case.lost else case.won) else general(summary, lost)
        }

        private fun general(
            summary: GameOverSummary,
            lost: Boolean,
        ): Story =
            when (summary.victoryReason) {
                VictoryReason.SURRENDER ->
                    if (lost) {
                        Story.General(
                            Res.string.ending_surrender_lost_headline,
                            Res.string.ending_surrender_lost_body,
                        )
                    } else {
                        Story.General(Res.string.ending_surrender_won_headline, Res.string.ending_surrender_won_body)
                    }
                VictoryReason.ANNIHILATION, VictoryReason.FORCE_RATIO ->
                    if (lost) {
                        Story.General(Res.string.ending_collapse_lost_headline, Res.string.ending_collapse_lost_body)
                    } else {
                        Story.General(Res.string.ending_collapse_won_headline, Res.string.ending_collapse_won_body)
                    }
                VictoryReason.HOLD_ALL_CITIES, VictoryReason.HOLD_CITIES_AT_END, null ->
                    if (lost) {
                        Story.General(Res.string.ending_goals_lost_headline, Res.string.ending_goals_lost_body)
                    } else {
                        Story.General(Res.string.ending_goals_won_headline, Res.string.ending_goals_won_body)
                    }
            }
    }
}

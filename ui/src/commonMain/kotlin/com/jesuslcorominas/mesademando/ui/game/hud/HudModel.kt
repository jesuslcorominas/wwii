package com.jesuslcorominas.mesademando.ui.game.hud

import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PhaseId
import com.jesuslcorominas.mesademando.core.game.PhasedTurnSequence
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.AfterLastTurn
import com.jesuslcorominas.mesademando.core.setup.TurnPeriod
import com.jesuslcorominas.mesademando.core.victory.Victory

/** Where a phase of the turn of the active side stands. */
enum class PhaseStatus {
    DONE,
    ACTIVE,
    TO_COME,
}

/** A phase the bar lists, by the id the ruleset gives it. */
data class PhaseStep(
    val phase: PhaseId,
    val status: PhaseStatus,
)

/** Counters in play of a side. */
data class SideCount(
    val side: Side,
    val counters: Int,
)

/**
 * What the top bar of the game shows, worked out from the state with the rules of `core`: the turn, the
 * months it covers, the active side and who plays it, the phases of its turn and the counters of each side.
 */
data class HudModel(
    val turn: Int,
    /** Last turn of the campaign, or null once the game goes on past it. */
    val lastTurn: Int?,
    /** Months the turn covers, from the calendar of the setup; null for the deployment or without calendar. */
    val period: TurnPeriod?,
    val activeSide: Side,
    /** Whether the person at the device plays the active side. */
    val yours: Boolean,
    /** Phases the side plays this turn, without the ones that close themselves. */
    val phases: List<PhaseStep>,
    /** Counters in play of every side of the game, in the order of [sides][of]. */
    val counters: List<SideCount>,
) {
    val isDeployment: Boolean get() = turn == PhasedTurnSequence.DEPLOYMENT_TURN

    companion object {
        fun of(
            context: GameContext,
            state: GameState,
            sides: List<Side>,
            yourSides: Set<Side>,
        ): HudModel {
            val turn = state.turn
            val setup = context.setup
            val pastLast = turn > setup.lastTurn && state.rules.victory.afterLastTurn == AfterLastTurn.KEEP_PLAYING
            val visible =
                context.turnSequence
                    .phasesOf(turn)
                    .filterNot(context.ruleset::closesItself)
            val activeIndex = visible.indexOf(state.phase)
            return HudModel(
                turn = turn,
                lastTurn = if (pastLast) null else setup.lastTurn,
                period = if (turn >= 1) setup.calendar?.periodOf(turn) else null,
                activeSide = state.activeSide,
                yours = state.activeSide in yourSides,
                phases =
                    visible.mapIndexed { index, phase ->
                        val status =
                            when {
                                activeIndex < 0 || index > activeIndex -> PhaseStatus.TO_COME
                                index == activeIndex -> PhaseStatus.ACTIVE
                                else -> PhaseStatus.DONE
                            }
                        PhaseStep(phase, status)
                    },
                counters = sides.map { SideCount(it, Victory.countersInPlay(context, state, listOf(it))) },
            )
        }
    }
}

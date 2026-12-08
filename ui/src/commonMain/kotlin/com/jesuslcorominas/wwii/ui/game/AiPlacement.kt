package com.jesuslcorominas.wwii.ui.game

import com.jesuslcorominas.wwii.core.game.GameAction
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.ui.board.AutoDeployment
import com.jesuslcorominas.wwii.ui.board.play.PlacementPhase
import com.jesuslcorominas.wwii.ui.board.play.PlayLog

/**
 * Hook for the sides the person does not play while counters are placed: what the game screen plays for them,
 * on its own, when their phase comes. For now it only covers the initial deployment, with [AutoDeployment].
 * The reinforcements and the rest of the turns of the AI belong to the AI turns on the game screen, which
 * replace this hook.
 */
object AiPlacement {
    /**
     * The actions that place the initial deployment of the active side of [log] and close it, if that side is
     * not one of [humanSides]; empty otherwise, and in any other phase.
     */
    fun actions(
        log: PlayLog,
        humanSides: Set<Side>,
    ): List<GameAction> {
        val state = log.state
        if (state.activeSide in humanSides) return emptyList()
        if (PlacementPhase.of(log.context, state) != PlacementPhase.DEPLOYMENT) return emptyList()
        return AutoDeployment.placeActive(log.context, state) + GameAction.EndPhase(state.activeSide)
    }
}

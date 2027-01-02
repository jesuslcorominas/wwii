package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.combat.CombatRejection
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.reinforcement.ReinforcementRejection

/**
 * A simple rule-of-thumb player for any side and any rules. Each phase it looks at the board once
 * ([Assessment]) and then plays it: placing ([PlacementPlanner]), moving ([MovementPlanner]) or fighting
 * ([CombatPlanner]). How it weighs things is its [profile]; how much work it does per phase, the profile's
 * budget. It reads only the state and the data: no nation, city, side or ruleset is named in its code.
 *
 * It knows the phases of [StandardRuleset]; in any other phase it just closes it.
 */
class HeuristicAi(
    val profile: AiProfile = AiProfiles.default,
) : AiPlayer {
    override fun playPhase(
        context: GameContext,
        state: GameState,
    ): AiPhase {
        val runner = PhaseRunner(context, state, profile.budget.maxActionsPerPhase)
        if (state.isOver) return runner.result()
        val random = AiRandom.forPhase(state)
        val assessment by lazy { Assessment(context, state, state.activeSide, profile) }
        when (state.phase) {
            StandardRuleset.DEPLOYMENT -> PlacementPlanner(assessment, random).deploy(runner)
            StandardRuleset.REINFORCEMENTS -> PlacementPlanner(assessment, random).reinforce(runner)
            StandardRuleset.MOVEMENT -> MovementPlanner(assessment, random).play(runner)
            StandardRuleset.COMBAT -> CombatPlanner(assessment, random).play(runner)
            else -> Unit
        }
        close(runner, random) { assessment }
        return runner.result()
    }

    /**
     * Closes the phase. When the engine refuses because something is still owed (counters to deploy, attacks a
     * zone of control obliges), does it and tries again, a bounded number of times. It goes on drawing from
     * the phase's [random], so these draws do not repeat those made while playing the phase.
     */
    private fun close(
        runner: PhaseRunner,
        random: AiRandom,
        assessment: () -> Assessment,
    ) {
        repeat(CLOSE_ATTEMPTS) {
            val closed = runner.endPhase()
            if (closed !is ActionResult.Rejected) return
            when (closed.reason) {
                is ReinforcementRejection.DeploymentNotFinished ->
                    PlacementPlanner(
                        assessment(),
                        random,
                    ).deployAnywhere(runner)
                is CombatRejection.UnfulfilledObligation ->
                    CombatPlanner(
                        assessment(),
                        random,
                    ).fulfilObligations(runner)
                else -> return
            }
        }
    }

    private companion object {
        const val CLOSE_ATTEMPTS = 3
    }
}

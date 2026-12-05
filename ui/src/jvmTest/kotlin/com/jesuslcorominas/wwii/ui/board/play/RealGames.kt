package com.jesuslcorominas.wwii.ui.board.play

import com.jesuslcorominas.wwii.core.game.ActionResult
import com.jesuslcorominas.wwii.core.game.GameAction
import com.jesuslcorominas.wwii.core.game.GameContext
import com.jesuslcorominas.wwii.core.game.GameEngine
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.core.game.StandardRuleset
import com.jesuslcorominas.wwii.ui.board.BoardData
import com.jesuslcorominas.wwii.ui.board.RealData
import com.jesuslcorominas.wwii.ui.board.SampleCampaign
import com.jesuslcorominas.wwii.ui.board.SampleDeployment
import kotlinx.coroutines.runBlocking

/** Real games of Europe 1939 with both presets, at the movement phase of the first side of turn 1. */
object RealGames {
    const val CLASSIC = "europe-1939-classic"
    const val ADVANCED = "europe-1939-advanced"

    private val contexts = HashMap<String, GameContext>()

    fun context(ruleset: String): GameContext =
        contexts.getOrPut(ruleset) {
            runBlocking { BoardData.load(SampleCampaign.ids.copy(ruleset = ruleset)) { RealData.read(it) } }.context
        }

    /** The game started with [seed] and deployed, played up to the movement phase of the first side. */
    fun atMovement(
        ruleset: String,
        seed: Long = SampleCampaign.SEED,
    ): Pair<GameContext, GameState> {
        val context = context(ruleset)
        var state = SampleDeployment.start(context, seed)
        val engine = GameEngine(context)
        while (state.phase != StandardRuleset.MOVEMENT) {
            val result = engine.apply(state, GameAction.EndPhase(state.activeSide))
            state = (result as ActionResult.Applied).state
        }
        return context to state
    }
}

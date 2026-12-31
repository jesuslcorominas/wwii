package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.ai.AiProfiles
import com.jesuslcorominas.mesademando.core.ai.AiTurn
import com.jesuslcorominas.mesademando.core.ai.HeuristicAi
import com.jesuslcorominas.mesademando.core.game.GameAction

/** Real games played by the AI for every side, to have a long history. */
object AiGames {
    private val actions = HashMap<Int, List<GameAction>>()

    /**
     * The game of [RealGames.atMovement] played by the AI for every side until turn [turns] ends or the game is
     * over, with the names of [language]. The AI plays it once: the names do not change what it plays.
     */
    fun played(
        turns: Int,
        language: String = "",
    ): PlayLog {
        val (context, start) = RealGames.atMovement(RealGames.CLASSIC, language = language)
        val played =
            actions.getOrPut(turns) {
                val player = HeuristicAi(AiProfiles.NORMAL)
                val all = ArrayList<GameAction>()
                var state = start
                while (!state.isOver && state.turn <= turns) {
                    val turn = AiTurn.playTurn(player, context, state)
                    if (turn.actions.isEmpty()) break
                    all += turn.actions
                    state = turn.state
                }
                all
            }
        return PlayLog.of(context, start, played)
    }
}

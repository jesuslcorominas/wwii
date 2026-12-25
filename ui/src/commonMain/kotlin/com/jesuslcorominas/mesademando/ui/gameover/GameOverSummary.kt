package com.jesuslcorominas.mesademando.ui.gameover

import com.jesuslcorominas.mesademando.core.game.DrawReason
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.victory.SideShare
import com.jesuslcorominas.mesademando.core.victory.Victory
import com.jesuslcorominas.mesademando.core.victory.VictoryDetail
import com.jesuslcorominas.mesademando.ui.newgame.GameSession

/** What the end of game screen shows, worked out from the final state with the rules of `core`. */
data class GameOverSummary(
    val turn: Int,
    /** Winning sides, empty on a draw. */
    val winners: List<Side>,
    val victoryReason: VictoryReason?,
    val drawReason: DrawReason?,
    /** Objective cities and counters in play of every side of the game, in the order of the catalog. */
    val shares: List<SideShare>,
    /** How many cities count as objectives. */
    val objectiveCities: Int,
    /** The winner with more objective cities (then more counters), when there are several winners. */
    val heaviestWinner: SideShare?,
    /** Whether the person at the device won: null on a draw and in a hotseat game, where several people play. */
    val youWon: Boolean?,
    /** What decided the game, with its names and figures; null when the state does not bear the result out. */
    val detail: VictoryDetail?,
    /** Cities the winners took in the last turn and still hold. */
    val takenLastTurn: List<CityId>,
) {
    val isDraw: Boolean get() = winners.isEmpty()

    companion object {
        fun of(
            session: GameSession,
            state: GameState,
            takenLastTurn: List<CityId> = emptyList(),
        ): GameOverSummary {
            val result = checkNotNull(state.result) { "The game has not ended" }
            val shares = Victory.breakdown(session.context, state, session.sides)
            val winners = (result as? GameResult.Won)?.sides.orEmpty()
            val winnerShares = shares.filter { it.side in winners }
            return GameOverSummary(
                turn = result.turn,
                winners = winners,
                victoryReason = (result as? GameResult.Won)?.reason,
                drawReason = (result as? GameResult.Drawn)?.reason,
                shares = shares,
                objectiveCities = Victory.objectiveCities(session.context, state).size,
                heaviestWinner =
                    winnerShares
                        .takeIf { it.size > 1 }
                        ?.maxWithOrNull(compareBy<SideShare> { it.objectiveCities }.thenBy { it.countersInPlay }),
                youWon =
                    if (winners.isEmpty() || session.isHotseat) null else winners.any { it in session.yourSides },
                detail = Victory.explain(session.context, state),
                takenLastTurn = takenLastTurn,
            )
        }
    }
}

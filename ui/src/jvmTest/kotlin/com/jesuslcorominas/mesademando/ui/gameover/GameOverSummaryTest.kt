package com.jesuslcorominas.mesademando.ui.gameover

import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.DrawReason
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.victory.Victory
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.newgame.Seat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GameOverSummaryTest {
    private val session: GameSession by lazy {
        NewGameModel.initial(GameLibrary.of(TestData.documents())).start(seed = 11)
    }

    /**
     * The first side (yours by default) loses every counter, present and to come, while the others have deployed
     * theirs in their territory; then the rules of `core` judge the turn.
     */
    private fun annihilatedState(): GameState {
        val loser = session.sides.first()
        val state = session.initialState
        val map = session.context.map
        val counters =
            state.counters.mapValues { (id, location) ->
                val nation = session.context.counter(id)!!.nation
                when {
                    state.sideOf(nation) == loser -> CounterLocation.Eliminated
                    location is CounterLocation.PendingDeployment ->
                        CounterLocation.OnMap(map.hexesOf(location.territory).first())
                    else -> location
                }
            }
        return Victory.endOfTurn(session.context, state.copy(counters = counters)).state
    }

    @Test
    fun victoryShowsWinnersReasonAndBreakdown() {
        val state = annihilatedState()
        val result = assertNotNull(state.result) as GameResult.Won
        val summary = GameOverSummary.of(session, state)

        assertEquals(result.sides, summary.winners)
        assertEquals(VictoryReason.ANNIHILATION, summary.victoryReason)
        assertNull(summary.drawReason)
        assertFalse(summary.isDraw)
        assertEquals(state.turn, summary.turn)
        assertEquals(false, summary.youWon)
        assertEquals(session.sides, summary.shares.map { it.side })
        assertEquals(Victory.breakdown(session.context, state, session.sides), summary.shares)
        assertEquals(0, summary.shares.first().countersInPlay)
        assertEquals(Victory.objectiveCities(session.context, state).size, summary.objectiveCities)
        if (result.sides.size > 1) {
            val heaviest = assertNotNull(summary.heaviestWinner)
            assertTrue(heaviest.side in result.sides)
            assertTrue(
                summary.shares.filter { it.side in result.sides }.all {
                    it.objectiveCities <=
                        heaviest.objectiveCities
                },
            )
        }
    }

    @Test
    fun aHotseatVictoryNamesTheWinnersWithoutSayingWhoWon() {
        val library = GameLibrary.of(TestData.documents())
        val hotseat =
            NewGameModel
                .initial(library)
                .selectSeat(library.setups.first().sides[1], Seat.Player(2))
                .start(seed = 11)
        val state = annihilatedState()
        val result = assertNotNull(state.result) as GameResult.Won
        val summary = GameOverSummary.of(hotseat, state)

        assertEquals(result.sides, summary.winners)
        assertFalse(summary.isDraw)
        assertNull(summary.youWon)
    }

    @Test
    fun drawHasNoWinners() {
        val state = session.initialState.copy(result = GameResult.Drawn(18, DrawReason.CAMPAIGN_OVER))
        val summary = GameOverSummary.of(session, state)
        assertTrue(summary.isDraw)
        assertEquals(DrawReason.CAMPAIGN_OVER, summary.drawReason)
        assertNull(summary.youWon)
        assertNull(summary.heaviestWinner)
        assertEquals(18, summary.turn)
    }

    @Test
    fun aGameInProgressHasNoSummary() {
        assertFailsWith<IllegalStateException> { GameOverSummary.of(session, session.initialState) }
    }
}

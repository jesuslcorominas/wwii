package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.game.TestGames.AA_L1
import com.jesuslcorominas.mesademando.core.game.TestGames.ACTIONS
import com.jesuslcorominas.mesademando.core.game.TestGames.BB_WEST
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ReplayTest {
    private val engine = TestGames.engine()

    private fun finalState(seed: Long): GameState =
        assertIs<ReplayResult.Completed>(engine.replay(engine.start(seed), ACTIONS)).state

    @Test
    fun sameSeedAndActionsGiveAnIdenticalState() {
        assertEquals(finalState(2026), finalState(2026))
    }

    @Test
    fun replayEndsWhereTheActionsLeaveTheGame() {
        val state = finalState(2026)

        assertEquals(TurnPosition(1, Side.WESTERN_ALLIES, TestRuleset.MOVEMENT), state.position)
        val attacker = state.locationOf(TestGames.AA_L2)
        val defender = state.locationOf(TestGames.BB_L1)
        val oneLost =
            (attacker == CounterLocation.Eliminated && defender == CounterLocation.OnMap(BB_WEST)) ||
                (attacker == CounterLocation.OnMap(TestGames.AA_EAST) && defender == CounterLocation.Eliminated)
        assertTrue(oneLost, "attacker $attacker, defender $defender")
    }

    @Test
    fun theSeedDecidesTheDice() {
        val outcomes = (1L..40L).map { finalState(it).counters }.toSet()

        assertTrue(outcomes.size > 1, "every seed gave the same combat result")
    }

    @Test
    fun replayStopsAtTheFirstRejectedAction() {
        val start = engine.start(1)
        val actions =
            ACTIONS.take(3) + GameAction.DeclareCombat(Side.AXIS, listOf(BB_WEST), listOf(AA_L1)) + ACTIONS.drop(3)

        val failed = assertIs<ReplayResult.Failed>(engine.replay(start, actions))

        assertEquals(3, failed.index)
        assertEquals(TestRejection("not in combat"), failed.reason)
        assertEquals(assertIs<ReplayResult.Completed>(engine.replay(start, ACTIONS.take(3))).state, failed.state)
    }

    @Test
    fun savedGamesReplayToo() {
        val start = engine.start(99)

        assertEquals(engine.replay(start, ACTIONS), engine.replay(SavedGame(start, ACTIONS)))
    }
}

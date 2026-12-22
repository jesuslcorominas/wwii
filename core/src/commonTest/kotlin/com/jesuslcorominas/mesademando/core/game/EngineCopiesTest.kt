package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.TestGames.AA_EAST
import com.jesuslcorominas.mesademando.core.game.TestGames.AA_L2
import com.jesuslcorominas.mesademando.core.game.TestGames.AA_SOUTH
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * The engine works on its own copy of the collections of the state and the action it receives: a caller that
 * changes its list or map after `apply` does not change the result.
 */
class EngineCopiesTest {
    /** Reports the path of every move as it got it, to see whether the event shares the caller's list. */
    private data class PathSeen(
        val path: List<HexCoord>,
    ) : GameEvent

    private val recording =
        object : Ruleset by TestRuleset {
            override fun resolve(
                context: GameContext,
                state: GameState,
                action: GameAction,
                dice: Dice,
            ): ActionResult {
                val result = TestRuleset.resolve(context, state, action, dice)
                if (action !is GameAction.MoveCounter || result !is ActionResult.Applied) return result
                return result.copy(events = result.events + PathSeen(action.path))
            }
        }

    private val engine = TestGames.engine(recording)
    private val turnOne = (engine.replay(engine.start(7), TestGames.ACTIONS.take(7)) as ReplayResult.Completed).state

    @Test
    fun changingTheCallersMapAfterwardsDoesNotChangeTheResult() {
        val counters = turnOne.counters.toMutableMap()
        val turnOrder = turnOne.turnOrder.toMutableList()
        val state = turnOne.copy(counters = counters, turnOrder = turnOrder)

        val result = assertIs<ActionResult.Applied>(engine.apply(state, GameAction.EndPhase(Side.AXIS)))
        val before = result.state.copy()
        counters[AA_L2] = CounterLocation.Eliminated
        counters.remove(CounterId("AA-L01"))
        turnOrder.reverse()

        assertEquals(turnOne.counters, result.state.counters)
        assertEquals(turnOne.turnOrder, result.state.turnOrder)
        assertEquals(before, result.state)
    }

    @Test
    fun changingTheCallersActionAfterwardsDoesNotChangeTheResult() {
        val path = mutableListOf(AA_SOUTH, AA_EAST)
        val move = GameAction.MoveCounter(Side.AXIS, AA_L2, path)

        val result = assertIs<ActionResult.Applied>(engine.apply(turnOne, move))
        path.clear()

        assertEquals(PathSeen(listOf(AA_SOUTH, AA_EAST)), result.events.filterIsInstance<PathSeen>().single())
    }
}

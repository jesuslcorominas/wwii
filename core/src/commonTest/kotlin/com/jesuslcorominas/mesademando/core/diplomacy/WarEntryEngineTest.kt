package com.jesuslcorominas.mesademando.core.diplomacy

import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyWorld.SU
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyWorld.US
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.EngineEvent
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.ReplayResult
import com.jesuslcorominas.mesademando.core.game.startPlaced
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The delayed entries through the engine: closing the last phase of a turn brings in the nations due. */
class WarEntryEngineTest {
    private val engine = DiplomacyWorld.engine()

    /** Ends phases from [state] until turn [turn] starts; returns the state, every event and every action. */
    private fun playUntil(
        engine: GameEngine,
        state: GameState,
        turn: Int,
    ): Triple<GameState, List<GameEvent>, List<GameAction>> {
        var current = state
        val events = mutableListOf<GameEvent>()
        val actions = mutableListOf<GameAction>()
        while (current.turn < turn) {
            val action = GameAction.EndPhase(current.activeSide)
            val result = assertIs<ActionResult.Applied>(engine.apply(current, action))
            current = result.state
            events += result.events
            actions += action
        }
        return Triple(current, events, actions)
    }

    private fun entries(events: List<GameEvent>) = events.filterIsInstance<DiplomacyEvent.NationEnteredWar>()

    @Test
    fun theUssrEntersWhenItsTurnStarts() {
        val (turn2, before, _) = playUntil(engine, engine.startPlaced(seed = 1), 2)
        val (turn3, events, _) = playUntil(engine, turn2, 3)

        assertFalse(turn2.isAtWar(SU))
        assertEquals(emptyList(), entries(before))
        assertTrue(turn3.isAtWar(SU))
        assertEquals(
            listOf(DiplomacyEvent.NationEnteredWar(SU, Side.USSR, WarEntryCause.Scheduled(3))),
            entries(events),
        )
    }

    @Test
    fun theEntryComesBeforeThePhaseChangeThatStartsTheTurn() {
        val (turn2, _, _) = playUntil(engine, engine.startPlaced(seed = 1), 2)
        val (_, events, _) = playUntil(engine, turn2, 3)

        val entry = events.indexOfFirst { it is DiplomacyEvent.NationEnteredWar }
        val started = events.indexOfLast { it is EngineEvent.PhaseStarted }
        assertTrue(entry in 0 until started)
        assertEquals(3, (events[started] as EngineEvent.PhaseStarted).position.turn)
    }

    @Test
    fun theUnitedStatesEntersWhenItsTurnStarts() {
        val (turn3, _, _) = playUntil(engine, engine.startPlaced(seed = 1), 3)
        val (turn4, events, _) = playUntil(engine, turn3, 4)

        assertFalse(turn3.isAtWar(US))
        assertTrue(turn4.isAtWar(US))
        assertEquals(
            listOf(DiplomacyEvent.NationEnteredWar(US, Side.WESTERN_ALLIES, WarEntryCause.Scheduled(4))),
            entries(events),
        )
    }

    @Test
    fun phasesInsideATurnBringNobodyIn() {
        val (turn3, _, _) = playUntil(engine, engine.startPlaced(seed = 1), 3)

        val result = assertIs<ActionResult.Applied>(engine.apply(turn3, GameAction.EndPhase(turn3.activeSide)))

        assertEquals(3, result.state.turn)
        assertEquals(emptyList(), entries(result.events))
    }

    @Test
    fun theLastPhaseOfTheCampaignBringsNobodyIn() {
        val (lastTurn, _, _) = playUntil(engine, engine.startPlaced(seed = 1), 6)
        var state = lastTurn
        while (true) {
            val result = engine.apply(state, GameAction.EndPhase(state.activeSide))
            if (result !is ActionResult.Applied) break
            assertEquals(emptyList(), entries(result.events))
            state = result.state
        }

        assertEquals(6, state.turn)
        assertIs<ActionResult.Rejected>(engine.apply(state, GameAction.EndPhase(state.activeSide)))
    }

    @Test
    fun aReplayGivesTheSameEntries() {
        val start = engine.startPlaced(seed = 1)
        val (end, _, actions) = playUntil(engine, start, 5)

        val replayed = assertIs<ReplayResult.Completed>(engine.replay(start, actions))

        assertEquals(end, replayed.state)
        assertTrue(replayed.state.isAtWar(SU) && replayed.state.isAtWar(US))
    }
}

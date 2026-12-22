package com.jesuslcorominas.wwii.core.conquest

import com.jesuslcorominas.wwii.core.conquest.ConquestWorld.AA
import com.jesuslcorominas.wwii.core.conquest.ConquestWorld.BB
import com.jesuslcorominas.wwii.core.conquest.ConquestWorld.BRAVO_A
import com.jesuslcorominas.wwii.core.conquest.ConquestWorld.context
import com.jesuslcorominas.wwii.core.conquest.ConquestWorld.hexOf
import com.jesuslcorominas.wwii.core.conquest.ConquestWorld.land
import com.jesuslcorominas.wwii.core.conquest.ConquestWorld.state
import com.jesuslcorominas.wwii.core.game.ActionResult
import com.jesuslcorominas.wwii.core.game.EngineEvent
import com.jesuslcorominas.wwii.core.game.GameAction
import com.jesuslcorominas.wwii.core.game.GameEngine
import com.jesuslcorominas.wwii.core.game.ReplayResult
import com.jesuslcorominas.wwii.core.game.SavedGame
import com.jesuslcorominas.wwii.core.game.StandardRuleset
import com.jesuslcorominas.wwii.core.game.json.GameJson
import com.jesuslcorominas.wwii.core.movement.MovementLog
import com.jesuslcorominas.wwii.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Conquest through the engine: the end phase of a side, its events, JSON and replay. */
class ConquestEngineTest {
    private val context = context()
    private val engine = GameEngine(context)

    @Test
    fun closingTheEndPhaseTakesTheCityBeforeThePhaseEnds() {
        val state = state(context, mapOf(land(AA, 1) to hexOf(BRAVO_A)))

        val result = assertIs<ActionResult.Applied>(engine.apply(state, GameAction.EndPhase(Side.AXIS)))

        assertEquals(AA, result.state.ownerOf(BRAVO_A))
        assertEquals(ConquestEvent.CityCaptured(BRAVO_A, BB, AA), result.events.first())
        assertIs<EngineEvent.PhaseEnded>(result.events[1])
    }

    @Test
    fun theConquestRunsBeforeTheMovementLogIsEmptied() {
        val moved = state(context, mapOf(land(AA, 1) to hexOf(BRAVO_A)))
        val state = moved.copy(movement = MovementLog(moved = setOf(land(AA, 1))))

        val result = assertIs<ActionResult.Applied>(engine.apply(state, GameAction.EndPhase(Side.AXIS)))

        assertEquals(AA, result.state.ownerOf(BRAVO_A))
        assertTrue(result.state.movement.isEmpty)
    }

    @Test
    fun theConquestComesBeforeTheNewTurn() {
        // The last side of the turn closes it: its conquest events come before the next turn starts. Red takes
        // back a Bravo city; Alfa keeps a counter and its own city, so nobody wins yet.
        val state =
            state(
                context,
                mapOf(land(ConquestWorld.RR, 1) to hexOf(BRAVO_A), land(AA, 1) to hexOf(ConquestWorld.ALFA)),
                side = Side.USSR,
                owners = mapOf(BRAVO_A to AA),
            )

        val result = assertIs<ActionResult.Applied>(engine.apply(state, GameAction.EndPhase(Side.USSR)))

        val captured = result.events.indexOfFirst { it is ConquestEvent.CityCaptured }
        val turn = result.events.indexOfFirst { it is EngineEvent.TurnStarted }
        assertTrue(captured in 0 until turn, "${result.events}")
        assertEquals(ConquestEvent.CityCaptured(BRAVO_A, AA, BB), result.events[captured])
        assertEquals(2, result.state.turn)
    }

    @Test
    fun otherPhasesDoNotTakeCities() {
        val state =
            state(context, mapOf(land(AA, 1) to hexOf(BRAVO_A))).let {
                it.copy(position = it.position.copy(phase = StandardRuleset.COMBAT))
            }

        val result = assertIs<ActionResult.Applied>(engine.apply(state, GameAction.EndPhase(Side.AXIS)))

        assertEquals(BB, result.state.ownerOf(BRAVO_A))
        assertTrue(result.events.none { it is ConquestEvent })
    }

    @Test
    fun aConquestSurvivesJsonAndReplay() {
        val initial = state(context, mapOf(land(AA, 1) to hexOf(BRAVO_A), land(BB, 1) to hexOf(ConquestWorld.BRAVO_C)))
        val owners = initial.copy(cityOwners = initial.cityOwners + (ConquestWorld.BRAVO_B to AA))
        val game = SavedGame(owners, listOf(GameAction.EndPhase(Side.AXIS)))

        val decoded = GameJson.decodeSavedGame(GameJson.encodeSavedGame(game))
        val replayed = assertIs<ReplayResult.Completed>(engine.replay(decoded))
        val direct = assertIs<ActionResult.Applied>(engine.apply(owners, GameAction.EndPhase(Side.AXIS)))

        assertEquals(direct.state, replayed.state)
        assertEquals(direct.state, GameJson.decodeState(GameJson.encodeState(direct.state)))
        assertEquals(AA, replayed.state.ownerOf(BRAVO_A))
    }
}

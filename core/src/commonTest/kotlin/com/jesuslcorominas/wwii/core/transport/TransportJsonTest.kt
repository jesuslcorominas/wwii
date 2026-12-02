package com.jesuslcorominas.wwii.core.transport

import com.jesuslcorominas.wwii.core.game.ActionResult
import com.jesuslcorominas.wwii.core.game.CounterLocation
import com.jesuslcorominas.wwii.core.game.GameAction
import com.jesuslcorominas.wwii.core.game.GameEngine
import com.jesuslcorominas.wwii.core.game.ReplayResult
import com.jesuslcorominas.wwii.core.game.SavedGame
import com.jesuslcorominas.wwii.core.game.json.GameJson
import com.jesuslcorominas.wwii.core.map.HexCoord
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.transport.TransportWorld.AA
import com.jesuslcorominas.wwii.core.transport.TransportWorld.NORTH_SHORE
import com.jesuslcorominas.wwii.core.transport.TransportWorld.SOUTH_SHORE
import com.jesuslcorominas.wwii.core.transport.TransportWorld.STRAIT
import com.jesuslcorominas.wwii.core.transport.TransportWorld.counter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TransportJsonTest {
    private val aaLand1 = counter(AA, 'L', 1)
    private val aaLand2 = counter(AA, 'L', 2)
    private val aaShip1 = counter(AA, 'N', 1)
    private val aaShip2 = counter(AA, 'N', 2)

    private val actions =
        listOf(
            GameAction.Embark(Side.AXIS, aaLand1, aaShip1, listOf(HexCoord(3, 1), HexCoord(4, 1))),
            GameAction.MoveCounter(Side.AXIS, aaShip1, listOf(HexCoord(5, 2), HexCoord(5, 3), HexCoord(6, 3))),
            GameAction.Disembark(Side.AXIS, aaLand1, HexCoord(6, 2)),
        )

    @Test
    fun aStateWithCargoAndATransportLogSurvivesTheJson() {
        val context = TransportWorld.context(TransportWorld.advanced)
        val placed =
            mapOf(
                aaLand1 to HexCoord(4, 1),
                aaLand2 to NORTH_SHORE,
                aaShip1 to HexCoord(5, 1),
                aaShip2 to STRAIT,
            )
        val engine = GameEngine(context)
        var state = TransportWorld.state(context, placed)
        state =
            assertIs<ActionResult.Applied>(engine.apply(state, GameAction.Embark(Side.AXIS, aaLand1, aaShip1))).state
        val crossing = GameAction.MoveCounter(Side.AXIS, aaLand2, listOf(SOUTH_SHORE))
        state = assertIs<ActionResult.Applied>(engine.apply(state, crossing)).state
        assertTrue(state.transport.spent.isNotEmpty() && state.transport.bridgeCrossings.isNotEmpty())

        val text = GameJson.encodeState(state)

        assertTrue("\"formatVersion\":8" in text)
        assertEquals(state, GameJson.decodeState(text))
    }

    @Test
    fun aSavedGameWithTransportReplaysToTheSameState() {
        val context = TransportWorld.context()
        val initial = TransportWorld.state(context, mapOf(aaLand1 to HexCoord(2, 1), aaShip1 to HexCoord(5, 1)))
        val game = SavedGame(initial, actions)

        val decoded = GameJson.decodeSavedGame(GameJson.encodeSavedGame(game))
        assertEquals(game, decoded)

        val direct = assertIs<ReplayResult.Completed>(GameEngine(context).replay(game)).state
        val replayed = assertIs<ReplayResult.Completed>(GameEngine(context).replay(decoded)).state
        assertEquals(direct, replayed)
        assertEquals(CounterLocation.OnMap(HexCoord(6, 2)), replayed.locationOf(aaLand1))
    }
}

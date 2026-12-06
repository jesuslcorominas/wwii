package com.jesuslcorominas.wwii.core.transport

import com.jesuslcorominas.wwii.core.catalog.CounterId
import com.jesuslcorominas.wwii.core.game.ActionResult
import com.jesuslcorominas.wwii.core.game.CounterLocation
import com.jesuslcorominas.wwii.core.game.GameAction
import com.jesuslcorominas.wwii.core.game.GameEngine
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.core.map.HexCoord
import com.jesuslcorominas.wwii.core.movement.Movement
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.transport.TransportWorld.AA
import com.jesuslcorominas.wwii.core.transport.TransportWorld.counter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TransportReachTest {
    private val aaLand1 = counter(AA, 'L', 1)
    private val aaPlane1 = counter(AA, 'A', 1)
    private val aaShip1 = counter(AA, 'N', 1)
    private val context = TransportWorld.context()
    private val engine = GameEngine(context)

    private fun hex(
        q: Int,
        r: Int,
    ) = HexCoord(q, r)

    private fun state(
        placed: Map<CounterId, HexCoord>,
        aboard: Map<CounterId, CounterId> = emptyMap(),
    ): GameState {
        var state = TransportWorld.state(context, placed)
        aboard.forEach { (cargo, carrier) -> state = state.withCounter(cargo, CounterLocation.Aboard(carrier)) }
        return state
    }

    private fun moveTo(
        state: GameState,
        counter: CounterId,
        path: List<HexCoord>,
    ) = engine.apply(state, GameAction.MoveCounter(Side.AXIS, counter, path))

    @Test
    fun anEmptyPlaneReachesWhatTheMovementRulesSay() {
        val state = state(mapOf(aaPlane1 to hex(0, 0)))

        val reach = assertNotNull(Transport.reachable(context, state, aaPlane1))

        assertEquals(Movement.reachable(context, state, aaPlane1)?.destinations, reach.destinations)
    }

    @Test
    fun aLoadedPlaneOnlyReachesAirportsItsSideControlsAndTheEngineAcceptsEveryOne() {
        val state = state(mapOf(aaPlane1 to hex(0, 0)), aboard = mapOf(aaLand1 to aaPlane1))

        val all = assertNotNull(Movement.reachable(context, state, aaPlane1))
        val reach = assertNotNull(Transport.reachable(context, state, aaPlane1))

        assertEquals(setOf(hex(2, 0)), reach.destinations.keys, "the only other Alfa airport within reach")
        assertTrue(all.destinations.size > reach.destinations.size)
        for (hex in all.destinations.keys) {
            val path = assertNotNull(all.pathTo(hex))
            val result = moveTo(state, aaPlane1, path)
            assertEquals(hex in reach, result is ActionResult.Applied, "$hex: $result")
        }
        assertEquals(all.pathTo(hex(2, 0)), reach.pathTo(hex(2, 0)))
        assertNull(reach.pathTo(hex(1, 0)))
    }

    @Test
    fun aLoadedShipReachesWhatTheMovementRulesSay() {
        val state = state(mapOf(aaShip1 to hex(5, 1)), aboard = mapOf(aaLand1 to aaShip1))

        val reach = assertNotNull(Transport.reachable(context, state, aaShip1))

        assertEquals(Movement.reachable(context, state, aaShip1)?.destinations, reach.destinations)
        reach.destinations.keys.forEach { assertIs<ActionResult.Applied>(moveTo(state, aaShip1, reach.pathTo(it)!!)) }
    }

    @Test
    fun aCounterThatCannotMoveHasNoReach() {
        val state = state(mapOf(aaPlane1 to hex(0, 0)), aboard = mapOf(aaLand1 to aaPlane1))

        assertNull(Transport.reachable(context, state, aaLand1), "a counter aboard is not on the board")
    }
}

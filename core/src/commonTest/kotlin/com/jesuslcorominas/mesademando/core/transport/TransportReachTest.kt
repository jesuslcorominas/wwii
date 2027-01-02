package com.jesuslcorominas.mesademando.core.transport

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.Movement
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.transport.TransportWorld.AA
import com.jesuslcorominas.mesademando.core.transport.TransportWorld.counter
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
    fun aLoadedPlaneContinuingARouteEndsOnlyOnAirportsButGoesThroughAnyHex() {
        val state = state(mapOf(aaPlane1 to hex(0, 0)), aboard = mapOf(aaLand1 to aaPlane1))
        val via = listOf(hex(1, 0))

        val all = assertNotNull(Movement.reachableVia(context, state, aaPlane1, via))
        val reach = assertNotNull(Transport.reachableVia(context, state, aaPlane1, via))

        assertEquals(
            all.destinations.keys
                .filter { it == hex(2, 0) }
                .toSet(),
            reach.destinations.keys,
        )
        assertEquals(all.waypoints, reach.waypoints)
        assertTrue(reach.waypoints.any { it !in reach.destinations }, "it can fly over hexes it cannot land on")
        val path = assertNotNull(reach.pathTo(hex(2, 0)))
        assertEquals(via, path.take(1))
        assertIs<ActionResult.Applied>(moveTo(state, aaPlane1, path))
    }

    @Test
    fun withoutAFixedRouteTheContinuationIsThePlainReach() {
        val state = state(mapOf(aaPlane1 to hex(0, 0)), aboard = mapOf(aaLand1 to aaPlane1))

        val plain = assertNotNull(Transport.reachable(context, state, aaPlane1))
        val via = assertNotNull(Transport.reachableVia(context, state, aaPlane1, emptyList()))

        assertEquals(plain.destinations, via.destinations)
        for (hex in plain.destinations.keys) assertEquals(plain.pathTo(hex), via.pathTo(hex))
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

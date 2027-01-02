package com.jesuslcorominas.mesademando.core.movement

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.AA
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.BB
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.counter
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.move
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.core.transport.TransportWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The reach that continues a fixed route ([Movement.reachableVia]), on the invented [MovementWorld]. */
class ReachViaTest {
    private val aaLand1 = counter(AA, 'L', 1)
    private val aaLand2 = counter(AA, 'L', 2)
    private val bbLand = counter(BB, 'L', 1)

    private fun hex(
        q: Int,
        r: Int,
    ) = HexCoord(q, r)

    private fun world(
        placed: Map<CounterId, HexCoord>,
        rules: RulesConfig = MovementWorld.classic,
    ): Pair<GameContext, GameState> {
        val context = MovementWorld.context(rules)
        return context to MovementWorld.state(context, placed)
    }

    private fun via(
        world: Pair<GameContext, GameState>,
        counter: CounterId,
        vararg route: HexCoord,
    ): Reach? = Movement.reachableVia(world.first, world.second, counter, route.toList())

    private fun applyMove(
        world: Pair<GameContext, GameState>,
        counter: CounterId,
        path: List<HexCoord>,
    ): ActionResult = GameEngine(world.first).apply(world.second, move(Side.AXIS, counter, *path.toTypedArray()))

    @Test
    fun withoutAFixedRouteItIsThePlainReach() {
        for (rules in listOf(MovementWorld.classic, MovementWorld.advanced)) {
            val world = world(mapOf(aaLand1 to hex(0, 0), aaLand2 to hex(0, 1), bbLand to hex(5, 1)), rules)

            val plain = assertNotNull(Movement.reachable(world.first, world.second, aaLand1))
            val reach = assertNotNull(via(world, aaLand1))

            assertEquals(plain.destinations, reach.destinations)
            for (hex in plain.destinations.keys) assertEquals(plain.pathTo(hex), reach.pathTo(hex), "$hex")
            assertTrue(plain.waypoints.isEmpty(), "a plain reach lists no waypoints")
        }
    }

    @Test
    fun everyPathStartsWithTheRouteRepeatsNoHexAndTheEngineAcceptsItAtItsCost() {
        val routes =
            listOf(
                listOf(hex(0, 1)),
                listOf(hex(1, 0), hex(2, 0)),
                listOf(hex(0, 1), hex(0, 2), hex(1, 2)),
            )
        for (rules in listOf(MovementWorld.classic, MovementWorld.advanced)) {
            val world = world(mapOf(aaLand1 to hex(0, 0)), rules)
            for (route in routes) {
                val reach = assertNotNull(via(world, aaLand1, *route.toTypedArray()), "$route")
                assertTrue(reach.destinations.isNotEmpty(), "$route")
                for ((hex, reached) in reach.destinations) {
                    val path = assertNotNull(reach.pathTo(hex))
                    assertEquals(route, path.take(route.size), "$route -> $hex")
                    assertEquals(path.size, path.toSet().size, "$route -> $hex repeats a hex")
                    assertFalse(hex(0, 0) in path, "$route -> $hex goes back to the start")
                    val moved = assertIs<ActionResult.Applied>(applyMove(world, aaLand1, path), "$route -> $hex")
                    val cost =
                        moved.events
                            .filterIsInstance<MovementEvent.CounterMoved>()
                            .single()
                            .cost
                    assertEquals(reached.cost, cost, "$route -> $hex")
                    assertTrue(cost <= reach.allowance)
                }
            }
        }
    }

    @Test
    fun thePointsSpentOnTheRouteAndTheMountainPenaltyCountInTheContinuation() {
        val world = world(mapOf(aaLand1 to hex(0, 0)))
        // One point to (1,0) and two over the river to (2,0): two of the five points are left.
        val east = assertNotNull(via(world, aaLand1, hex(1, 0), hex(2, 0)))
        val plain = assertNotNull(Movement.reachable(world.first, world.second, aaLand1))

        assertTrue(hex(0, 2) in plain)
        assertFalse(hex(0, 2) in east, "three more points from (2,0)")
        assertTrue(east.destinations.values.all { it.cost <= 5 })
        assertEquals(5, east.destinations.getValue(hex(4, 0)).cost)

        // The penalty is paid once, on the first mountain: (3,1) costs 1 + 1, and (3,2) after it only 1.
        val climbed = world(mapOf(aaLand1 to hex(2, 1)))
        val mountain = assertNotNull(via(climbed, aaLand1, hex(3, 1)))
        assertEquals(3, mountain.destinations.getValue(hex(3, 2)).cost)
        assertEquals(listOf(hex(3, 1), hex(3, 2)), mountain.pathTo(hex(3, 2)))
    }

    @Test
    fun waypointsIncludeOwnCountersItPassesOverAndExcludeEnemyZones() {
        val world =
            world(
                mapOf(aaLand1 to hex(2, 1), aaLand2 to hex(2, 2), bbLand to hex(5, 1)),
                MovementWorld.advanced,
            )

        val reach = assertNotNull(via(world, aaLand1))

        assertTrue(hex(2, 2) in reach.waypoints, "an own counter it can pass over")
        assertFalse(hex(2, 2) in reach.destinations, "but cannot end on")
        assertEquals(listOf(hex(2, 2)), reach.pathTo(hex(2, 2)))
        assertTrue(reach.destinations.getValue(hex(4, 1)).entersEnemyZone)
        assertFalse(hex(4, 1) in reach.waypoints, "a hex in an enemy zone of control stops the counter")
        assertTrue(hex(1, 2) in reach.waypoints && hex(1, 2) in reach.destinations)

        // Going through the own counter, the route goes on beyond it.
        val beyond = assertNotNull(via(world, aaLand1, hex(2, 2)))
        val path = assertNotNull(beyond.pathTo(hex(1, 2)))
        assertEquals(listOf(hex(2, 2), hex(1, 2)), path)
        assertIs<ActionResult.Applied>(applyMove(world, aaLand1, path))
    }

    @Test
    fun aRouteThatEndsInAnEnemyZoneHasOnlyThatHexAsDestination() {
        val world = world(mapOf(aaLand1 to hex(2, 1), bbLand to hex(5, 1)))

        val stopped = assertNotNull(via(world, aaLand1, hex(3, 0), hex(4, 0), hex(4, 1)))

        assertEquals(setOf(hex(4, 1)), stopped.destinations.keys)
        assertTrue(stopped.destinations.getValue(hex(4, 1)).entersEnemyZone)
        assertTrue(stopped.waypoints.isEmpty())
        assertEquals(listOf(hex(3, 0), hex(4, 0), hex(4, 1)), stopped.pathTo(hex(4, 1)))
    }

    @Test
    fun anIllegalRouteOrACounterThatMovedHasNoContinuation() {
        val world = world(mapOf(aaLand1 to hex(0, 0), bbLand to hex(5, 1)))
        val east = world(mapOf(aaLand1 to hex(2, 1), bbLand to hex(5, 1)))

        assertNull(via(world, aaLand1, hex(2, 0)), "not a neighbour")
        assertNull(via(world, aaLand1, hex(0, 1), hex(0, 0)), "back to the start")
        assertNull(via(world, aaLand1, hex(0, 1), hex(0, 2), hex(0, 1)), "a repeated hex")
        assertNull(via(east, aaLand1, hex(3, 0), hex(4, 0), hex(4, 1), hex(4, 2)), "on through an enemy zone")
        assertNull(via(world, aaLand1, hex(0, 1), hex(0, 2), hex(1, 2), hex(2, 2), hex(3, 2)), "six points of five")
        assertNull(via(world, aaLand1, hex(40, 40)), "off the board")

        val moved = assertIs<ActionResult.Applied>(applyMove(world, aaLand1, listOf(hex(0, 1)))).state
        assertNull(Movement.reachableVia(world.first, moved, aaLand1, emptyList()))
    }

    @Test
    fun aRouteBackOverTheSameBridgeIsRejectedAsARepeatedHex() {
        val land = counter(TransportWorld.AA, 'L', 1)
        val ship = counter(TransportWorld.AA, 'N', 1)
        val context = TransportWorld.context(TransportWorld.advanced)
        val state =
            TransportWorld.state(
                context,
                mapOf(land to hex(3, 2), ship to TransportWorld.STRAIT),
            )
        val there = listOf(TransportWorld.NORTH_SHORE, TransportWorld.SOUTH_SHORE)

        val crossing = assertNotNull(Movement.reachableVia(context, state, land, there))
        assertFalse(TransportWorld.NORTH_SHORE in crossing.waypoints, "the shore it left is not offered again")
        assertNull(Movement.reachableVia(context, state, land, there + TransportWorld.NORTH_SHORE))

        val back =
            GameEngine(
                context,
            ).apply(state, move(Side.AXIS, land, *(there + TransportWorld.NORTH_SHORE).toTypedArray()))
        assertEquals(
            MovementRejection.RepeatedHex(TransportWorld.NORTH_SHORE),
            assertIs<ActionResult.Rejected>(back).reason,
        )
    }
}

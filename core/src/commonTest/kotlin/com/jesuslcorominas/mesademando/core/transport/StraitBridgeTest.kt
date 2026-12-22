package com.jesuslcorominas.mesademando.core.transport

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.Movement
import com.jesuslcorominas.mesademando.core.movement.MovementEvent
import com.jesuslcorominas.mesademando.core.movement.MovementRejection
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.core.transport.TransportWorld.AA
import com.jesuslcorominas.mesademando.core.transport.TransportWorld.BB
import com.jesuslcorominas.mesademando.core.transport.TransportWorld.NORTH_SHORE
import com.jesuslcorominas.mesademando.core.transport.TransportWorld.RR
import com.jesuslcorominas.mesademando.core.transport.TransportWorld.SOUTH_SHORE
import com.jesuslcorominas.mesademando.core.transport.TransportWorld.STRAIT
import com.jesuslcorominas.mesademando.core.transport.TransportWorld.counter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StraitBridgeTest {
    private val aaLand1 = counter(AA, 'L', 1)
    private val aaShip1 = counter(AA, 'N', 1)
    private val bbLand1 = counter(BB, 'L', 1)
    private val bbShip1 = counter(BB, 'N', 1)

    private fun hex(
        q: Int,
        r: Int,
    ) = HexCoord(q, r)

    private fun game(
        placed: Map<CounterId, HexCoord>,
        rules: RulesConfig = TransportWorld.advanced,
        twinStraits: Boolean = false,
    ): TransportGame {
        val context = TransportWorld.context(rules, twinStraits)
        return TransportGame(context, TransportWorld.state(context, placed))
    }

    private fun move(
        counter: CounterId,
        vararg path: HexCoord,
    ) = GameAction.MoveCounter(Side.AXIS, counter, path.toList())

    @Test
    fun aLandCounterCrossesTheStraitOverItsOwnShipPayingTheStepAndTheBridge() {
        val game = game(mapOf(aaLand1 to NORTH_SHORE, aaShip1 to STRAIT))

        val crossed = game.play(move(aaLand1, SOUTH_SHORE))

        assertEquals(
            2,
            crossed.events
                .filterIsInstance<MovementEvent.CounterMoved>()
                .single()
                .cost,
        )
        assertTrue(TransportEvent.StraitCrossed(aaLand1, aaShip1, STRAIT, NORTH_SHORE, SOUTH_SHORE) in crossed.events)
        assertEquals(1, game.state.transport.crossingsOf(aaShip1))
        assertTrue(game.state.isAtWar(RR), "entering the other shore is entering its territory")
        // Letting a counter across does not use the ship's own move.
        game.play(move(aaShip1, hex(3, 3)))
    }

    @Test
    fun theClassicRulesHaveNoBridge() {
        val game = game(mapOf(aaLand1 to NORTH_SHORE, aaShip1 to STRAIT), TransportWorld.classic)

        assertEquals(
            MovementRejection.NotAdjacent(NORTH_SHORE, SOUTH_SHORE),
            game.rejection(move(aaLand1, SOUTH_SHORE)),
        )
        assertFalse(SOUTH_SHORE in Movement.reachable(game.context, game.state, aaLand1)!!)
    }

    @Test
    fun withoutAShipOfItsSideInTheStraitThereIsNoBridge() {
        val noShip = game(mapOf(aaLand1 to NORTH_SHORE))
        val enemyShip = game(mapOf(aaLand1 to NORTH_SHORE, bbShip1 to STRAIT))

        assertEquals(
            MovementRejection.NotAdjacent(NORTH_SHORE, SOUTH_SHORE),
            noShip.rejection(move(aaLand1, SOUTH_SHORE)),
        )
        assertEquals(
            MovementRejection.NotAdjacent(NORTH_SHORE, SOUTH_SHORE),
            enemyShip.rejection(move(aaLand1, SOUTH_SHORE)),
        )
    }

    @Test
    fun aShipLetsAcrossTwoCountersPerTurn() {
        val game = game(mapOf(aaLand1 to NORTH_SHORE, aaShip1 to STRAIT))
        game.state = game.state.copy(transport = TransportLog(bridgeCrossings = mapOf(aaShip1 to 2)))

        assertEquals(
            MovementRejection.NotAdjacent(NORTH_SHORE, SOUTH_SHORE),
            game.rejection(move(aaLand1, SOUTH_SHORE)),
        )

        game.state = TransportWorld.nextTurn(game.state)
        game.play(move(aaLand1, SOUTH_SHORE))
    }

    @Test
    fun anEnemyZoneOfControlOnTheFarShoreStopsTheCounterThere() {
        val game = game(mapOf(aaLand1 to NORTH_SHORE, aaShip1 to STRAIT, bbLand1 to hex(3, 5)))

        assertEquals(
            MovementRejection.StoppedByZoneOfControl(SOUTH_SHORE),
            game.rejection(move(aaLand1, SOUTH_SHORE, hex(4, 5))),
        )
        game.play(move(aaLand1, SOUTH_SHORE))
        assertEquals(listOf(hex(3, 5)), game.state.movement.mustAttack[aaLand1])
    }

    @Test
    fun theReachFollowsTheBridgeAndEveryPathOfItIsAccepted() {
        val placed = mapOf(aaLand1 to hex(3, 2), aaShip1 to STRAIT)
        val game = game(placed)
        val reach = Movement.reachable(game.context, game.state, aaLand1)!!

        assertEquals(3, reach.destinations.getValue(SOUTH_SHORE).cost)
        assertEquals(listOf(NORTH_SHORE, SOUTH_SHORE), reach.pathTo(SOUTH_SHORE))
        for (hex in reach.destinations.keys) {
            TransportGame(game.context, game.state).play(move(aaLand1, *reach.pathTo(hex)!!.toTypedArray()))
        }
    }

    @Test
    fun theReachWithoutAnOpenBridgeIsTheSameAsWithoutBridgeRules() {
        val noBridgeRules =
            TransportWorld.advanced.copy(
                transport = TransportWorld.advanced.transport.copy(straitBridge = null),
            )
        val cases =
            listOf(
                mapOf(aaLand1 to hex(3, 2)),
                mapOf(aaLand1 to hex(3, 2), bbShip1 to STRAIT),
                mapOf(aaLand1 to hex(3, 2), aaShip1 to hex(3, 3)),
            )
        for (placed in cases) {
            val withRules = game(placed)
            val withoutRules = game(placed, noBridgeRules)

            assertEquals(
                Movement.reachable(withoutRules.context, withoutRules.state, aaLand1)!!.destinations,
                Movement.reachable(withRules.context, withRules.state, aaLand1)!!.destinations,
                "$placed",
            )
        }
    }

    @Test
    fun anyOpenBridgeBetweenTheSameShoresWillDoAndTheFirstOpenOneCounts() {
        val (north, south) = TransportWorld.TWIN_SHORES
        val aaShip2 = counter(AA, 'N', 2)
        // (3,3) comes before (4,3) in the map; each one alone is enough.
        for (strait in listOf(hex(3, 3), hex(4, 3))) {
            val game = game(mapOf(aaLand1 to north, aaShip1 to strait), twinStraits = true)

            assertTrue(south in Movement.reachable(game.context, game.state, aaLand1)!!)
            val crossed = game.play(move(aaLand1, south))
            assertTrue(
                TransportEvent.StraitCrossed(aaLand1, aaShip1, strait, north, south) in crossed.events,
                "$strait",
            )
        }

        val both = game(mapOf(aaLand1 to north, aaShip1 to hex(3, 3), aaShip2 to hex(4, 3)), twinStraits = true)
        both.play(move(aaLand1, south))
        assertEquals(1, both.state.transport.crossingsOf(aaShip1))
        assertEquals(0, both.state.transport.crossingsOf(aaShip2))

        val firstUsedUp = game(mapOf(aaLand1 to north, aaShip1 to hex(3, 3), aaShip2 to hex(4, 3)), twinStraits = true)
        firstUsedUp.state = firstUsedUp.state.copy(transport = TransportLog(bridgeCrossings = mapOf(aaShip1 to 2)))
        assertTrue(south in Movement.reachable(firstUsedUp.context, firstUsedUp.state, aaLand1)!!)
        firstUsedUp.play(move(aaLand1, south))
        assertEquals(1, firstUsedUp.state.transport.crossingsOf(aaShip2))
    }
}

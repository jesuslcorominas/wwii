package com.jesuslcorominas.mesademando.core.movement

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.combat.CombatLog
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.NationStatus
import com.jesuslcorominas.mesademando.core.game.Rejection
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.AA
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.BB
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.NN
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.RR
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.counter
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.move
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MovementTest {
    private val aaLand1 = counter(AA, 'L', 1)
    private val aaLand2 = counter(AA, 'L', 2)
    private val aaNaval = counter(AA, 'N', 1)
    private val aaAir = counter(AA, 'A', 1)
    private val bbLand = counter(BB, 'L', 1)
    private val bbNaval = counter(BB, 'N', 1)
    private val bbAir = counter(BB, 'A', 1)
    private val rrLand = counter(RR, 'L', 1)
    private val nnLand = counter(NN, 'L', 1)

    private fun hex(
        q: Int,
        r: Int,
    ) = HexCoord(q, r)

    private fun world(
        placed: Map<CounterId, HexCoord>,
        rules: RulesConfig = MovementWorld.classic,
        side: Side = Side.AXIS,
    ): Pair<GameContext, GameState> {
        val context = MovementWorld.context(rules)
        return context to MovementWorld.state(context, placed, side)
    }

    private fun apply(
        world: Pair<GameContext, GameState>,
        action: GameAction,
    ): ActionResult = GameEngine(world.first).apply(world.second, action)

    private fun applied(
        world: Pair<GameContext, GameState>,
        action: GameAction,
    ): ActionResult.Applied = assertIs<ActionResult.Applied>(apply(world, action), "$action")

    private fun rejection(
        world: Pair<GameContext, GameState>,
        action: GameAction,
    ): Rejection = assertIs<ActionResult.Rejected>(apply(world, action), "$action").reason

    private fun reach(
        world: Pair<GameContext, GameState>,
        counter: CounterId,
    ): Reach = Movement.reachable(world.first, world.second, counter)!!

    private fun cost(result: ActionResult.Applied): Int =
        result.events
            .filterIsInstance<MovementEvent.CounterMoved>()
            .single()
            .cost

    // --- Cost: rivers and mountains ---

    @Test
    fun crossingARiverCostsOneMore() {
        val world = world(mapOf(aaLand1 to hex(1, 0)))

        val result = applied(world, move(Side.AXIS, aaLand1, hex(2, 0)))

        assertEquals(2, cost(result))
        assertEquals(2, reach(world, aaLand1).destinations.getValue(hex(2, 0)).cost)
    }

    @Test
    fun classicMountainTakesOnePointOnceForThePath() {
        val world = world(mapOf(aaLand1 to hex(2, 1)))

        assertEquals(2, cost(applied(world, move(Side.AXIS, aaLand1, hex(3, 1)))))
        assertEquals(3, cost(applied(world, move(Side.AXIS, aaLand1, hex(3, 1), hex(3, 2)))))
    }

    @Test
    fun advancedMountainCostsTwoPerHex() {
        val world = world(mapOf(aaLand1 to hex(2, 1)), MovementWorld.advanced)

        assertEquals(2, cost(applied(world, move(Side.AXIS, aaLand1, hex(3, 1)))))
        assertEquals(4, cost(applied(world, move(Side.AXIS, aaLand1, hex(3, 1), hex(3, 2)))))
    }

    @Test
    fun leavingAMountainCostsNothingExtra() {
        for (rules in listOf(MovementWorld.classic, MovementWorld.advanced)) {
            val world = world(mapOf(aaLand1 to hex(3, 1)), rules)

            assertEquals(1, cost(applied(world, move(Side.AXIS, aaLand1, hex(4, 1)))))
        }
    }

    @Test
    fun theMountainPenaltyCanMakeAPathTooLong() {
        val world = world(mapOf(aaLand1 to hex(0, 2)))
        val path = arrayOf(hex(1, 2), hex(2, 2), hex(3, 2), hex(4, 2), hex(4, 1))

        assertEquals(MovementRejection.TooFar(6, 5), rejection(world, move(Side.AXIS, aaLand1, *path)))
        assertEquals(5, cost(applied(world, move(Side.AXIS, aaLand1, *path.copyOfRange(0, 4)))))
    }

    @Test
    fun aircraftIgnoreRiversAndMountains() {
        val world = world(mapOf(aaAir to hex(1, 0)), MovementWorld.advanced)

        assertEquals(3, cost(applied(world, move(Side.AXIS, aaAir, hex(2, 0), hex(3, 0), hex(3, 1)))))
    }

    // --- Terrain ---

    @Test
    fun landCountersStayOnLandAndCannotCrossAStrait() {
        val world = world(mapOf(aaLand1 to hex(4, 2)))

        assertEquals(
            MovementRejection.WrongTerrain(aaLand1, MovementWorld.STRAIT),
            rejection(world, move(Side.AXIS, aaLand1, MovementWorld.STRAIT)),
        )
        assertEquals(
            MovementRejection.NotAdjacent(hex(4, 2), hex(4, 4)),
            rejection(world, move(Side.AXIS, aaLand1, hex(4, 4))),
        )
        assertTrue(reach(world, aaLand1).destinations.keys.all { it.r <= 2 })
        assertEquals(
            MovementRejection.WrongTerrain(aaLand1, hex(1, 1)),
            rejection(world(mapOf(aaLand1 to hex(2, 1))), move(Side.AXIS, aaLand1, hex(1, 1))),
        )
    }

    @Test
    fun navalCountersStayAtSeaAndSailThroughStraits() {
        val world = world(mapOf(aaNaval to hex(0, 3)))
        val context = world.first

        val reach = reach(world, aaNaval)

        assertEquals(
            MovementRejection.WrongTerrain(aaNaval, hex(0, 2)),
            rejection(world, move(Side.AXIS, aaNaval, hex(0, 2))),
        )
        assertTrue(reach.destinations.keys.all { context.map.hex(it)!!.terrain == Terrain.SEA })
        assertEquals(8, reach.destinations.getValue(hex(8, 3)).cost)
        assertTrue(MovementWorld.STRAIT in reach)
    }

    @Test
    fun aircraftFlyOverLakesAndCountersButNeverEndOnALakeOrAnOccupiedHex() {
        val world = world(mapOf(aaAir to hex(0, 1), bbLand to hex(2, 1), aaLand1 to hex(3, 1)))
        val reach = reach(world, aaAir)

        assertEquals(3, cost(applied(world, move(Side.AXIS, aaAir, hex(1, 1), hex(2, 1), hex(3, 0)))))
        assertFalse(hex(1, 1) in reach)
        assertFalse(hex(2, 1) in reach)
        assertFalse(hex(3, 1) in reach)
        assertEquals(
            MovementRejection.DestinationOccupied(hex(2, 1)),
            rejection(world, move(Side.AXIS, aaAir, hex(1, 1), hex(2, 1))),
        )
        assertEquals(
            MovementRejection.WrongTerrain(aaAir, hex(1, 1)),
            rejection(world, move(Side.AXIS, aaAir, hex(1, 1))),
        )
    }

    @Test
    fun aircraftMayEndAtSea() {
        for (rules in listOf(MovementWorld.classic, MovementWorld.advanced)) {
            val world = world(mapOf(aaAir to hex(0, 2)), rules)

            assertTrue(hex(1, 3) in reach(world, aaAir))
            assertEquals(2, cost(applied(world, move(Side.AXIS, aaAir, hex(0, 3), hex(1, 3)))))
        }
    }

    // --- Passing over counters ---

    @Test
    fun classicNeverPassesOverOwnSurfaceCounters() {
        val world = world(mapOf(aaLand1 to hex(0, 0), aaLand2 to hex(0, 1)))

        assertEquals(
            MovementRejection.Blocked(hex(0, 1)),
            rejection(world, move(Side.AXIS, aaLand1, hex(0, 1), hex(0, 2))),
        )
        // Around the lake and across the river it costs 1 + 2 + 1 + 1 + 1: too far.
        assertFalse(hex(0, 2) in reach(world, aaLand1))
    }

    @Test
    fun advancedPassesOverOwnSurfaceCountersForOneMore() {
        val world = world(mapOf(aaLand1 to hex(0, 0), aaLand2 to hex(0, 1)), MovementWorld.advanced)

        assertEquals(3, cost(applied(world, move(Side.AXIS, aaLand1, hex(0, 1), hex(0, 2)))))
        assertEquals(3, reach(world, aaLand1).destinations.getValue(hex(0, 2)).cost)
    }

    @Test
    fun ownAircraftArePassedForFreeInBothRulesets() {
        for (rules in listOf(MovementWorld.classic, MovementWorld.advanced)) {
            val world = world(mapOf(aaLand1 to hex(0, 0), aaAir to hex(0, 1)), rules)

            assertEquals(2, cost(applied(world, move(Side.AXIS, aaLand1, hex(0, 1), hex(0, 2)))))
            assertEquals(
                MovementRejection.DestinationOccupied(hex(0, 1)),
                rejection(world, move(Side.AXIS, aaLand1, hex(0, 1))),
            )
        }
    }

    @Test
    fun enemyCountersAreNeverPassedEvenAircraft() {
        for (rules in listOf(MovementWorld.classic, MovementWorld.advanced)) {
            val world = world(mapOf(aaLand1 to hex(0, 0), bbAir to hex(0, 1)), rules)

            assertEquals(
                MovementRejection.Blocked(hex(0, 1)),
                rejection(world, move(Side.AXIS, aaLand1, hex(0, 1), hex(0, 2))),
            )
        }
    }

    @Test
    fun countersOfTheAlliedSideAreNeverPassed() {
        // Red is out of the war, but its side is allied with the western allies: its counters still block.
        for (rules in listOf(MovementWorld.classic, MovementWorld.advanced)) {
            val world = world(mapOf(bbLand to hex(5, 0), rrLand to hex(6, 0)), rules, Side.WESTERN_ALLIES)

            assertEquals(
                MovementRejection.Blocked(hex(6, 0)),
                rejection(world, move(Side.WESTERN_ALLIES, bbLand, hex(6, 0), hex(7, 0))),
            )
        }
    }

    // --- Zones of control ---

    @Test
    fun enteringAnEnemyZoneOfControlStopsTheCounterAndForcesCombat() {
        val world = world(mapOf(aaLand1 to hex(3, 0), bbLand to hex(5, 1)))

        val result = applied(world, move(Side.AXIS, aaLand1, hex(4, 0), hex(4, 1)))

        assertEquals(listOf(hex(5, 1)), result.state.movement.mustAttack[aaLand1])
        assertTrue(MovementEvent.ZoneOfControlEntered(aaLand1, hex(4, 1), listOf(hex(5, 1))) in result.events)
        assertEquals(
            MovementRejection.StoppedByZoneOfControl(hex(4, 1)),
            rejection(world, move(Side.AXIS, aaLand1, hex(4, 0), hex(4, 1), hex(4, 2))),
        )
    }

    @Test
    fun theReachStopsAtZonesOfControlAndMarksThem() {
        val world = world(mapOf(aaLand1 to hex(3, 0), bbLand to hex(5, 1)))

        val reach = reach(world, aaLand1)

        assertTrue(reach.destinations.getValue(hex(4, 1)).entersEnemyZone)
        assertTrue(reach.destinations.getValue(hex(4, 2)).entersEnemyZone)
        assertFalse(reach.destinations.getValue(hex(4, 0)).entersEnemyZone)
        assertFalse(hex(5, 2) in reach)
    }

    @Test
    fun aCounterStartingInAZoneOfControlMayLeaveButStopsInTheNextOne() {
        val world = world(mapOf(aaLand1 to hex(4, 1), bbLand to hex(5, 1)))

        applied(world, move(Side.AXIS, aaLand1, hex(4, 0), hex(3, 0), hex(2, 0)))
        applied(world, move(Side.AXIS, aaLand1, hex(4, 2)))
        assertEquals(
            MovementRejection.StoppedByZoneOfControl(hex(4, 2)),
            rejection(world, move(Side.AXIS, aaLand1, hex(4, 2), hex(3, 2))),
        )
    }

    @Test
    fun shipsExertAZoneOfControlOnTheCoast() {
        val world = world(mapOf(aaLand1 to hex(1, 2), bbNaval to hex(3, 3)))

        val result = applied(world, move(Side.AXIS, aaLand1, hex(2, 2), hex(3, 2)))

        assertEquals(listOf(hex(3, 3)), result.state.movement.mustAttack[aaLand1])
        assertEquals(
            MovementRejection.StoppedByZoneOfControl(hex(3, 2)),
            rejection(world, move(Side.AXIS, aaLand1, hex(2, 2), hex(3, 2), hex(4, 2))),
        )
    }

    @Test
    fun aLandCounterOnTheShoreClosesTheStraitToEnemyShips() {
        val world = world(mapOf(aaNaval to hex(0, 3), bbLand to hex(5, 2)))
        val path = arrayOf(hex(1, 3), hex(2, 3), hex(3, 3), MovementWorld.STRAIT)

        val result = applied(world, move(Side.AXIS, aaNaval, *path))

        assertEquals(listOf(hex(5, 2)), result.state.movement.mustAttack[aaNaval])
        assertEquals(
            MovementRejection.StoppedByZoneOfControl(MovementWorld.STRAIT),
            rejection(world, move(Side.AXIS, aaNaval, *path, hex(5, 3))),
        )
    }

    @Test
    fun aircraftNeitherExertNorSufferZonesOfControl() {
        val world = world(mapOf(aaAir to hex(3, 0), bbLand to hex(5, 1), aaLand1 to hex(2, 0), bbAir to hex(3, 2)))

        val flight = applied(world, move(Side.AXIS, aaAir, hex(4, 0), hex(4, 1), hex(4, 2)))
        val march = applied(world, move(Side.AXIS, aaLand1, hex(2, 1), hex(2, 2)))

        assertTrue(
            flight.state.movement.mustAttack
                .isEmpty(),
        )
        assertTrue(
            march.state.movement.mustAttack
                .isEmpty(),
        )
    }

    @Test
    fun neutralsExertNoZoneOfControl() {
        val world = world(mapOf(bbNaval to hex(8, 3), nnLand to hex(6, 4)), side = Side.WESTERN_ALLIES)

        val result = applied(world, move(Side.WESTERN_ALLIES, bbNaval, hex(7, 4), hex(7, 5)))

        assertTrue(
            result.state.movement.mustAttack
                .isEmpty(),
        )
    }

    @Test
    fun aNeutralBroughtIntoTheWarByTheMoveItselfForcesNoCombat() {
        // The zone of control is worked out before the aggression of the move.
        val world = world(mapOf(aaLand1 to hex(5, 4), nnLand to hex(6, 5)))

        val result = applied(world, move(Side.AXIS, aaLand1, hex(5, 5)))

        assertEquals(NationStatus(Side.WESTERN_ALLIES, atWar = true), result.state.nations[NN])
        assertTrue(
            result.state.movement.mustAttack
                .isEmpty(),
        )
    }

    // --- Nations out of the war ---

    @Test
    fun aNationOutOfTheWarMovesAtHomeButCannotEnterForeignTerritory() {
        val world = world(mapOf(rrLand to hex(4, 4)), side = Side.USSR)

        assertEquals(
            MovementRejection.ForbiddenTerritory(hex(5, 4)),
            rejection(world, move(Side.USSR, rrLand, hex(5, 4))),
        )
        assertTrue(reach(world, rrLand).destinations.keys.none { it.q >= 5 })
        applied(world, move(Side.USSR, rrLand, hex(3, 4), hex(2, 4)))
    }

    @Test
    fun anAircraftOutOfTheWarMayEndAtSeaAndStaysOutOfIt() {
        val (context, atWar) = world(mapOf(bbAir to hex(5, 2)), side = Side.WESTERN_ALLIES)
        val outOfWar = NationStatus(Side.WESTERN_ALLIES, atWar = false)
        val world = context to atWar.withNation(BB, outOfWar)

        val result = applied(world, move(Side.WESTERN_ALLIES, bbAir, hex(5, 3)))

        assertTrue(hex(5, 3) in reach(world, bbAir))
        assertEquals(CounterLocation.OnMap(hex(5, 3)), result.state.locationOf(bbAir))
        assertEquals(outOfWar, result.state.nations[BB])
    }

    @Test
    fun aNationOutOfTheWarNeitherSuffersNorExertsZonesOfControl() {
        val rrWorld = world(mapOf(rrLand to hex(2, 5), aaNaval to hex(3, 3)), side = Side.USSR)
        val aaWorld = world(mapOf(rrLand to hex(3, 4), aaNaval to hex(1, 3)))

        assertTrue(
            applied(
                rrWorld,
                move(Side.USSR, rrLand, hex(2, 4), hex(3, 4), hex(4, 4)),
            ).state.movement.mustAttack.isEmpty(),
        )
        assertTrue(
            applied(
                aaWorld,
                move(Side.AXIS, aaNaval, hex(2, 3), hex(3, 3), hex(4, 3)),
            ).state.movement.mustAttack.isEmpty(),
        )
    }

    // --- Once per turn and in the movement phase ---

    @Test
    fun eachCounterMovesOncePerTurn() {
        val world = world(mapOf(aaLand1 to hex(0, 2), aaLand2 to hex(0, 0)))
        val moved = applied(world, move(Side.AXIS, aaLand1, hex(1, 2))).state
        val after = world.first to moved

        assertEquals(MovementRejection.AlreadyMoved(aaLand1), rejection(after, move(Side.AXIS, aaLand1, hex(2, 2))))
        assertNull(Movement.reachable(after.first, moved, aaLand1))
        assertEquals(setOf(aaLand2), Movement.reachableForSide(after.first, moved, Side.AXIS).keys)
    }

    @Test
    fun countersOnlyMoveInTheMovementPhase() {
        val (context, state) = world(mapOf(aaLand1 to hex(0, 2)))
        val combat = state.copy(position = state.position.copy(phase = StandardRuleset.COMBAT))

        val result = GameEngine(context).apply(combat, move(Side.AXIS, aaLand1, hex(1, 2)))

        assertEquals(MovementRejection.NotMovementPhase("combat"), assertIs<ActionResult.Rejected>(result).reason)
    }

    @Test
    fun countersOffTheBoardDoNotMove() {
        val world = world(emptyMap())

        assertEquals(MovementRejection.NotOnMap(aaLand1), rejection(world, move(Side.AXIS, aaLand1, hex(1, 2))))
        assertNull(Movement.reachable(world.first, world.second, aaLand1))
    }

    @Test
    fun brokenPathsAreRejected() {
        val world = world(mapOf(aaLand1 to hex(0, 2), aaLand2 to hex(2, 0)))

        assertEquals(
            MovementRejection.NotAdjacent(hex(0, 2), hex(2, 2)),
            rejection(world, move(Side.AXIS, aaLand1, hex(2, 2))),
        )
        assertEquals(
            MovementRejection.RepeatedHex(hex(0, 2)),
            rejection(world, move(Side.AXIS, aaLand1, hex(1, 2), hex(0, 2))),
        )
        assertEquals(
            MovementRejection.RepeatedHex(hex(1, 2)),
            rejection(world, move(Side.AXIS, aaLand1, hex(1, 2), hex(2, 2), hex(1, 2))),
        )
        assertEquals(
            MovementRejection.DestinationOccupied(hex(2, 0)),
            rejection(world, move(Side.AXIS, aaLand1, hex(1, 2), hex(2, 1), hex(2, 0))),
        )
    }

    @Test
    fun closingTheEndPhaseEmptiesTheMovementAndCombatLogs() {
        val (context, state) = world(mapOf(aaLand1 to hex(3, 0), bbLand to hex(5, 1)))
        val engine = GameEngine(context)
        var current =
            assertIs<ActionResult.Applied>(
                engine.apply(state, move(Side.AXIS, aaLand1, hex(4, 0), hex(4, 1))),
            ).state

        current = assertIs<ActionResult.Applied>(engine.apply(current, GameAction.EndPhase(Side.AXIS))).state
        // The zone of control forces the combat before the combat phase can close.
        val combat = GameAction.DeclareCombat(Side.AXIS, listOf(hex(5, 1)), listOf(aaLand1))
        current = assertIs<ActionResult.Applied>(engine.apply(current, combat)).state
        current = assertIs<ActionResult.Applied>(engine.apply(current, GameAction.EndPhase(Side.AXIS))).state
        assertFalse(current.movement.isEmpty)
        assertFalse(current.combat.isEmpty)
        current = assertIs<ActionResult.Applied>(engine.apply(current, GameAction.EndPhase(Side.AXIS))).state

        assertEquals(MovementLog(), current.movement)
        assertEquals(CombatLog(), current.combat)
        assertEquals(Side.WESTERN_ALLIES, current.activeSide)
    }

    @Test
    fun aMoveEndsWhereThePathEndsAndReportsWhereItCameFrom() {
        val world = world(mapOf(aaLand1 to hex(0, 2)))

        val result = applied(world, move(Side.AXIS, aaLand1, hex(1, 2), hex(2, 2)))

        assertEquals(listOf(aaLand1), result.state.countersAt(hex(2, 2)))
        assertEquals(setOf(aaLand1), result.state.movement.moved)
        assertEquals(
            MovementEvent.CounterMoved(aaLand1, hex(0, 2), listOf(hex(1, 2), hex(2, 2)), 2),
            result.events.first(),
        )
    }

    // --- Reach and validation agree ---

    @Test
    fun everyPathOfTheReachIsAcceptedWithItsCost() {
        val placed =
            mapOf(
                aaLand1 to hex(2, 1),
                aaLand2 to hex(1, 2),
                aaNaval to hex(1, 3),
                aaAir to hex(0, 0),
                bbLand to hex(5, 1),
                bbNaval to hex(6, 3),
                bbAir to hex(2, 0),
            )
        for (rules in listOf(MovementWorld.classic, MovementWorld.advanced)) {
            val world = world(placed, rules)
            val reaches = Movement.reachableForSide(world.first, world.second, Side.AXIS)

            assertEquals(setOf(aaLand1, aaLand2, aaNaval, aaAir), reaches.keys)
            for ((id, reach) in reaches) {
                assertEquals(
                    reach.destinations.keys,
                    Movement.reachable(world.first, world.second, id)!!.destinations.keys,
                )
                for ((hex, info) in reach.destinations) {
                    val result = applied(world, GameAction.MoveCounter(Side.AXIS, id, reach.pathTo(hex)!!))
                    assertEquals(info.cost, cost(result), "$id to $hex")
                    assertEquals(info.entersEnemyZone, id in result.state.movement.mustAttack, "$id to $hex")
                }
            }
        }
    }

    @Test
    fun noPathOutsideTheReachIsAcceptedAndNoneIsCheaper() {
        val placed =
            mapOf(
                aaLand1 to hex(2, 1),
                aaLand2 to hex(1, 2),
                bbLand to hex(5, 1),
                bbNaval to hex(3, 3),
                bbAir to hex(2, 0),
            )
        for (rules in listOf(MovementWorld.classic, MovementWorld.advanced)) {
            val world = world(placed, rules)
            val reach = reach(world, aaLand1)
            val cheapest = HashMap<HexCoord, Int>()

            forEachPath(world, reach.from, 5) { path ->
                val result = apply(world, GameAction.MoveCounter(Side.AXIS, aaLand1, path))
                if (result is ActionResult.Applied) {
                    val end = path.last()
                    assertTrue(end in reach, "$path is accepted but ${path.last()} is not in the reach")
                    cheapest[end] = minOf(cheapest[end] ?: Int.MAX_VALUE, cost(result))
                }
            }

            assertEquals(reach.destinations.mapValues { it.value.cost }, cheapest)
        }
    }

    /** Every simple path of up to [length] hexes of the board from [from]. */
    private fun forEachPath(
        world: Pair<GameContext, GameState>,
        from: HexCoord,
        length: Int,
        visit: (List<HexCoord>) -> Unit,
    ) {
        val map = world.first.map

        fun extend(path: List<HexCoord>) {
            if (path.isNotEmpty()) visit(path)
            if (path.size == length) return
            val at = path.lastOrNull() ?: from
            for (next in at.neighbors()) {
                if (next in map && next != from && next !in path) extend(path + next)
            }
        }
        extend(emptyList())
    }
}

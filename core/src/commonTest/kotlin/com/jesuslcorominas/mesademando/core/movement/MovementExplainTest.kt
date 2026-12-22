package com.jesuslcorominas.mesademando.core.movement

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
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
import kotlin.test.assertIs
import kotlin.test.assertNull

class MovementExplainTest {
    private val aaLand1 = counter(AA, 'L', 1)
    private val aaLand2 = counter(AA, 'L', 2)
    private val aaNaval = counter(AA, 'N', 1)
    private val aaAir = counter(AA, 'A', 1)
    private val bbLand = counter(BB, 'L', 1)
    private val bbNaval = counter(BB, 'N', 1)
    private val rrLand = counter(RR, 'L', 1)
    private val nnLand = counter(NN, 'L', 1)

    private val presets = listOf(MovementWorld.classic, MovementWorld.advanced)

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

    private fun explain(
        world: Pair<GameContext, GameState>,
        counter: CounterId,
        hex: HexCoord,
    ): MovementRejection? = Movement.explain(world.first, world.second, counter, hex)

    @Test
    fun aDestinationHasNoReason() {
        val world = world(mapOf(aaLand1 to hex(0, 0)))

        assertNull(explain(world, aaLand1, hex(0, 1)))
    }

    @Test
    fun aCounterThatAlreadyMovedSaysSo() {
        val world = world(mapOf(aaLand1 to hex(0, 0)))
        val moved =
            assertIs<ActionResult.Applied>(
                GameEngine(world.first).apply(world.second, move(Side.AXIS, aaLand1, hex(0, 1))),
            )

        val reason = Movement.explain(world.first, moved.state, aaLand1, hex(0, 2))

        assertEquals(MovementRejection.AlreadyMoved(aaLand1), reason)
    }

    @Test
    fun aCounterOffTheBoardSaysSo() {
        val world = world(emptyMap())

        assertEquals(MovementRejection.NotOnMap(aaLand1), explain(world, aaLand1, hex(0, 1)))
    }

    @Test
    fun theWrongTerrainIsTheReasonForASeaOrALake() {
        val world = world(mapOf(aaLand1 to hex(0, 2), aaNaval to hex(1, 3)))

        assertEquals(MovementRejection.WrongTerrain(aaLand1, hex(0, 3)), explain(world, aaLand1, hex(0, 3)))
        assertEquals(MovementRejection.WrongTerrain(aaLand1, hex(1, 1)), explain(world, aaLand1, hex(1, 1)))
        assertEquals(MovementRejection.WrongTerrain(aaNaval, hex(0, 2)), explain(world, aaNaval, hex(0, 2)))
    }

    @Test
    fun aircraftCannotEndOnALake() {
        val world = world(mapOf(aaAir to hex(0, 0)))

        assertEquals(MovementRejection.WrongTerrain(aaAir, hex(1, 1)), explain(world, aaAir, hex(1, 1)))
    }

    @Test
    fun aNationOutOfTheWarCannotEndInForeignTerritory() {
        val world = world(mapOf(rrLand to hex(4, 4)), side = Side.USSR)

        assertEquals(MovementRejection.ForbiddenTerritory(hex(5, 4)), explain(world, rrLand, hex(5, 4)))
    }

    @Test
    fun anOccupiedHexIsTheReasonBeforeTheDistance() {
        val world = world(mapOf(aaLand1 to hex(0, 0), aaLand2 to hex(4, 0)))

        assertEquals(MovementRejection.DestinationOccupied(hex(4, 0)), explain(world, aaLand1, hex(4, 0)))
    }

    @Test
    fun tooFarGivesTheCheapestCostAndTheAllowance() {
        val world = world(mapOf(aaAir to hex(0, 0)))

        assertEquals(MovementRejection.TooFar(14, 12), explain(world, aaAir, hex(8, 6)))
    }

    @Test
    fun passingOverOwnCountersDependsOnTheRules() {
        val placed = mapOf(aaLand1 to hex(0, 0), aaLand2 to hex(0, 1))

        // Classic: around the lake and across the river, 1 + 2 + 1 + 1 + 1.
        assertEquals(MovementRejection.TooFar(6, 5), explain(world(placed, MovementWorld.classic), aaLand1, hex(0, 2)))
        assertNull(explain(world(placed, MovementWorld.advanced), aaLand1, hex(0, 2)))
    }

    @Test
    fun anEnemyZoneOfControlThatClosesEveryRouteMakesTheHexUnreachable() {
        val world = world(mapOf(aaLand1 to hex(0, 0), bbLand to hex(0, 1)))

        assertEquals(MovementRejection.Unreachable(hex(2, 0)), explain(world, aaLand1, hex(2, 0)))
    }

    @Test
    fun aLandCounterCannotReachTheOtherShoreWithoutABridge() {
        val world = world(mapOf(aaLand1 to hex(4, 2)))

        assertEquals(MovementRejection.Unreachable(hex(3, 4)), explain(world, aaLand1, hex(3, 4)))
    }

    @Test
    fun theStartingHexIsNotADestination() {
        val world = world(mapOf(aaLand1 to hex(0, 0)))

        assertEquals(MovementRejection.Unreachable(hex(0, 0)), explain(world, aaLand1, hex(0, 0)))
    }

    @Test
    fun explainIsNullExactlyForTheReachableHexesInBothRulesets() {
        val positions =
            listOf(
                mapOf(aaLand1 to hex(0, 0), aaLand2 to hex(0, 1)),
                mapOf(aaLand1 to hex(2, 1), bbLand to hex(5, 1)),
                mapOf(aaLand1 to hex(4, 1), bbLand to hex(5, 1), aaLand2 to hex(3, 0)),
                mapOf(aaNaval to hex(0, 3), bbLand to hex(5, 2), bbNaval to hex(7, 3)),
                mapOf(aaAir to hex(1, 0), bbLand to hex(2, 1), aaLand1 to hex(3, 1)),
                mapOf(aaLand1 to hex(1, 2), bbNaval to hex(3, 3), nnLand to hex(5, 4)),
                mapOf(aaLand1 to hex(4, 2), aaNaval to MovementWorld.STRAIT),
            )
        for (rules in presets) {
            for (placed in positions) {
                val world = world(placed, rules)
                for (counter in placed.keys.filter { it.value.startsWith(AA.value) }) {
                    val reach = Movement.reachable(world.first, world.second, counter)
                    for (hex in world.first.map.hexes
                        .map { it.coord }) {
                        val reason = explain(world, counter, hex)
                        val reachable = reach != null && hex in reach

                        assertEquals(reachable, reason == null, "$counter to $hex with $placed: $reason")
                    }
                }
            }
        }
    }
}

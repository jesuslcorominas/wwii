package com.jesuslcorominas.mesademando.core.movement

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.TurnPosition
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Movement on the real Europe 1939 board with both real presets: rivers, mountains, straits and coasts
 * of `data/maps/europe-1939.json`, and the speed of the reach of a whole side with the real deployment.
 */
class Europe1939MovementTest {
    private val dataDir = File(requireNotNull(System.getProperty("wwii.dataDir")) { "wwii.dataDir is not set" })
    private val map = MapJson.decode(File(dataDir, "maps/europe-1939.json").readText())
    private val catalog = CatalogJson.decode(File(dataDir, "catalogs/europe-1939.json").readText())
    private val setup = SetupJson.decode(File(dataDir, "setup/europe-1939.json").readText(), catalog)

    private val german = CounterId("DEU-L01")
    private val germanFleet = CounterId("DEU-N01")

    private fun context(preset: RulesPreset) = GameContext(map, catalog, setup, StandardRuleset(preset.config))

    /** Turn 1, movement of the Axis, with only [placed] on the board. */
    private fun state(
        context: GameContext,
        placed: Map<CounterId, HexCoord>,
    ): GameState {
        val start = GameEngine(context).start(seed = 1939)
        return start.copy(
            position = TurnPosition(1, Side.AXIS, StandardRuleset.MOVEMENT),
            turnOrder = listOf(Side.AXIS, Side.USSR, Side.WESTERN_ALLIES),
            counters =
                start.counters.mapValues { (id, _) ->
                    placed[id]?.let { CounterLocation.OnMap(it) }
                        ?: CounterLocation.Reserve
                },
        )
    }

    private fun isLand(coord: HexCoord) = map.hex(coord)?.terrain == Terrain.LAND

    @Test
    fun crossingARealRiverCostsOneMore() {
        val river = map.rivers.first { edge -> listOf(edge.first, edge.second).none { map.hex(it)!!.mountain } }
        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            val state = state(context, mapOf(german to river.first))

            val result =
                GameEngine(
                    context,
                ).apply(state, GameAction.MoveCounter(Side.AXIS, german, listOf(river.second)))

            val moved =
                assertIs<ActionResult.Applied>(
                    result,
                ).events.filterIsInstance<MovementEvent.CounterMoved>().single()
            assertEquals(2, moved.cost, preset.id)
        }
    }

    @Test
    fun realMountainsCostWhatEachPresetSays() {
        val (from, mountain) =
            map.hexes
                .filter { it.mountain }
                .firstNotNullOf { hex ->
                    hex.coord
                        .neighbors()
                        .firstOrNull { isLand(it) && !map.hex(it)!!.mountain && !map.hasRiver(it, hex.coord) }
                        ?.let { it to hex.coord }
                }
        for ((preset, expected) in listOf(Europe1939Rulesets.classic to 2, Europe1939Rulesets.advanced to 2)) {
            val context = context(preset)

            val reach = Movement.reachable(context, state(context, mapOf(german to from)), german)!!

            assertEquals(expected, reach.destinations.getValue(mountain).cost, preset.id)
        }
    }

    @Test
    fun noLandCounterWalksAcrossARealStraitWhileShipsSailThrough() {
        val straits = map.hexes.filter { it.strait != null }
        assertEquals(8, straits.size)
        for (strait in straits) {
            val (shoreA, shoreB) = map.straitShores(strait.coord)!!
            val context = context(Europe1939Rulesets.classic)
            val state = state(context, mapOf(german to shoreA))

            val reach = Movement.reachable(context, state, german)!!
            val result =
                GameEngine(
                    context,
                ).apply(state, GameAction.MoveCounter(Side.AXIS, german, listOf(strait.coord)))

            // Some shores are also joined by land (Kerch, around the Sea of Azov): then the path goes round.
            val path = reach.pathTo(shoreB)
            assertTrue(path == null || path.all(::isLand), "strait ${strait.coord}: $path")
            assertEquals(
                MovementRejection.WrongTerrain(german, strait.coord),
                assertIs<ActionResult.Rejected>(result).reason,
            )
            val sea = strait.coord.neighbors().first { map.hex(it)?.terrain == Terrain.SEA }
            val fleet = Movement.reachable(context, state(context, mapOf(germanFleet to sea)), germanFleet)!!
            assertTrue(strait.coord in fleet, "strait ${strait.coord}")
        }
    }

    @Test
    fun shipsStayAtSeaAlongTheRealCoast() {
        val context = context(Europe1939Rulesets.classic)
        val coast = map.hexesOf(TerritoryId("DEU")).first { map.isCoastal(it) }
        val sea = coast.neighbors().first { map.hex(it)?.terrain == Terrain.SEA }

        val reach = Movement.reachable(context, state(context, mapOf(germanFleet to sea)), germanFleet)!!

        assertTrue(reach.destinations.isNotEmpty())
        assertTrue(reach.destinations.keys.all { map.hex(it)!!.terrain == Terrain.SEA })
        assertTrue(reach.destinations.values.all { it.cost <= 8 })
    }

    // --- Nations out of the war ---

    @Test
    fun aNationOutOfTheWarCannotEnterAlliedTerritory() {
        val sun = NationId("SUN")
        val soviet = CounterId.of(sun, CounterType.LAND, 1)
        val poland = map.hexesOf(TerritoryId("POL")).toSet()
        val (from, into) =
            map
                .hexesOf(TerritoryId("SUN"))
                .filter { isLand(it) && !map.hex(it)!!.mountain }
                .firstNotNullOf { hex ->
                    hex
                        .neighbors()
                        .firstOrNull { it in poland && isLand(it) && !map.hex(it)!!.mountain && !map.hasRiver(hex, it) }
                        ?.let { hex to it }
                }
        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            val engine = GameEngine(context)
            val outOfWar =
                state(context, mapOf(soviet to from)).copy(
                    position = TurnPosition(1, Side.USSR, StandardRuleset.MOVEMENT),
                )
            assertTrue(!outOfWar.isAtWar(sun), preset.id)

            val rejected = engine.apply(outOfWar, GameAction.MoveCounter(Side.USSR, soviet, listOf(into)))
            assertEquals(MovementRejection.ForbiddenTerritory(into), assertIs<ActionResult.Rejected>(rejected).reason)
            val reach = Movement.reachable(context, outOfWar, soviet)!!
            assertTrue(reach.destinations.keys.none { it in poland }, preset.id)

            val atWar = outOfWar.withNation(sun, outOfWar.nations.getValue(sun).copy(atWar = true))
            assertIs<ActionResult.Applied>(
                engine.apply(atWar, GameAction.MoveCounter(Side.USSR, soviet, listOf(into))),
                preset.id,
            )
        }
    }

    @Test
    fun anAircraftOutOfTheWarMayFlyOverAlliedTerritoryAndEndInItsOwn() {
        val sun = NationId("SUN")
        val aircraft = CounterId.of(sun, CounterType.AIR, 1)
        val soviet = map.hexesOf(TerritoryId("SUN")).filter(::isLand).toSet()
        val poland = map.hexesOf(TerritoryId("POL")).filter(::isLand).toSet()
        // A soviet hex, a polish one next to it and another soviet hex next to the polish one.
        val (from, over, back) =
            soviet.sorted().firstNotNullOf { start ->
                start.neighbors().filter { it in poland }.firstNotNullOfOrNull { middle ->
                    middle
                        .neighbors()
                        .firstOrNull { it in soviet && it != start }
                        ?.let { Triple(start, middle, it) }
                }
            }
        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            val engine = GameEngine(context)
            val outOfWar =
                state(context, mapOf(aircraft to from)).copy(
                    position = TurnPosition(1, Side.USSR, StandardRuleset.MOVEMENT),
                )
            assertTrue(!outOfWar.isAtWar(sun), preset.id)

            val flown = engine.apply(outOfWar, GameAction.MoveCounter(Side.USSR, aircraft, listOf(over, back)))
            assertEquals(
                CounterLocation.OnMap(back),
                assertIs<ActionResult.Applied>(flown, preset.id).state.locationOf(aircraft),
                preset.id,
            )
            assertTrue(!assertIs<ActionResult.Applied>(flown).state.isAtWar(sun), preset.id)

            val landed = engine.apply(outOfWar, GameAction.MoveCounter(Side.USSR, aircraft, listOf(over)))
            assertEquals(MovementRejection.ForbiddenTerritory(over), assertIs<ActionResult.Rejected>(landed).reason)
            val reach = Movement.reachable(context, outOfWar, aircraft)!!
            assertTrue(back in reach.destinations, preset.id)
            assertTrue(reach.destinations.keys.none { it in poland }, preset.id)

            val atWar = outOfWar.withNation(sun, outOfWar.nations.getValue(sun).copy(atWar = true))
            assertIs<ActionResult.Applied>(
                engine.apply(atWar, GameAction.MoveCounter(Side.USSR, aircraft, listOf(over))),
                preset.id,
            )
        }
    }

    // --- Speed ---

    /**
     * Every counter of the real catalog on the board, one per hex: land counters on land of their deployment
     * territory (or of their nation), ships on the sea next to it, aircraft on an airport of it if one is free.
     */
    private fun deployed(context: GameContext): GameState {
        val start = GameEngine(context).start(seed = 1939)
        val taken = HashSet<HexCoord>()
        val placed = HashMap<CounterId, HexCoord>()
        for (counter in catalog.counters.sortedBy { it.id.value }) {
            val territory = (start.locationOf(counter.id) as? CounterLocation.PendingDeployment)?.territory
            val land =
                territory?.let { map.hexesOf(it) }
                    ?: map.territoriesOf(counter.nation).flatMap { map.hexesOf(it.id) }
            val candidates =
                when (counter.type) {
                    CounterType.LAND -> land
                    CounterType.AIR -> land.filter { map.hex(it)!!.hasAirport } + land
                    CounterType.NAVAL ->
                        land
                            .flatMap { coord ->
                                coord.neighbors().filter { map.hex(it)?.terrain == Terrain.SEA }
                            }.distinct()
                }
            val hex = candidates.firstOrNull { it !in taken } ?: continue
            taken += hex
            placed[counter.id] = hex
        }
        return state(context, placed)
    }

    @Test
    fun reachOfAWholeSideIsFastEnoughForAPhone() {
        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            val state = deployed(context)
            val onBoard = state.counters.values.count { it is CounterLocation.OnMap }
            assertTrue(onBoard > 120, "only $onBoard counters on the board")

            for (side in listOf(Side.AXIS, Side.WESTERN_ALLIES, Side.USSR)) {
                repeat(WARM_UP) { Movement.reachableForSide(context, state, side) }
                val times =
                    (1..RUNS)
                        .map {
                            val start = System.nanoTime()
                            Movement.reachableForSide(context, state, side)
                            System.nanoTime() - start
                        }.sorted()
                val median = times[RUNS / 2] / NANOS_PER_MILLI
                val counters = Movement.reachableForSide(context, state, side).size
                println("Reach of $side with ${preset.id}: $counters counters, median %.2f ms".format(median))
                assertTrue(median < BUDGET_MS, "$side with ${preset.id}: median $median ms")
            }
        }
    }

    private companion object {
        const val WARM_UP = 50
        const val RUNS = 51
        const val NANOS_PER_MILLI = 1_000_000.0

        /** JVM budget with margin for the 50 ms a phone may take. */
        const val BUDGET_MS = 20.0
    }
}

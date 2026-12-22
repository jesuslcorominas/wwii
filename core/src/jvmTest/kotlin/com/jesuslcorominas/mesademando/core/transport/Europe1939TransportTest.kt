package com.jesuslcorominas.mesademando.core.transport

import com.jesuslcorominas.mesademando.core.catalog.CounterId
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
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.movement.MovementRejection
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

/** Transport on the real Europe 1939 board with both real presets: its straits and its coasts. */
class Europe1939TransportTest {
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

    @Test
    fun aGermanFleetBridgesEveryRealStraitInTheAdvancedRulesOnly() {
        val straits = map.hexes.filter { it.strait != null }
        assertEquals(8, straits.size)
        var crossed = 0
        for (strait in straits) {
            val (shoreA, shoreB) = map.straitShores(strait.coord)!!
            val placed = mapOf(german to shoreA, germanFleet to strait.coord)
            val move = GameAction.MoveCounter(Side.AXIS, german, listOf(shoreB))

            val classic = context(Europe1939Rulesets.classic)
            assertEquals(
                ActionResult.Rejected(MovementRejection.NotAdjacent(shoreA, shoreB)),
                GameEngine(classic).apply(state(classic, placed), move),
                "${strait.coord}",
            )

            val advanced = context(Europe1939Rulesets.advanced)
            when (val result = GameEngine(advanced).apply(state(advanced, placed), move)) {
                is ActionResult.Applied -> {
                    crossed++
                    assertTrue(result.events.any { it is TransportEvent.StraitCrossed }, "${strait.coord}")
                    assertEquals(1, result.state.transport.crossingsOf(germanFleet))
                }
                // A shore in a nation Germany may not enter yet is closed by the diplomacy, not by the bridge.
                is ActionResult.Rejected -> assertEquals(MovementRejection.ForbiddenTerritory(shoreB), result.reason)
            }
        }
        assertTrue(crossed > 0, "no real strait could be crossed")
    }

    @Test
    fun aGermanFleetCarriesALandCounterAlongTheRealCoast() {
        val germany = NationId("DEU")
        val isGerman = { coord: HexCoord ->
            map.hex(coord)?.terrain == Terrain.LAND && map.territoryAt(coord)?.nation == germany
        }
        val (sea, shores) =
            map.hexes
                .filter { it.terrain == Terrain.SEA }
                .map { hex -> hex.coord to hex.coord.neighbors().filter(isGerman) }
                .first { it.second.size >= 2 }
        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            val engine = GameEngine(context)
            var state = state(context, mapOf(german to shores[0], germanFleet to sea))

            state =
                assertIs<ActionResult.Applied>(
                    engine.apply(state, GameAction.Embark(Side.AXIS, german, germanFleet)),
                ).state
            assertTrue(shores[1] in Transport.landingOptions(context, state, german), preset.id)
            state =
                assertIs<ActionResult.Applied>(
                    engine.apply(state, GameAction.Disembark(Side.AXIS, german, shores[1])),
                ).state

            assertEquals(CounterLocation.OnMap(shores[1]), state.locationOf(german), preset.id)
        }
    }
}

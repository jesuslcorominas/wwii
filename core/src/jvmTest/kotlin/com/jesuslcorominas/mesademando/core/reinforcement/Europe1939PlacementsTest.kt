package com.jesuslcorominas.wwii.core.reinforcement

import com.jesuslcorominas.wwii.core.catalog.CounterId
import com.jesuslcorominas.wwii.core.catalog.CounterType
import com.jesuslcorominas.wwii.core.catalog.json.CatalogJson
import com.jesuslcorominas.wwii.core.game.ActionResult
import com.jesuslcorominas.wwii.core.game.CounterLocation
import com.jesuslcorominas.wwii.core.game.GameAction
import com.jesuslcorominas.wwii.core.game.GameContext
import com.jesuslcorominas.wwii.core.game.GameEngine
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.core.game.StandardRuleset
import com.jesuslcorominas.wwii.core.game.TurnPosition
import com.jesuslcorominas.wwii.core.game.withDeploymentPlaced
import com.jesuslcorominas.wwii.core.map.CityId
import com.jesuslcorominas.wwii.core.map.json.MapJson
import com.jesuslcorominas.wwii.core.nation.NationId
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.wwii.core.ruleset.RulesPreset
import com.jesuslcorominas.wwii.core.setup.json.SetupJson
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * [StandardRuleset.placements] on the real Europe 1939 data: what it offers is exactly what the engine accepts,
 * in the deployment and in the reinforcements, for both presets.
 */
class Europe1939PlacementsTest {
    private val dataDir = File(requireNotNull(System.getProperty("wwii.dataDir")) { "wwii.dataDir is not set" })
    private val map = MapJson.decode(File(dataDir, "maps/europe-1939.json").readText())
    private val catalog = CatalogJson.decode(File(dataDir, "catalogs/europe-1939.json").readText())
    private val setup = SetupJson.decode(File(dataDir, "setup/europe-1939.json").readText(), catalog)

    private fun context(preset: RulesPreset) = GameContext(map, catalog, setup, StandardRuleset(preset.config))

    private fun cityHex(city: String) = requireNotNull(map.cityHex(CityId(city)))

    @Test
    fun theDeploymentOffersEveryPendingCounterOfTheActiveSideOnly() {
        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            val start = GameEngine(context).start(seed = 1939)

            val offered = context.ruleset.placements(context, start)

            val pending =
                start.counters
                    .filter { (id, location) ->
                        location is CounterLocation.PendingDeployment &&
                            start.sideOfOrNull(context.counter(id)!!.nation) == start.activeSide
                    }.keys
            assertTrue(offered.isNotEmpty(), preset.id)
            assertEquals(pending, offered.keys, preset.id)
        }
    }

    @Test
    fun everyPlacementOfferedInTheDeploymentIsAccepted() {
        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            val start = GameEngine(context).start(seed = 1939)

            assertAllAccepted(context, start, preset.id)
        }
    }

    @Test
    fun everyReinforcementOfferedIsAccepted() {
        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            val state = reinforcingWithSomething(context, preset)

            val offered = context.ruleset.placements(context, state)

            assertEquals(
                Reinforcements.available(context, state).filter { it in offered }.toSet(),
                offered.keys,
                preset.id,
            )
            assertAllAccepted(context, state, preset.id)
        }
    }

    @Test
    fun anIllegalHexIsNotOfferedAndTheEngineRejectsIt() {
        val context = context(Europe1939Rulesets.classic)
        val start = GameEngine(context).start(seed = 1939)
        val german = CounterId.of(NationId("DEU"), CounterType.LAND, 1)
        val rome = cityHex("rome")

        val offered = assertNotNull(context.ruleset.placements(context, start)[german])

        assertTrue(cityHex("berlin") in offered)
        assertFalse(rome in offered)
        assertEquals(
            ActionResult.Rejected(ReinforcementRejection.IllegalHex(german, rome)),
            GameEngine(context).apply(start, GameAction.PlaceCounter(Side.AXIS, german, rome)),
        )
    }

    @Test
    fun aReinforcementHexNotOfferedIsRejected() {
        val context = context(Europe1939Rulesets.classic)
        val state = reinforcingWithSomething(context, Europe1939Rulesets.classic)
        val (counter, hexes) =
            context.ruleset
                .placements(context, state)
                .entries
                .first()
        val outside = map.hexes.map { it.coord }.first { it !in hexes }

        val result = GameEngine(context).apply(state, GameAction.PlaceCounter(state.activeSide, counter, outside))

        assertEquals(ActionResult.Rejected(ReinforcementRejection.IllegalHex(counter, outside)), result)
    }

    @Test
    fun aPhaseWithoutPlacementsOffersNothing() {
        val context = context(Europe1939Rulesets.classic)
        val placed = GameEngine(context).withDeploymentPlaced(GameEngine(context).start(seed = 1939))
        val moving = placed.copy(position = TurnPosition(1, Side.AXIS, StandardRuleset.MOVEMENT))

        assertEquals(emptyMap(), context.ruleset.placements(context, moving))
    }

    /** Applies every pair offered in [state], one at a time from [state], and checks the engine accepts it. */
    private fun assertAllAccepted(
        context: GameContext,
        state: GameState,
        message: String,
    ) {
        val engine = GameEngine(context)
        for ((counter, hexes) in context.ruleset.placements(context, state)) {
            assertTrue(hexes.isNotEmpty(), "$message: $counter")
            for (hex in hexes) {
                val result = engine.apply(state, GameAction.PlaceCounter(state.activeSide, counter, hex))
                val applied = assertIs<ActionResult.Applied>(result, "$message: $counter on $hex")
                assertEquals(CounterLocation.OnMap(hex), applied.state.locationOf(counter), "$message: $counter")
            }
        }
    }

    /** The deployment placed and the game in the reinforcement phase of the first side and turn that gets some. */
    private fun reinforcingWithSomething(
        context: GameContext,
        preset: RulesPreset,
    ): GameState {
        val engine = GameEngine(context)
        val placed = engine.withDeploymentPlaced(engine.start(seed = 1939))
        for (turn in 1..setup.lastTurn) {
            val order =
                preset.config.turnOrder
                    .ruleFor(turn)
                    .sides
            for (side in order) {
                val state =
                    placed.copy(position = TurnPosition(turn, side, StandardRuleset.REINFORCEMENTS), turnOrder = order)
                if (context.ruleset.placements(context, state).isNotEmpty()) return state
            }
        }
        error("No side gets reinforcements in ${preset.id}")
    }
}

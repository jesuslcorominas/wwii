package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Both real presets played on the real Europe 1939 data in `data/`. */
class Europe1939RulesetTest {
    private val dataDir = File(requireNotNull(System.getProperty("wwii.dataDir")) { "wwii.dataDir is not set" })
    private val map = MapJson.decode(File(dataDir, "maps/europe-1939.json").readText())
    private val catalog = CatalogJson.decode(File(dataDir, "catalogs/europe-1939.json").readText())
    private val setup = SetupJson.decode(File(dataDir, "setup/europe-1939.json").readText(), catalog)

    private fun engine(preset: RulesPreset) =
        GameEngine(GameContext(map, catalog, setup, StandardRuleset(preset.config)))

    @Test
    fun theUssrStartsOutOfTheWarWithBothPresets() {
        for (preset in Europe1939Rulesets.all) {
            val start = engine(preset).start(seed = 1939)

            assertFalse(start.isAtWar(NationId("SUN")), preset.id)
            assertTrue(start.isAtWar(NationId("DEU")), preset.id)
            assertTrue(start.isAtWar(NationId("GBR")), preset.id)
            assertFalse(start.isAtWar(NationId("ESP")), preset.id)
            assertEquals(preset.config, start.rules, preset.id)
        }
    }

    @Test
    fun presetsAgreeOnTheInitialStateButTheRulesAndTheDeferredDeployment() {
        val classic = engine(Europe1939Rulesets.classic).start(seed = 1939)
        val advanced = engine(Europe1939Rulesets.advanced).start(seed = 1939)

        // The advanced preset defers the deployment of the minor allies of the axis: it starts in the reserve.
        val deferred = listOf("BGR", "FIN", "HUN", "ROU").map(::NationId).toSet()
        val inReserve =
            classic.counters.mapValues { (id, location) ->
                if (catalog.counters.first { it.id == id }.nation in deferred) CounterLocation.Reserve else location
            }
        assertEquals(classic.copy(counters = inReserve), advanced.copy(rules = classic.rules))
        assertEquals(TurnPosition(0, Side.AXIS, StandardRuleset.DEPLOYMENT), classic.position)
    }

    @Test
    fun onlyTheAdvancedPresetPlaysTheSpecialsOfTheSetup() {
        assertEquals(4, setup.specials.size)
        assertEquals(
            emptyList(),
            Europe1939Rulesets.classic.config.specials
                .activeSpecials(setup),
        )
        assertEquals(
            setup.specials,
            Europe1939Rulesets.advanced.config.specials
                .activeSpecials(setup),
        )
    }

    @Test
    fun theStateRoundTripsThroughJsonWithBothPresets() {
        for (preset in Europe1939Rulesets.all) {
            val start = engine(preset).start(seed = 1939)
            val text = GameJson.encodeState(start)

            assertEquals(start, GameJson.decodeState(text), preset.id)
            assertEquals(text, GameJson.encodeState(GameJson.decodeState(text)), preset.id)
        }
    }
}

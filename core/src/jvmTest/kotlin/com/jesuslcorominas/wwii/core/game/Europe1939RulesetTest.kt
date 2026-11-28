package com.jesuslcorominas.wwii.core.game

import com.jesuslcorominas.wwii.core.catalog.json.CatalogJson
import com.jesuslcorominas.wwii.core.game.json.GameJson
import com.jesuslcorominas.wwii.core.map.json.MapJson
import com.jesuslcorominas.wwii.core.nation.NationId
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.ruleset.RulesPreset
import com.jesuslcorominas.wwii.core.setup.json.SetupJson
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Both presets over the real Europe 1939 data in `data/`. */
class Europe1939RulesetTest {
    private val dataDir = File(requireNotNull(System.getProperty("wwii.dataDir")) { "wwii.dataDir is not set" })
    private val map = MapJson.decode(File(dataDir, "maps/europe-1939.json").readText())
    private val catalog = CatalogJson.decode(File(dataDir, "catalogs/europe-1939.json").readText())
    private val setup = SetupJson.decode(File(dataDir, "setup/europe-1939.json").readText(), catalog)

    private fun engine(preset: RulesPreset) =
        GameEngine(GameContext(map, catalog, setup, StandardRuleset(preset.config)))

    @Test
    fun theUssrStartsOutOfTheWarWithBothPresets() {
        for (preset in RulesPreset.entries) {
            val start = engine(preset).start(seed = 1939)

            assertFalse(start.isAtWar(NationId("SUN")), "$preset")
            assertTrue(start.isAtWar(NationId("DEU")), "$preset")
            assertTrue(start.isAtWar(NationId("GBR")), "$preset")
            assertFalse(start.isAtWar(NationId("ESP")), "$preset")
            assertEquals(preset.config, start.rules, "$preset")
        }
    }

    @Test
    fun presetsAgreeOnTheInitialStateButTheRules() {
        val classic = engine(RulesPreset.CLASSIC).start(seed = 1939)
        val advanced = engine(RulesPreset.ADVANCED).start(seed = 1939)

        assertEquals(classic, advanced.copy(rules = classic.rules))
        assertEquals(TurnPosition(0, Side.AXIS, StandardRuleset.DEPLOYMENT), classic.position)
    }

    @Test
    fun everyCityOfTheAdvancedVictoryIsOnTheMap() {
        val cities =
            RulesPreset.ADVANCED.config.cityVictory.conditions
                .flatMap { it.cities }
                .toSet()

        assertEquals(36, cities.size)
        assertEquals(emptyList(), cities.filter { map.cityHex(it) == null })
    }

    @Test
    fun onlyTheAdvancedPresetPlaysTheSpecialsOfTheSetup() {
        val expected = mapOf(RulesPreset.CLASSIC to emptyList(), RulesPreset.ADVANCED to setup.specials)

        for ((preset, specials) in expected) {
            assertEquals(specials, preset.config.specials.activeSpecials(setup), "$preset")
        }
        assertEquals(4, setup.specials.size)
    }

    @Test
    fun theStateRoundTripsThroughJsonWithBothPresets() {
        for (preset in RulesPreset.entries) {
            val start = engine(preset).start(seed = 1939)
            val text = GameJson.encodeState(start)

            assertEquals(start, GameJson.decodeState(text), "$preset")
            assertEquals(text, GameJson.encodeState(GameJson.decodeState(text)), "$preset")
        }
    }
}

package com.jesuslcorominas.mesademando.core.setup

import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.mesademando.core.ruleset.RulesContextValidator
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** Integrity of the test scenario in `data-test/setup/prueba-frente-oeste.json` against the real data. */
class TestScenarioSetupTest {
    private val dataDir = File(requireNotNull(System.getProperty("wwii.dataDir")) { "wwii.dataDir is not set" })
    private val catalog = CatalogJson.decode(File(dataDir, "catalogs/europe-1939.json").readText())
    private val map = MapJson.decode(File(dataDir, "maps/europe-1939.json").readText())
    private val testDataDir =
        File(requireNotNull(System.getProperty("wwii.testDataDir")) { "wwii.testDataDir is not set" })
    private val setup = SetupJson.decode(File(testDataDir, "setup/prueba-frente-oeste.json").readText(), catalog)

    @Test
    fun isAShortScenarioOnPartOfTheMap() {
        assertEquals(3, setup.firstTurn)
        assertEquals(5, setup.lastTurn)
        assertNotNull(setup.region)
        assertNotNull(setup.activeNations)
        assertNotNull(setup.victory)
    }

    @Test
    fun fitsTheMapAndBothRulesets() {
        assertEquals(emptyList(), SetupMapValidator.validate(setup, catalog, map))
        for (preset in Europe1939Rulesets.all) {
            assertEquals(emptyList(), RulesContextValidator.validate(preset.config, catalog, map, setup), preset.id)
        }
    }
}

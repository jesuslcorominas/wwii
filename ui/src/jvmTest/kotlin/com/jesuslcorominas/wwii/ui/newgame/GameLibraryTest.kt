package com.jesuslcorominas.wwii.ui.newgame

import com.jesuslcorominas.wwii.core.ruleset.RulesPreset
import com.jesuslcorominas.wwii.core.ruleset.json.RulesJson
import com.jesuslcorominas.wwii.ui.TestData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class GameLibraryTest {
    private val documents = TestData.documents()

    @Test
    fun everyRulesetOfTheDataGivesItsOrder() {
        // The default puts a preset last: the data set their order themselves, so it never decides it.
        for (text in documents.rulesets) {
            val preset = RulesJson.decode(text)
            assertNotEquals(RulesPreset.LAST, preset.order, preset.id)
        }
    }

    @Test
    fun thePresetsOfTheDataKeepTheirOrder() {
        val presets =
            GameLibrary
                .of(documents)
                .setups
                .first { it.setup.id == CAMPAIGN }
                .presets

        assertEquals(listOf("europe-1939-classic", "europe-1939-advanced"), presets.map { it.id })
    }

    @Test
    fun aPresetWithoutOrderGoesAfterThoseWithOne() {
        // A copy of the first preset of the data with another id and no order, placed first among the files.
        val source = RulesJson.decode(documents.rulesets.first())
        val unordered = RulesJson.encode(RulesPreset("test-unordered", "Unordered", source.config))
        val library = GameLibrary.of(documents.copy(rulesets = listOf(unordered) + documents.rulesets))

        val ids =
            library.setups
                .first { it.setup.id == CAMPAIGN }
                .presets
                .map { it.id }

        assertEquals("test-unordered", ids.last())
        assertEquals(listOf("europe-1939-classic", "europe-1939-advanced"), ids.dropLast(1))
    }

    @Test
    fun theTestScenarioIsOfferedWithBothRulesets() {
        val scenario =
            GameLibrary
                .of(
                    TestData.withTestScenario(),
                ).setups
                .first { it.setup.id == TestData.TEST_SCENARIO }

        assertEquals(listOf("europe-1939-classic", "europe-1939-advanced"), scenario.presets.map { it.id })
    }

    private companion object {
        const val CAMPAIGN = "europe-1939"
    }
}

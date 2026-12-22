package com.jesuslcorominas.mesademando.ui.newgame

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.setup.GameSetup
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.components.setupFacts
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.settings.effectiveCode
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** «Nueva partida» with the test scenario: only the sides that play it, and its length and period. */
class ScenarioNewGameTest {
    private val library by lazy { GameLibrary.of(TestData.withTestScenario()) }
    private val campaign get() = library.setups.first { it.setup.id == "europe-1939" }
    private val scenario get() = library.setups.first { it.setup.id == "prueba-frente-oeste" }

    @AfterTest
    fun restoreLanguage() {
        applyAppLocale(AppLanguage.SPANISH.effectiveCode(""))
    }

    @Test
    fun onlyTheSidesThatPlayTheScenarioGetASeat() {
        assertEquals(listOf(Side.AXIS, Side.WESTERN_ALLIES), scenario.sides)

        val model = NewGameModel.initial(library).selectSetup(scenario.setup.id)
        assertEquals(setOf(Side.AXIS, Side.WESTERN_ALLIES), model.seats.keys)
        val session = model.start(seed = 3)
        assertEquals(listOf(Side.AXIS, Side.WESTERN_ALLIES), session.sides)
        assertEquals(
            setOf(Side.AXIS, Side.WESTERN_ALLIES),
            session.seats.seats.values
                .flatten()
                .toSet(),
        )
    }

    @Test
    fun theCampaignKeepsEverySide() {
        assertEquals(listOf(Side.AXIS, Side.WESTERN_ALLIES, Side.USSR), campaign.sides)
        assertEquals(campaign.sides.toSet(), NewGameModel.initial(library).seats.keys)
    }

    @Test
    fun theChosenSetupBringsTheDescriptionOfItsData() {
        val text = "Un texto de contexto."
        val described = TestData.testScenario.replace("\"lastTurn\"", "\"description\": \"$text\", \"lastTurn\"")
        val documents = TestData.documents().let { it.copy(setups = it.setups + described) }
        val model = NewGameModel.initial(GameLibrary.of(documents))

        assertEquals(text, describedSetup(model, TestData.TEST_SCENARIO))
        // A setup without one gives none, so «Nueva partida» draws nothing for it.
        assertNull(describedSetup(model, "europe-1939"))
    }

    private fun describedSetup(
        model: NewGameModel,
        id: String,
    ): String? =
        model
            .selectSetup(id)
            .setup.setup.description

    @Test
    fun eachSetupGivesItsTurnsAndItsPeriodWithMonths() {
        assertEquals("3 turnos · may 1940 – abr 1941", factsOf(scenario.setup, AppLanguage.SPANISH))
        assertEquals("18 turnos · sep 1939 – ago 1945", factsOf(campaign.setup, AppLanguage.SPANISH))
        assertEquals("3 turns · May 1940 – Apr 1941", factsOf(scenario.setup, AppLanguage.ENGLISH))
    }

    private fun factsOf(
        setup: GameSetup,
        language: AppLanguage,
    ): String {
        applyAppLocale(language.effectiveCode(""))
        var text = ""
        ImageComposeScene(100, 100, Density(1f)) { text = setupFacts(setup) }.use { it.render() }
        return text
    }
}

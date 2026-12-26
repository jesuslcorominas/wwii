package com.jesuslcorominas.mesademando.ui.game.hud

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.ruleset.AfterLastTurn
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.click
import com.jesuslcorominas.mesademando.ui.components.VictoryGoalsText
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.node
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.settle
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** «How to win» in the objectives panel: the same as in the new game screen, on demand. */
class HowToWinPanelTest {
    private val library = GameLibrary.of(TestData.withTestScenario())

    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    private fun <T> panel(
        model: NewGameModel,
        turn: Int? = null,
        read: (ImageComposeScene) -> T,
    ): T {
        val session = model.start(seed = 3)
        val start = AutoDeployment.start(session.context, seed = 3)
        val state = turn?.let { start.copy(position = start.position.copy(turn = it)) } ?: start
        val summary = ObjectivesSummary.of(session.context, state, session.sides)
        return composed(AppLanguage.SPANISH, content = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ObjectivesPanel(summary, session.context, onCity = {}, onClose = {})
            }
        }, read = read)
    }

    @Test
    fun itOpensAndClosesWithTheSameWordsAsNewGame() {
        for (setup in library.setups) {
            val model = NewGameModel.initial(library, setup.setup.id)
            val told =
                composed(
                    AppLanguage.SPANISH,
                    content = { VictoryGoalsText(model.victoryGoals(), setup.map, setup.catalog) },
                ) {
                    it.labels()
                }
            panel(model) { scene ->
                val folded = scene.labels()
                assertFalse(told.first() in folded, setup.setup.id)
                scene.node("Cómo se gana")!!.click()
                scene.settle()
                val open = scene.labels()
                assertEquals(told, open.drop(open.indexOf(told.first())).take(told.size), setup.setup.id)
                scene.node("Cómo se gana")!!.click()
                scene.settle()
                assertEquals(folded, scene.labels())
            }
        }
    }

    @Test
    fun theTurnTellsWhatHappensAfterTheLastOne() {
        val draw = NewGameModel.initial(library).selectAfterLastTurn(AfterLastTurn.DRAW)
        val keep = draw.selectAfterLastTurn(AfterLastTurn.KEEP_PLAYING)
        val last = draw.setup.setup.lastTurn

        panel(draw, turn = 2) {
            assertTrue("Turno 2 de $last. Si nadie vence al acabar el turno $last, tablas." in it.labels())
        }
        panel(keep, turn = 2) {
            assertTrue("Turno 2 de $last. Si nadie vence al acabar el turno $last, la guerra sigue." in it.labels())
        }
        panel(keep, turn = last + 2) {
            assertTrue("Turno ${last + 2}, más allá del $last: se juega hasta que alguien venza." in it.labels())
        }
    }
}

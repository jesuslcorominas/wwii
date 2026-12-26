package com.jesuslcorominas.mesademando.ui.gameover

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.victory.Victory
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.layoutBounds
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.newgame.Seat
import com.jesuslcorominas.mesademando.ui.node
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.theme.PaperColors
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The front page of the end of the game: what is read on it, in which order, and that it can be read. */
class NewspaperFrontTest {
    private val library = GameLibrary.of(TestData.documents())
    private val session = NewGameModel.initial(library).start(seed = 11)
    private val hotseat =
        NewGameModel.initial(library).selectSeat(session.sides[1], Seat.Player(2)).start(seed = 11)
    private val won = GameResult.Won(listOf(Side.AXIS), VictoryReason.FORCE_RATIO, 7)

    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    private fun labels(of: GameSession): List<String> {
        val state = of.initialState.copy(result = won)
        val taken = Victory.objectiveCities(of.context, state).filter { state.controllerOf(it) == Side.AXIS }.take(1)
        val report = GameOverReport.of(of, state, taken)
        assertEquals(2, report.briefs.size)
        return composed(AppLanguage.SPANISH, content = { NewspaperFront(report) }) { it.labels() }
    }

    /** In the order of a screen reader; the drawing says nothing. */
    @Test
    fun itReadsFromTheNameToTheShortNews() {
        val read = labels(session)

        assertEquals(listOf("El Parte de Guerra", "Edición extraordinaria"), read.take(2))
        assertEquals(
            listOf(
                "VICTORIA",
                "El frente enemigo se ha hundido",
                "Sus últimas columnas se retiran y el camino queda abierto.",
            ),
            read.drop(3).take(3),
        )
        assertTrue(read[6].endsWith(" en los últimos combates."), "$read")
        assertTrue(read[7].startsWith("Al callar las armas, "), "$read")
        assertEquals(8, read.size)
    }

    @Test
    fun severalPeopleAtTheDeviceReadWhoWins() {
        val read = labels(hotseat)
        assertEquals("Eje", read[read.indexOf("VICTORIA") + 1])
    }

    @Test
    fun theActionsStayOnScreenWithTheLargestTextOfAPhone() {
        val state = session.initialState.copy(result = won)
        composed(
            AppLanguage.SPANISH,
            widthDp = 375,
            heightDp = HEIGHT_DP,
            textScalePercent = 130,
            content = {
                GameOverScreen(session, state, emptyList(), endings = null, onNewGame = {}, onMenu = {})
            },
        ) { scene ->
            for (action in listOf("Más información", "Nueva partida", "Menú")) {
                val bounds = scene.node(action)!!.layoutBounds
                assertTrue(bounds.top >= 0 && bounds.bottom <= HEIGHT_DP * 2, "$action at $bounds")
            }
        }
    }

    @Test
    fun theTwoLesserActionsShareARowUnlessTheTextIsTooLarge() {
        val state = session.initialState.copy(result = won)
        for ((scale, together) in listOf(100 to true, 130 to false)) {
            composed(
                AppLanguage.SPANISH,
                widthDp = 375,
                textScalePercent = scale,
                content = {
                    GameOverScreen(session, state, emptyList(), endings = null, onNewGame = {}, onMenu = {})
                },
            ) { scene ->
                val (more, menu) = listOf("Más información", "Menú").map { scene.node(it)!!.layoutBounds }
                assertEquals(together, more.top == menu.top, "at $scale %")
                assertEquals(more.width, menu.width)
            }
        }
    }

    @Test
    fun everythingWrittenOnPaperHasTheContrastOfAA() {
        for (ink in listOf(PaperColors.ink, PaperColors.fadedInk)) {
            assertTrue(contrast(ink, PaperColors.paper) >= AA, "$ink")
        }
    }

    private fun contrast(
        dark: Color,
        light: Color,
    ) = (light.luminance() + 0.05f) / (dark.luminance() + 0.05f)

    private companion object {
        /** A short phone. */
        const val HEIGHT_DP = 667
        const val AA = 4.5f
    }
}

package com.jesuslcorominas.mesademando.ui.game.hud

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsNode
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.BoardData
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.board.play.PlacementPhase
import com.jesuslcorominas.mesademando.ui.board.play.PlacementSelection
import com.jesuslcorominas.mesademando.ui.board.play.PlacementView
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.cutTexts
import com.jesuslcorominas.mesademando.ui.game.GameHud
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.layout
import com.jesuslcorominas.mesademando.ui.layoutBounds
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.newgame.Seat
import com.jesuslcorominas.mesademando.ui.node
import com.jesuslcorominas.mesademando.ui.nodes
import com.jesuslcorominas.mesademando.ui.save
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The tray of the placements in the whole game screen, with as many nations at once as the real campaign gives:
 * every nation shows whole with its number of counters, and the types of counter and the buttons stay in view in a
 * phone. The images are kept in `build/reports/placement-nations/` to look at.
 */
class PlacementNationsTest {
    private val outputDir = File("build/reports/placement-nations")

    /** A tray of [log] with [nations] nations, the most of its phase and side in the campaign. */
    private class Tray(
        val name: String,
        val session: GameSession,
        val log: PlayLog,
        val nations: Int,
    ) {
        val data: BoardData = runBlocking { BoardData.forGame(session.context) { RealData.read(it) } }

        /** What the tile of each nation says. */
        val labels: List<String> =
            view(log)!!.nations.map { "${log.context.catalog.nation(it.nation)!!.name} · ${it.count}" }
    }

    private fun campaign(preset: String): GameSession {
        val initial = NewGameModel.initial(GameLibrary.of(TestData.documents()), "europe-1939").selectPreset(preset)
        return initial.seats.keys
            .fold(initial) { model, side -> model.selectSeat(side, Seat.YOU) }
            .start(seed = 21)
    }

    private val deployments: List<Tray> by lazy {
        val session = campaign("europe-1939-classic")
        val trays = ArrayList<PlayLog>()
        var log = PlayLog.of(session.context, session.initialState)
        while (view(log) != null) {
            trays += log
            for (place in AutoDeployment.placeActive(log.context, log.state)) {
                log = (log.apply(place) as PlayLog.Step.Applied).log
            }
            log = (PhaseAdvance.advance(log) as PhaseAdvance.Outcome.Advanced).log
        }
        trays
            .filter { view(it)!!.nations.size == MOST_DEPLOYED }
            .map { Tray("deployment-${it.state.activeSide}", session, it, MOST_DEPLOYED) }
    }

    private val reinforcements: Tray by lazy {
        val session = campaign("europe-1939-advanced")
        var log = PlayLog.of(session.context, AutoDeployment.deploy(session.context, session.initialState))
        while (view(log)?.takeIf { it.phase == PlacementPhase.REINFORCEMENTS }?.nations?.size != MOST_REINFORCED) {
            log = (PhaseAdvance.advance(log) as PhaseAdvance.Outcome.Advanced).log
        }
        Tray("reinforcements", session, log, MOST_REINFORCED)
    }

    /** Shows each tray at [widthDp] × [heightDp] in both languages with the text at [scalePercent]. */
    private fun forEachTray(
        widthDp: Int,
        heightDp: Int,
        scalePercent: Int,
        check: ImageComposeScene.(tray: Tray, language: AppLanguage, case: String) -> Unit,
    ) {
        assertTrue(deployments.isNotEmpty(), "No deployment with $MOST_DEPLOYED nations")
        for (tray in deployments + reinforcements) {
            assertEquals(tray.nations, tray.labels.size)
            for (language in listOf(AppLanguage.SPANISH, AppLanguage.ENGLISH)) {
                val case = "${tray.name}-${language.name.lowercase()}-${widthDp}x$heightDp-$scalePercent"
                composed(language, widthDp, heightDp, scalePercent, {
                    GameHud(tray.data, tray.session, tray.log, compute = Dispatchers.Unconfined) {}
                }) { scene ->
                    scene.save(outputDir.resolve("$case.png"))
                    scene.check(tray, language, case)
                }
            }
        }
    }

    private fun ImageComposeScene.nations(tray: Tray): List<SemanticsNode> =
        tray.labels.map { label -> node(label) ?: error("$label is not shown") }

    /** How many dp of the height of the types of counter are in view. */
    private fun ImageComposeScene.typesInView(language: AppLanguage): Float =
        startingWith(if (language == AppLanguage.SPANISH) "Terrestre" else "Land").shownHeight()

    private fun ImageComposeScene.undoInView(language: AppLanguage): Float =
        startingWith(if (language == AppLanguage.SPANISH) "Deshacer" else "Undo").shownHeight()

    private fun ImageComposeScene.startingWith(text: String): SemanticsNode =
        nodes().firstOrNull { node -> node.labels.any { it.startsWith(text) } } ?: error("$text is not shown")

    private fun SemanticsNode.shownHeight(): Float = boundsInRoot.height / DENSITY

    private fun ImageComposeScene.assertAllNationsShown(
        tray: Tray,
        case: String,
    ) {
        for (tile in nations(tray)) {
            assertEquals(tile.layoutBounds, tile.boundsInRoot, "$case: ${tile.labels} is cut")
        }
        assertEquals(emptyList(), cutTexts().filter { it in tray.labels }, case)
    }

    @Test
    fun everyNationShowsWholeInAPhoneInPortrait() {
        for (scale in SCALES) {
            forEachTray(360, 800, scale) { tray, _, case -> assertAllNationsShown(tray, case) }
        }
    }

    @Test
    fun everyNationShowsWholeInThePanelBesideTheMap() {
        for (scale in SCALES) {
            forEachTray(1280, 800, scale) { tray, language, case ->
                assertAllNationsShown(tray, case)
                assertTrue(undoInView(language) >= BUTTON_DP, "$case: the buttons are cut")
            }
        }
    }

    @Test
    fun theTextOfEachNationIsCentredInItsTile() {
        for ((width, height) in listOf(360 to 800, 844 to 390)) {
            forEachTray(width, height, 100) { tray, _, case ->
                for (tile in nations(tray)) {
                    val label = tile.labels.first()
                    val text = nodes(merged = false).first { label in it.labels && it.layout() != null }
                    val top = text.layoutBounds.top - tile.layoutBounds.top
                    val bottom = tile.layoutBounds.bottom - (text.layoutBounds.top + text.layout()!!.size.height)
                    assertTrue(abs(top - bottom) <= 1f, "$case: $label has $top px over it and $bottom px under it")
                }
            }
        }
    }

    @Test
    fun theTypesAndTheButtonsStayInViewInAPhoneInPortrait() {
        // What showed of «Undo», in dp, when the nations took a single row.
        for ((size, undo) in mapOf((360 to 800) to 3f, (390 to 844) to 23f)) {
            forEachTray(size.first, size.second, 100) { _, language, case ->
                assertTrue(typesInView(language) >= TYPES_DP, "$case: ${typesInView(language)} dp of the types")
                assertTrue(undoInView(language) >= undo, "$case: ${undoInView(language)} dp of the buttons")
            }
        }
    }

    @Test
    fun theTypesStayInViewInAPhoneInLandscape() {
        for ((width, height) in listOf(844 to 390, 640 to 360)) {
            forEachTray(width, height, 100) { _, language, case ->
                assertTrue(typesInView(language) >= TYPES_DP, "$case: ${typesInView(language)} dp of the types")
            }
            // With the text larger less than 8 dp of them showed when the help was above.
            forEachTray(width, height, 130) { _, language, case ->
                assertTrue(typesInView(language) >= TYPES_DP, "$case: ${typesInView(language)} dp of the types")
            }
        }
    }

    private companion object {
        /** The most nations of one side with counters to place at once in the campaign. */
        const val MOST_DEPLOYED = 6
        const val MOST_REINFORCED = 4

        val SCALES = listOf(100, 130)

        /** The density of [composed]. */
        const val DENSITY = 2f

        /** Height of the types of counter with the text at 100 %, and the least of a button. */
        const val TYPES_DP = 62f
        const val BUTTON_DP = 44f

        fun view(log: PlayLog): PlacementView? = PlacementView.of(log, PlacementSelection.NONE)
    }
}

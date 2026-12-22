package com.jesuslcorominas.mesademando.ui.game.hud

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.jesuslcorominas.mesademando.core.ai.AiProfiles
import com.jesuslcorominas.mesademando.core.ai.HeuristicAi
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.BoardData
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.board.play.PlacementPhase
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.game.GameHud
import com.jesuslcorominas.mesademando.ui.game.ai.AiTurnDriver
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.mesademando.ui.settings.SettingsHost
import com.jesuslcorominas.mesademando.ui.settings.SettingsRepository
import com.jesuslcorominas.mesademando.ui.theme.WwiiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Draws the HUD off screen on a real new game with the tray of the initial deployment and of the
 * reinforcements, in a landscape and a portrait phone and in both languages: it has to compose without
 * failing. The images are kept in `build/reports/placement/` to look at.
 */
class PlacementRenderTest {
    private val session by lazy { NewGameModel.initial(GameLibrary.of(TestData.documents())).start(seed = 21) }
    private val data: BoardData by lazy { runBlocking { BoardData.forGame(session.context) { RealData.read(it) } } }
    private val outputDir = File("build/reports/placement").apply { mkdirs() }

    /** The new game as the game screen opens it: the sides the person does not play already deployed by the AI. */
    private val deploying: PlayLog by lazy {
        val driver = AiTurnDriver(session.yourSides, HeuristicAi(AiProfiles.NORMAL), Dispatchers.Unconfined) {}
        runBlocking { driver.run(PlayLog.of(session.context, session.initialState), { AnimationLevel.NONE }) {} }
    }

    /** The game deployed and played to the first reinforcement phase of a side of the person with something to place. */
    private val reinforcing: PlayLog by lazy {
        var log = PlayLog.of(session.context, AutoDeployment.deploy(session.context, session.initialState))
        while (!(
                PlacementPhase.of(log.context, log.state) == PlacementPhase.REINFORCEMENTS &&
                    log.state.activeSide in session.yourSides &&
                    PhaseAdvance.unplacedCounters(log) > 0
            )
        ) {
            log = (PhaseAdvance.advance(log) as PhaseAdvance.Outcome.Advanced).log
        }
        log
    }

    private fun render(
        name: String,
        log: PlayLog,
        widthDp: Int,
        heightDp: Int,
        language: AppLanguage,
    ) {
        val density = 2f
        val settings = SettingsRepository(InMemoryKeyValueStore()).apply { update { it.copy(language = language) } }
        val width = (widthDp * density).toInt()
        val height = (heightDp * density).toInt()
        ImageComposeScene(width, height, Density(density)) {
            SettingsHost(settings) { WwiiTheme { GameHud(data, session, log, compute = Dispatchers.Unconfined) {} } }
        }.use { scene ->
            repeat(FRAMES) { scene.render(it * FRAME_NANOS) }
            val image = scene.render(FRAMES * FRAME_NANOS)
            val png = image.encodeToData(EncodedImageFormat.PNG) ?: error("Could not encode $name")
            outputDir.resolve("$name.png").writeBytes(png.bytes)
        }
    }

    @Test
    fun theNewGameOpensInTheDeploymentOfThePerson() {
        assertEquals(PlacementPhase.DEPLOYMENT, PlacementPhase.of(deploying.context, deploying.state))
        assertTrue(deploying.state.activeSide in session.yourSides)
        assertTrue(PhaseAdvance.unplacedCounters(deploying) > 0)
    }

    @Test
    fun theTrayRendersInBothOrientationsAndLanguages() {
        for ((name, log) in mapOf("deployment" to deploying, "reinforcements" to reinforcing)) {
            render("$name-es-landscape", log, 844, 390, AppLanguage.SPANISH)
            render("$name-en-landscape", log, 844, 390, AppLanguage.ENGLISH)
            render("$name-es-portrait", log, 390, 844, AppLanguage.SPANISH)
        }
    }

    private companion object {
        const val FRAMES = 5
        const val FRAME_NANOS = 100_000_000L
    }
}

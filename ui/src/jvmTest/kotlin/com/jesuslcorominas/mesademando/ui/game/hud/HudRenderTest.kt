package com.jesuslcorominas.mesademando.ui.game.hud

import androidx.compose.ui.unit.Density
import com.jesuslcorominas.mesademando.core.victory.Victory
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.BoardData
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.game.GameHud
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.onScene
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.mesademando.ui.settings.SettingsHost
import com.jesuslcorominas.mesademando.ui.settings.SettingsRepository
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Draws the HUD off screen on a real game after a whole turn, with each state of the panel, in a landscape
 * and a portrait phone and in both languages: it has to compose without failing. The images are kept in
 * `build/reports/hud/` to look at.
 */
class HudRenderTest {
    private val session by lazy { NewGameModel.initial(GameLibrary.of(TestData.documents())).start(seed = 21) }
    private val data: BoardData by lazy { runBlocking { BoardData.forGame(session.context) { RealData.read(it) } } }
    private val outputDir = File("build/reports/hud").apply { mkdirs() }

    /** The game played until turn 2 starts, so the log has lines. */
    private val log: PlayLog by lazy {
        var current = PlayLog.of(session.context, AutoDeployment.deploy(session.context, session.initialState))
        while (current.state.turn == 1) {
            current = (PhaseAdvance.advance(current) as PhaseAdvance.Outcome.Advanced).log
        }
        current
    }

    private fun render(
        name: String,
        panel: HudPanel,
        widthDp: Int,
        heightDp: Int,
        language: AppLanguage,
    ) {
        val density = 2f
        val settings = SettingsRepository(InMemoryKeyValueStore()).apply { update { it.copy(language = language) } }
        val width = (widthDp * density).toInt()
        val height = (heightDp * density).toInt()
        onScene(width, height, Density(density), content = {
            SettingsHost(
                settings,
            ) { AppTheme { GameHud(data, session, log, panel, compute = Dispatchers.Unconfined) {} } }
        }) { scene ->
            repeat(FRAMES) { scene.render(it * FRAME_NANOS) }
            val image = scene.render(FRAMES * FRAME_NANOS)
            val pixels =
                image.peekPixels()?.let { map ->
                    (0 until 64).map {
                        map.getColor(
                            it * width / 64,
                            it * height / 64,
                        )
                    }
                }
            assertTrue(pixels == null || pixels.toSet().size > 1, "$name draws nothing")
            val png = image.encodeToData(EncodedImageFormat.PNG) ?: error("Could not encode $name")
            outputDir.resolve("$name.png").writeBytes(png.bytes)
        }
    }

    @Test
    fun everyPanelRendersInBothOrientationsAndLanguages() {
        val city = Victory.objectiveCities(session.context, log.state).first()
        val hex = session.context.map.cityHex(city)!!
        val panels =
            mapOf(
                "summary" to HudPanel.Summary,
                "hex" to HudPanel.Hex(hex),
                "objectives" to HudPanel.Objectives,
                "history" to HudPanel.History,
            )
        for ((name, panel) in panels) {
            render("$name-es-landscape", panel, 844, 390, AppLanguage.SPANISH)
            render("$name-en-landscape", panel, 844, 390, AppLanguage.ENGLISH)
            render("$name-es-portrait", panel, 390, 844, AppLanguage.SPANISH)
        }
    }

    private companion object {
        const val FRAMES = 5
        const val FRAME_NANOS = 100_000_000L
    }
}

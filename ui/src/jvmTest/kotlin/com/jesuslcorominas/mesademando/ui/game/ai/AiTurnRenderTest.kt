package com.jesuslcorominas.mesademando.ui.game.ai

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.jesuslcorominas.mesademando.core.ai.AiProfiles
import com.jesuslcorominas.mesademando.core.ai.HeuristicAi
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.BoardData
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.game.GameHud
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseAdvance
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
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Draws the game with the «AI turn» layer off screen, while the AI thinks and in the middle of its plays, in a
 * landscape and a portrait phone and in both languages: it has to compose without failing. The images are kept
 * in `build/reports/ai-turn/` to look at.
 */
class AiTurnRenderTest {
    private val session by lazy { NewGameModel.initial(GameLibrary.of(TestData.documents())).start(seed = 21) }
    private val data: BoardData by lazy { runBlocking { BoardData.forGame(session.context) { RealData.read(it) } } }
    private val outputDir = File("build/reports/ai-turn").apply { mkdirs() }

    /** The game at the first phase of turn 1 that the AI plays, its earlier phases closed by hand. */
    private val atAi: PlayLog by lazy {
        var current = PlayLog.of(session.context, AutoDeployment.deploy(session.context, session.initialState))
        while (current.state.activeSide in session.yourSides) {
            current = (PhaseAdvance.advance(current) as PhaseAdvance.Outcome.Advanced).log
        }
        current
    }

    /** The AI in the middle of its plays: the log and what it was doing when it was left there. */
    private val midway: Pair<PlayLog, AiActivity> by lazy {
        var seen: AiActivity? = null
        var driver: AiTurnDriver? = null
        driver =
            AiTurnDriver(session.yourSides, HeuristicAi(AiProfiles.NORMAL), Dispatchers.Unconfined) {
                // Left on the first play that stays on screen, with what the AI was showing.
                seen = driver?.activity?.value
                throw Stop()
            }
        var log = atAi
        runBlocking {
            try {
                driver.run(atAi, { AnimationLevel.FULL }) { log = it }
            } catch (_: Stop) {
                // The layer is drawn as it was then.
            }
        }
        log to assertNotNull(seen)
    }

    private fun render(
        name: String,
        log: PlayLog,
        activity: AiActivity,
        widthDp: Int,
        heightDp: Int,
        language: AppLanguage,
    ) {
        val density = 2f
        val settings = SettingsRepository(InMemoryKeyValueStore()).apply { update { it.copy(language = language) } }
        val width = (widthDp * density).toInt()
        val height = (heightDp * density).toInt()
        ImageComposeScene(width, height, Density(density)) {
            SettingsHost(settings) {
                WwiiTheme {
                    GameHud(
                        data,
                        session,
                        log,
                        ai = AiTurnUi(activity) {},
                        compute = Dispatchers.Unconfined,
                    ) {}
                }
            }
        }.use { scene ->
            repeat(FRAMES) { scene.render(it * FRAME_NANOS) }
            val image = scene.render(FRAMES * FRAME_NANOS)
            val png = image.encodeToData(EncodedImageFormat.PNG) ?: error("Could not encode $name")
            outputDir.resolve("$name.png").writeBytes(png.bytes)
        }
    }

    @Test
    fun theLayerRendersWhileThinkingAndPlaying() {
        val (log, playing) = midway
        assertTrue(playing is AiActivity.Playing)
        val thinking = AiActivity.Thinking(atAi.state.activeSide, atAi.state.phase, emptyList())
        for ((name, pair) in mapOf("thinking" to (atAi to thinking), "playing" to (log to playing))) {
            render("$name-es-landscape", pair.first, pair.second, 844, 390, AppLanguage.SPANISH)
            render("$name-en-landscape", pair.first, pair.second, 844, 390, AppLanguage.ENGLISH)
            render("$name-es-portrait", pair.first, pair.second, 390, 844, AppLanguage.SPANISH)
        }
    }

    private class Stop : RuntimeException()

    private companion object {
        const val FRAMES = 5
        const val FRAME_NANOS = 100_000_000L
    }
}

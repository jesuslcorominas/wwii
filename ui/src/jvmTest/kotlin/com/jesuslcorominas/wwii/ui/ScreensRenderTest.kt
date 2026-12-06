package com.jesuslcorominas.wwii.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.jesuslcorominas.wwii.core.game.CounterLocation
import com.jesuslcorominas.wwii.core.victory.Victory
import com.jesuslcorominas.wwii.ui.navigation.Destination
import com.jesuslcorominas.wwii.ui.navigation.Navigator
import com.jesuslcorominas.wwii.ui.newgame.GameLibrary
import com.jesuslcorominas.wwii.ui.newgame.NewGameModel
import com.jesuslcorominas.wwii.ui.settings.AppLanguage
import com.jesuslcorominas.wwii.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.wwii.ui.settings.SettingsRepository
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Renders every screen off screen, in both languages, in a phone and a wide window and with the largest
 * text: they must compose without errors and draw something. The images are left in
 * `build/reports/screenshots/` to look at them.
 */
class ScreensRenderTest {
    private val library by lazy { GameLibrary.of(TestData.documents()) }
    private val session by lazy { NewGameModel.initial(library).start(seed = 5) }
    private val outputDir = File("build/reports/screenshots").apply { mkdirs() }

    private class Window(
        val name: String,
        val widthDp: Int,
        val heightDp: Int,
        val density: Float,
    )

    private val phone = Window("phone", 390, 844, 2f)
    private val wide = Window("wide", 1280, 800, 1.5f)

    private fun finishedState() =
        session.initialState.let { state ->
            val loser = session.sides.first()
            val counters =
                state.counters.mapValues { (id, location) ->
                    when {
                        state.sideOf(session.context.counter(id)!!.nation) == loser -> CounterLocation.Eliminated
                        location is CounterLocation.PendingDeployment ->
                            CounterLocation.OnMap(
                                session.context.map
                                    .hexesOf(location.territory)
                                    .first(),
                            )
                        else -> location
                    }
                }
            Victory.endOfTurn(session.context, state.copy(counters = counters)).state
        }

    private fun destinations(): Map<String, Destination> =
        mapOf(
            "splash" to Destination.Splash,
            "menu" to Destination.MainMenu,
            "new-game" to Destination.NewGame,
            "settings" to Destination.Settings,
            "credits" to Destination.Credits,
            "game" to Destination.Game(session),
            "game-over" to Destination.GameOver(session, finishedState()),
        )

    private fun render(
        name: String,
        destination: Destination,
        window: Window,
        language: AppLanguage,
        textScalePercent: Int = 100,
    ) {
        val settings = SettingsRepository(InMemoryKeyValueStore())
        settings.update { it.copy(language = language, textScalePercent = textScalePercent) }
        val width = (window.widthDp * window.density).toInt()
        val height = (window.heightDp * window.density).toInt()
        ImageComposeScene(width, height, Density(window.density)) {
            AppContent(settings, Navigator(destination), library)
        }.use { scene ->
            scene.render(0)
            // The board loads its data and relief off the frame: give it time before the last frame.
            val frames = if (destination is Destination.Game) BOARD_FRAMES else 1
            repeat(frames) { frame ->
                scene.render(frame * FRAME_NANOS)
                if (frames > 1) Thread.sleep(FRAME_MILLIS)
            }
            val image = scene.render(frames * FRAME_NANOS + 1_000_000_000L)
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
    fun everyScreenRendersInBothLanguagesAndSizes() {
        destinations().forEach { (name, destination) ->
            render("$name-es-phone", destination, phone, AppLanguage.SPANISH)
            render("$name-en-phone", destination, phone, AppLanguage.ENGLISH)
            render("$name-es-wide", destination, wide, AppLanguage.SPANISH)
        }
    }

    @Test
    fun screensRenderWithTheLargestText() {
        listOf("menu" to Destination.MainMenu, "new-game" to Destination.NewGame, "settings" to Destination.Settings)
            .forEach { (name, destination) ->
                render("$name-es-phone-130", destination, phone, AppLanguage.SPANISH, 130)
            }
    }

    private companion object {
        const val BOARD_FRAMES = 40
        const val FRAME_MILLIS = 100L
        const val FRAME_NANOS = FRAME_MILLIS * 1_000_000L
    }
}

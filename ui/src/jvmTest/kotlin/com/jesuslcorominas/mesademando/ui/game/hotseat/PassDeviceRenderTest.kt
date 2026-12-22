package com.jesuslcorominas.mesademando.ui.game.hotseat

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.newgame.Seat
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.mesademando.ui.settings.SettingsHost
import com.jesuslcorominas.mesademando.ui.settings.SettingsRepository
import com.jesuslcorominas.mesademando.ui.theme.WwiiTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Draws «pass the device» off screen in a landscape and a portrait phone and in both languages: it has to compose
 * without failing and cover the whole screen with its own background. The images are kept in
 * `build/reports/pass-device/` to look at.
 */
class PassDeviceRenderTest {
    private val library = GameLibrary.of(TestData.documents())
    private val session =
        NewGameModel
            .initial(library)
            .selectSeat(library.setups.first().sides[1], Seat.Player(2))
            .start(seed = 4)
    private val outputDir = File("build/reports/pass-device").apply { mkdirs() }

    private fun render(
        name: String,
        widthDp: Int,
        heightDp: Int,
        language: AppLanguage,
        player: PlayerId = GameSession.playerId(2),
    ) {
        val density = 2f
        val settings = SettingsRepository(InMemoryKeyValueStore()).apply { update { it.copy(language = language) } }
        ImageComposeScene((widthDp * density).toInt(), (heightDp * density).toInt(), Density(density)) {
            SettingsHost(settings) { WwiiTheme { PassDeviceScreen(session.initialState, player) {} } }
        }.use { scene ->
            scene.render(0)
            val image = scene.render(FRAME_NANOS)
            val png = image.encodeToData(EncodedImageFormat.PNG) ?: error("Could not encode $name")
            outputDir.resolve("$name.png").writeBytes(png.bytes)
            // The corners are the background of the screen, the same everywhere: nothing of a board shows.
            val pixels = image.peekPixels() ?: error("No pixels for $name")
            val corners =
                listOf(0 to 0, image.width - 1 to 0, 0 to image.height - 1, image.width - 1 to image.height - 1)
                    .map { (x, y) -> pixels.getColor(x, y) }
            assertEquals(1, corners.distinct().size, "Corners of $name")
        }
    }

    @Test
    fun theScreenRendersInBothLanguagesAndOrientations() {
        render("es-landscape", 844, 390, AppLanguage.SPANISH)
        render("en-landscape", 844, 390, AppLanguage.ENGLISH)
        render("es-portrait", 390, 844, AppLanguage.SPANISH)
        render("es-landscape-next", 844, 390, AppLanguage.SPANISH, PlayerId("guest"))
    }

    private companion object {
        const val FRAME_NANOS = 100_000_000L
    }
}

package com.jesuslcorominas.mesademando.ui.gameover

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.victory.Victory
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.newgame.Seat
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.mesademando.ui.settings.SettingsHost
import com.jesuslcorominas.mesademando.ui.settings.SettingsRepository
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Draws the end of a hotseat game off screen in both languages: with nobody to say «you won» to ([GameOverSummary.youWon]
 * null), it has to compose with the winners alone. The images are kept in `build/reports/game-over/` to look at.
 */
class GameOverRenderTest {
    private val library = GameLibrary.of(TestData.documents())
    private val hotseat: GameSession =
        NewGameModel
            .initial(library)
            .selectSeat(library.setups.first().sides[1], Seat.Player(2))
            .start(seed = 11)
    private val outputDir = File("build/reports/game-over").apply { mkdirs() }

    /** The first side loses every counter while the others have deployed theirs; the rules of `core` judge it. */
    private fun won(): GameState {
        val loser = hotseat.sides.first()
        val state = hotseat.initialState
        val counters =
            state.counters.mapValues { (id, location) ->
                when {
                    state.sideOf(hotseat.context.counter(id)!!.nation) == loser -> CounterLocation.Eliminated
                    location is CounterLocation.PendingDeployment ->
                        CounterLocation.OnMap(
                            hotseat.context.map
                                .hexesOf(location.territory)
                                .first(),
                        )
                    else -> location
                }
            }
        return Victory.endOfTurn(hotseat.context, state.copy(counters = counters)).state
    }

    @Test
    fun aHotseatEndRendersWithTheWinnersOnly() {
        val state = won()
        assertNotNull(state.result)
        assertNull(GameOverSummary.of(hotseat, state).youWon)
        for (language in listOf(AppLanguage.SPANISH, AppLanguage.ENGLISH)) {
            val settings = SettingsRepository(InMemoryKeyValueStore()).apply { update { it.copy(language = language) } }
            ImageComposeScene(780, 1688, Density(2f)) {
                SettingsHost(settings) {
                    AppTheme {
                        GameOverScreen(
                            hotseat,
                            state,
                            takenLastTurn = emptyList(),
                            endings = null,
                            onNewGame = {},
                            onMenu = {},
                        )
                    }
                }
            }.use { scene ->
                scene.render(0)
                val image = scene.render(FRAME_NANOS)
                val png = image.encodeToData(EncodedImageFormat.PNG) ?: error("Could not encode")
                outputDir.resolve("hotseat-${language.name.lowercase()}.png").writeBytes(png.bytes)
            }
        }
    }

    private companion object {
        const val FRAME_NANOS = 100_000_000L
    }
}

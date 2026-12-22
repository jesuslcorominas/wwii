package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.rulebook.LocalOpenRule
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The movement panel says why a tapped hex is out of reach, with «See rule» when the game offers the rulebook. */
class MovementHelpRenderTest {
    private val data = RealData.board
    private val log = RealGames.atMovement(RealGames.CLASSIC).let { (context, state) -> PlayLog.of(context, state) }
    private val interaction = MoveInteraction(setOf(log.state.activeSide))

    private fun refused(): Selection.Picked {
        val state = log.state
        for ((id, location) in state.counters.entries.sortedBy { it.key.value }) {
            if (location !is CounterLocation.OnMap) continue
            if (state.sideOfOrNull(log.context.counter(id)!!.nation) != state.activeSide) continue
            val picked =
                interaction.tap(log, Selection.None, location.hex, true).selection as? Selection.Picked ?: continue
            val far =
                log.context.map.hexes.map { it.coord }.firstOrNull {
                    it !in picked.options.targets &&
                        state.countersAt(it).isEmpty()
                }
            val refused = far?.let { interaction.tap(log, picked, it, true).selection as? Selection.Picked }
            if (refused?.refusal != null) return refused
        }
        error("No counter with a hex out of reach")
    }

    @Test
    fun theReasonAndSeeRuleDraw() {
        val selection = refused()
        assertNotNull(selection.refusal)
        ImageComposeScene(600, 900, Density(2f)) {
            CompositionLocalProvider(LocalOpenRule provides {}) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    MovementPanel(log.context, data.style, selection, false, {}, {}, {}, {}, {}, Modifier.fillMaxSize())
                }
            }
        }.use { scene ->
            val png = scene.render().encodeToData(EncodedImageFormat.PNG)!!
            val out = File("build/reports/movement/refusal.png").apply { parentFile.mkdirs() }
            out.writeBytes(png.bytes)
            assertTrue(out.length() > 0)
        }
    }
}

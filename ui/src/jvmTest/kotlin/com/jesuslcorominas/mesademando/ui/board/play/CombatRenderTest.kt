package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.game.RngState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.ui.board.Board
import com.jesuslcorominas.mesademando.ui.board.BoardCamera
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.board.rememberBoardCamera
import com.jesuslcorominas.mesademando.ui.board.zoomToPlay
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Draws the combat screen off screen with a real combat being declared and a real result, landscape and
 * portrait: the panel and the highlights have to draw without failing, and the images are kept in
 * `build/reports/combat/` to look at.
 */
class CombatRenderTest {
    private val data = RealData.board
    private val base = RealGames.atCombat(RealGames.ADVANCED)
    private val log = PlayLog.of(base.context, base.state.copy(rng = RngState.seeded(3)))
    private val interaction = CombatInteraction(setOf(log.state.activeSide))

    private fun declaring(): CombatSelection.Declaring =
        CombatOptions
            .targets(log.context, log.state)
            .map { interaction.tap(log, CombatSelection.None, it, true).selection as CombatSelection.Declaring }
            .first { it.legal != null && it.attackers.size > 1 }

    private fun played(): Pair<PlayLog, CombatSelection> {
        val selection = declaring()
        val step = log.apply(selection.action) as PlayLog.Step.Applied
        return step.log to interaction.stopRolling(interaction.rolled(selection.legal!!.battle, step.events))
    }

    @Composable
    private fun Screen(
        on: PlayLog,
        selection: CombatSelection,
        landscape: Boolean,
        onCamera: (BoardCamera) -> Unit,
    ) {
        val view = CombatView.of(on.context, on.state, selection)
        val camera = rememberBoardCamera(data)
        onCamera(camera)
        val board: @Composable (Modifier) -> Unit = {
            Board(
                data,
                on.state,
                it.clipToBounds(),
                highlights = view.highlights,
                preview = view.preview,
                camera = camera,
            )
        }
        val panel: @Composable (Modifier) -> Unit = {
            CombatPanel(on.context, data.style, view.panel, AnimationLevel.NONE, {}, {}, {}, {}, {}, it)
        }
        MaterialTheme(colorScheme = darkColorScheme()) {
            Surface(Modifier.fillMaxSize()) {
                if (landscape) {
                    Row(Modifier.fillMaxSize()) {
                        board(Modifier.weight(1f).fillMaxHeight())
                        panel(Modifier.width(300.dp).fillMaxHeight())
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        board(Modifier.weight(1f).fillMaxWidth())
                        panel(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }

    private fun render(
        name: String,
        on: PlayLog,
        selection: CombatSelection,
        centre: HexCoord,
        landscape: Boolean,
    ): File {
        val (width, height) = if (landscape) 1600 to 780 else 780 to 1600
        val density = 2f
        var camera: BoardCamera? = null
        val scene =
            ImageComposeScene(width, height, Density(density)) { Screen(on, selection, landscape) { camera = it } }
        try {
            scene.render(0)
            camera!!.zoomToPlay(data, centre, density)
            var image = scene.render(1_000_000_000L)
            repeat(20) { frame ->
                Thread.sleep(50)
                image = scene.render((frame + 2) * 1_000_000_000L)
            }
            val png = image.encodeToData(EncodedImageFormat.PNG)!!
            val out = File("build/reports/combat/$name.png").apply { parentFile.mkdirs() }
            out.writeBytes(png.bytes)
            return out
        } finally {
            scene.close()
        }
    }

    @Test
    fun declaringACombatDrawsInLandscapeAndPortrait() {
        val selection = declaring()
        val centre = selection.targets.first()
        assertTrue(render("declare-landscape", log, selection, centre, landscape = true).length() > 0)
        assertTrue(render("declare-portrait", log, selection, centre, landscape = false).length() > 0)
    }

    @Test
    fun theResultDrawsInLandscape() {
        val (after, result) = played()
        val centre =
            (result as CombatSelection.Result)
                .result.battle.defenders
                .first()
                .hex
        assertTrue(render("result-landscape", after, result, centre, landscape = true).length() > 0)
    }
}

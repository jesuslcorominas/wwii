package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.ui.board.Board
import com.jesuslcorominas.mesademando.ui.board.BoardCamera
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.board.rememberBoardCamera
import com.jesuslcorominas.mesademando.ui.board.zoomToPlay
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Draws the board off screen with a real selection and preview, landscape and portrait, as the movement
 * screen lays them out: the painter has to draw the new layers without failing, and the images are kept
 * in `build/reports/movement/` to look at.
 */
class MovementRenderTest {
    private val data = RealData.board
    private val start = RealGames.atMovement(RealGames.CLASSIC).second
    private val log = PlayLog.of(data.context, start)
    private val interaction = MoveInteraction(setOf(start.activeSide))

    private fun own(state: GameState): List<CounterId> =
        state.counters.keys
            .filter { id ->
                state.locationOf(id) is CounterLocation.OnMap &&
                    state.sideOfOrNull(data.context.counter(id)!!.nation) == state.activeSide
            }.sortedBy { id -> id.value }

    /** A counter with targets in an enemy zone of control, previewing a move to one of them. */
    private fun previewWithZone(): Selection.Preview {
        val id =
            own(start).first { id ->
                MoveOptions
                    .of(data.context, start, id)
                    ?.targets
                    ?.values
                    ?.any { it.stopsInEnemyZone } ==
                    true
            }
        val hex = (start.locationOf(id) as CounterLocation.OnMap).hex
        val picked = interaction.tap(log, Selection.None, hex, true).selection as Selection.Picked
        val target =
            picked.options.targets.values
                .first { !it.stopsInEnemyZone && it.route.size > 2 }
        return interaction.tap(log, picked, target.hex, true).selection as Selection.Preview
    }

    /** The preview of [previewWithZone] with its route being edited, after one stop. */
    private fun editingWithAStop(): Selection.EditRoute {
        val edit = interaction.editRoute(log, previewWithZone()).selection as Selection.EditRoute
        val stop =
            edit.edit.waypoints.sortedBy { it }.first { hex ->
                (interaction.tap(log, edit, hex, true).selection as Selection.EditRoute).refusal == null
            }
        return interaction.tap(log, edit, stop, true).selection as Selection.EditRoute
    }

    @Composable
    private fun Screen(
        selection: Selection,
        landscape: Boolean,
        onCamera: (BoardCamera) -> Unit,
        onPanelHeight: (Int) -> Unit = {},
        panelMaxHeight: Dp = Dp.Unspecified,
    ) {
        val view = SelectionView.of(data.context, log.state, selection)
        val camera = rememberBoardCamera(data)
        onCamera(camera)
        val board: @Composable (Modifier) -> Unit = {
            Board(
                data,
                log.state,
                it.clipToBounds(),
                highlights = view.highlights,
                preview = view.preview,
                camera = camera,
            )
        }
        val panel: @Composable (Modifier) -> Unit = {
            MovementPanel(
                data.context,
                data.style,
                selection,
                true,
                {},
                {},
                {},
                {},
                {},
                it.heightIn(max = panelMaxHeight).onGloballyPositioned { layout -> onPanelHeight(layout.size.height) },
                canEditRoute = interaction.canEditRoute(selection),
            )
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
        width: Int,
        height: Int,
        landscape: Boolean,
        selection: Selection = previewWithZone(),
        density: Float = 2f,
        onPanelHeight: (Int) -> Unit = {},
        panelMaxHeight: Dp = Dp.Unspecified,
    ): File {
        var camera: BoardCamera? = null
        val scene =
            ImageComposeScene(width, height, Density(density)) {
                Screen(selection, landscape, { camera = it }, onPanelHeight, panelMaxHeight)
            }
        try {
            scene.render(0)
            camera!!.zoomToPlay(data, selection.previewOrNull()!!.target.hex, density)
            var image = scene.render(1_000_000_000L)
            // Let the relief tiles of the view arrive.
            repeat(20) { frame ->
                Thread.sleep(50)
                image = scene.render((frame + 2) * 1_000_000_000L)
            }
            val png = image.encodeToData(EncodedImageFormat.PNG)!!
            val out = File("build/reports/movement/$name.png").apply { parentFile.mkdirs() }
            out.writeBytes(png.bytes)
            return out
        } finally {
            scene.close()
        }
    }

    @Test
    fun theMovementScreenDrawsInLandscape() {
        assertTrue(render("landscape", 1600, 780, landscape = true).length() > 0)
    }

    @Test
    fun theMovementScreenDrawsInPortrait() {
        assertTrue(render("portrait", 780, 1600, landscape = false).length() > 0)
    }

    @Test
    fun editingARouteDrawsOnASixInchPhoneWithThePanelWithinItsShare() {
        // 360 × 640 dp in portrait; the panel gets at most its share of the height, as in [PlayableBoard].
        val maxPanel = (PHONE_HEIGHT_DP * PORTRAIT_PANEL_SHARE).dp
        for ((name, selection) in listOf("phone-preview" to previewWithZone(), "phone-edit" to editingWithAStop())) {
            var panel = 0
            val out =
                render(
                    name,
                    PHONE_WIDTH_DP * 2,
                    PHONE_HEIGHT_DP * 2,
                    landscape = false,
                    selection = selection,
                    onPanelHeight = { panel = it },
                    panelMaxHeight = maxPanel,
                )
            assertTrue(out.length() > 0, name)
            assertTrue(panel in 1..(maxPanel.value * 2).toInt(), "$name: the panel is $panel px")
        }
    }

    private companion object {
        const val PHONE_WIDTH_DP = 360
        const val PHONE_HEIGHT_DP = 640
    }
}

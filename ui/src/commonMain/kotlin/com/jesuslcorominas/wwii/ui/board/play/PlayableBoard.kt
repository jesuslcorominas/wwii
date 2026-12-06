package com.jesuslcorominas.wwii.ui.board.play

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.ui.board.Board
import com.jesuslcorominas.wwii.ui.board.BoardData
import com.jesuslcorominas.wwii.ui.board.isAtPlayZoom
import com.jesuslcorominas.wwii.ui.board.rememberBoardCamera
import com.jesuslcorominas.wwii.ui.board.zoomToPlay
import com.jesuslcorominas.wwii.ui.navigation.BackInterceptor

/**
 * The board of a game being played, with the movement of the sides in [humanSides]: taps select, preview
 * and confirm moves ([MoveInteraction]) and the panel carries the cargo list, Undo, Cancel and Move.
 * The game lives in [log], owned by the caller, which gets every new log through [onLog].
 *
 * Layout by the shape of the window (ADR 0007): the map on the left and the panel on the right when it
 * is wider than tall, the panel below otherwise. The panel shows only while a human side moves. [overlay]
 * draws over the map (the caller's own controls).
 */
@Composable
fun PlayableBoard(
    data: BoardData,
    log: PlayLog,
    onLog: (PlayLog) -> Unit,
    humanSides: Set<Side>,
    modifier: Modifier = Modifier,
    /** Whether «back» may drop the selection; off while something above the board (a menu) takes it. */
    backEnabled: Boolean = true,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val context = data.context
    val density = LocalDensity.current.density
    val camera = rememberBoardCamera(data)
    val interaction = remember(humanSides) { MoveInteraction(humanSides) }
    // A new log (a move played, undone or a phase closed) starts with nothing selected.
    var selection by remember(log) { mutableStateOf<Selection>(Selection.None) }
    val view = remember(log, selection) { SelectionView.of(context, log.state, selection) }

    fun handle(outcome: Outcome) {
        selection = outcome.selection
        when (val effect = outcome.effect) {
            Effect.Nothing -> Unit
            is Effect.ZoomTo -> camera.zoomToPlay(data, effect.hex, density)
            is Effect.Apply ->
                when (val step = log.apply(effect.action)) {
                    is PlayLog.Step.Applied -> onLog(step.log)
                    // Only offered actions get here, and the engine accepted each in the preview.
                    is PlayLog.Step.Rejected -> selection = Selection.None
                }
        }
    }

    // «Back» drops the selection or the preview first; only with nothing selected does it reach the game.
    BackInterceptor(enabled = backEnabled && selection != Selection.None) { handle(interaction.cancel(selection)) }

    val board: @Composable (Modifier) -> Unit = { boardModifier ->
        // The canvas draws past its bounds while panning: clipped so it never shows under the panel.
        Box(boardModifier.clipToBounds()) {
            Board(
                data = data,
                state = log.state,
                modifier = Modifier.fillMaxSize(),
                highlights = view.highlights,
                preview = view.preview,
                camera = camera,
                onHexTap = { hex -> handle(interaction.tap(log, selection, hex, camera.isAtPlayZoom(density))) },
            )
            overlay()
        }
    }
    val playing = interaction.canPlay(log.state)
    val panel: @Composable (Modifier) -> Unit = { panelModifier ->
        MovementPanel(
            context = context,
            style = data.style,
            selection = selection,
            canUndo = log.canUndo,
            onPickCargo = { handle(interaction.pickCargo(log, selection, it)) },
            onPickCarrier = { handle(interaction.pickCarrier(log, selection)) },
            onUndo = { onLog(log.undo()) },
            onCancel = { handle(interaction.cancel(selection)) },
            onConfirm = { handle(interaction.confirm(selection)) },
            modifier = panelModifier.safeDrawingPadding(),
        )
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        when {
            !playing -> board(Modifier.fillMaxSize())
            maxWidth > maxHeight ->
                Row(Modifier.fillMaxSize()) {
                    board(Modifier.weight(1f).fillMaxHeight())
                    panel(Modifier.width(PANEL_WIDTH.dp).fillMaxHeight())
                }
            else ->
                Column(Modifier.fillMaxSize()) {
                    board(Modifier.weight(1f).fillMaxWidth())
                    panel(Modifier.fillMaxWidth())
                }
        }
    }

    val asking = selection as? Selection.ConfirmWar
    if (asking != null) {
        WarDialog(
            context = context,
            nations = asking.preview.newWars,
            onConfirm = { handle(interaction.confirm(asking)) },
            onCancel = { handle(interaction.cancel(asking)) },
        )
    }
}

/** Width of the side panel in landscape (DESIGN: 220–340 dp). */
private const val PANEL_WIDTH = 300

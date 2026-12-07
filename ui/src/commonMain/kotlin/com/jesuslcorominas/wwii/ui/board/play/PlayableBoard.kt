package com.jesuslcorominas.wwii.ui.board.play

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.wwii.core.map.HexCoord
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.ui.board.Board
import com.jesuslcorominas.wwii.ui.board.BoardCamera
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
 * Layout by the shape of the window (ADR 0007): [topBar] above everything (told whether the window is
 * taller than wide, for its two-line form); then the map on the left and the panel on the right when it is
 * wider than tall, the panel below otherwise. The panel shows the movement controls while a counter is
 * selected, and [idlePanel] when not; [panelFooter] stays at its foot in both cases (the main action, under
 * the thumb). Without [idlePanel], the panel only shows while a human side moves. A tap that the movement
 * does not use (an empty or enemy hex, a hex out of reach, any hex outside one's own turn) goes to
 * [onHexInspect]. [camera] is the caller's when it moves the map itself. [overlay] draws over the map.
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
    camera: BoardCamera = rememberBoardCamera(data),
    topBar: @Composable (compact: Boolean) -> Unit = {},
    idlePanel: (@Composable ColumnScope.() -> Unit)? = null,
    panelFooter: @Composable ColumnScope.() -> Unit = {},
    onHexInspect: (HexCoord) -> Unit = {},
) {
    val context = data.context
    val density = LocalDensity.current.density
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

    fun tap(hex: HexCoord) {
        val outcome = interaction.tap(log, selection, hex, camera.isAtPlayZoom(density))
        handle(outcome)
        if (outcome.selection == Selection.None && outcome.effect == Effect.Nothing) onHexInspect(hex)
    }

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
                onHexTap = ::tap,
            )
            overlay()
        }
    }
    val playing = interaction.canPlay(log.state)
    val moving = playing && selection != Selection.None
    val showPanel = playing || idlePanel != null
    val panel: @Composable (Modifier) -> Unit = { panelModifier ->
        Column(panelModifier.background(data.style.floatingSurface.copy(alpha = 1f))) {
            if (moving || idlePanel == null) {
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
                    modifier = Modifier.weight(1f, fill = idlePanel != null).fillMaxWidth(),
                )
            } else {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(PANEL_PADDING.dp),
                    verticalArrangement = Arrangement.spacedBy(PANEL_GAP.dp),
                ) { idlePanel() }
            }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = PANEL_PADDING.dp, vertical = PANEL_GAP.dp),
                verticalArrangement = Arrangement.spacedBy(PANEL_GAP.dp),
            ) { panelFooter() }
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().safeDrawingPadding()) {
        val wide = maxWidth > maxHeight
        val panelMaxHeight = maxHeight * PORTRAIT_PANEL_SHARE
        Column(Modifier.fillMaxSize()) {
            topBar(!wide)
            when {
                !showPanel -> board(Modifier.weight(1f).fillMaxWidth())
                wide ->
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        board(Modifier.weight(1f).fillMaxHeight())
                        panel(Modifier.width(PANEL_WIDTH.dp).fillMaxHeight())
                    }
                else -> {
                    board(Modifier.weight(1f).fillMaxWidth())
                    panel(Modifier.fillMaxWidth().heightIn(max = panelMaxHeight))
                }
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

/** Share of the height the panel may take in portrait, under the map (DESIGN: map ~50 %). */
private const val PORTRAIT_PANEL_SHARE = 0.45f

private const val PANEL_PADDING = 16

private const val PANEL_GAP = 12

/** Width of the side panel in landscape (DESIGN: 220–340 dp). */
private const val PANEL_WIDTH = 300

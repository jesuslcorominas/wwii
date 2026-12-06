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
import com.jesuslcorominas.wwii.ui.resources.Res
import com.jesuslcorominas.wwii.ui.resources.combat_advance
import com.jesuslcorominas.wwii.ui.resources.combat_roll
import com.jesuslcorominas.wwii.ui.resources.combat_war_text
import com.jesuslcorominas.wwii.ui.settings.LocalAnimationLevel

/**
 * The board of a game being played by the sides in [humanSides]. In the phase that takes moves, taps
 * select, preview and confirm them ([MoveInteraction]) and the panel carries the cargo list, Undo, Cancel
 * and Move. In the phase that takes combats, taps put a combat together ([CombatInteraction]) and the
 * combat panel shows its odds, rolls the dice, shows the result and proposes the advance. Which phase is
 * which, the ruleset says ([com.jesuslcorominas.wwii.core.game.Ruleset.actionsIn]). The game lives in
 * [log], owned by the caller, which gets every new log through [onLog].
 *
 * Layout by the shape of the window (ADR 0007): the map on the left and the panel on the right when it
 * is wider than tall, the panel below otherwise. A panel shows only while a human side plays one of those
 * phases. [overlay] draws over the map (the caller's own controls).
 */
@Composable
fun PlayableBoard(
    data: BoardData,
    log: PlayLog,
    onLog: (PlayLog) -> Unit,
    humanSides: Set<Side>,
    modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val context = data.context
    val density = LocalDensity.current.density
    val camera = rememberBoardCamera(data)
    val interaction = remember(humanSides) { MoveInteraction(humanSides) }
    val combatInteraction = remember(humanSides) { CombatInteraction(humanSides) }
    // A new log (a move played, undone or a phase closed) starts with nothing selected.
    var selection by remember(log) { mutableStateOf<Selection>(Selection.None) }
    // The combat selection is kept with the log it belongs to: a combat played sets it with the new log
    // (the dice, the result); any other new log starts with nothing selected.
    var combat by remember { mutableStateOf(CombatHolder(log, CombatSelection.None)) }
    val combatSelection = if (combat.log === log) combat.selection else CombatSelection.None
    val moving = interaction.canPlay(log)
    val fighting = combatInteraction.canPlay(log)
    val view = remember(log, selection) { SelectionView.of(context, log.state, selection) }
    val combatView =
        remember(log, combatSelection, fighting) {
            if (fighting) CombatView.of(context, log.state, combatSelection) else null
        }
    val animation = LocalAnimationLevel.current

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

    fun handleCombat(outcome: CombatOutcome) {
        combat = CombatHolder(log, outcome.selection)
        when (val effect = outcome.effect) {
            CombatEffect.Nothing -> Unit
            is CombatEffect.ZoomTo -> camera.zoomToPlay(data, effect.hex, density)
            is CombatEffect.Apply ->
                when (val step = log.apply(effect.action)) {
                    is PlayLog.Step.Applied -> {
                        val battle = effect.battle
                        val next =
                            if (battle != null) {
                                combatInteraction.rolled(battle, step.events)
                            } else {
                                combatInteraction.next(step.log)
                            }
                        combat = CombatHolder(step.log, next)
                        onLog(step.log)
                    }
                    // Only legal combats are offered, and the engine accepted each in the preview.
                    is PlayLog.Step.Rejected -> combat = CombatHolder(log, CombatSelection.None)
                }
        }
    }

    val board: @Composable (Modifier) -> Unit = { boardModifier ->
        // The canvas draws past its bounds while panning: clipped so it never shows under the panel.
        Box(boardModifier.clipToBounds()) {
            Board(
                data = data,
                state = log.state,
                modifier = Modifier.fillMaxSize(),
                highlights = combatView?.highlights ?: view.highlights,
                preview = if (combatView != null) combatView.preview else view.preview,
                camera = camera,
                onHexTap = { hex ->
                    val close = camera.isAtPlayZoom(density)
                    if (fighting) {
                        handleCombat(combatInteraction.tap(log, combatSelection, hex, close))
                    } else {
                        handle(interaction.tap(log, selection, hex, close))
                    }
                },
            )
            overlay()
        }
    }
    val playing = moving || fighting
    val panel: @Composable (Modifier) -> Unit = { panelModifier ->
        if (combatView != null) {
            CombatPanel(
                context = context,
                style = data.style,
                model = combatView.panel,
                animation = animation,
                onObligation = { handleCombat(combatInteraction.pickObligation(log)) },
                onCancel = { handleCombat(combatInteraction.cancel(combatSelection)) },
                onConfirm = { handleCombat(combatInteraction.confirm(combatSelection)) },
                onRolled = { combat = CombatHolder(log, combatInteraction.stopRolling(combatSelection)) },
                onContinue = { combat = CombatHolder(log, combatInteraction.next(log)) },
                modifier = panelModifier.safeDrawingPadding(),
            )
        } else {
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
    val war = combatSelection as? CombatSelection.ConfirmWar
    if (fighting && war != null) {
        WarDialog(
            context = context,
            nations = war.nations,
            onConfirm = { handleCombat(combatInteraction.confirm(war)) },
            onCancel = { handleCombat(combatInteraction.cancel(war)) },
            text = Res.string.combat_war_text,
            confirmLabel =
                if (war.back is CombatSelection.Declaring) Res.string.combat_roll else Res.string.combat_advance,
        )
    }
}

/** The combat selection and the log it was made on. */
private class CombatHolder(
    val log: PlayLog,
    val selection: CombatSelection,
)

/** Width of the side panel in landscape (DESIGN: 220–340 dp). */
private const val PANEL_WIDTH = 300

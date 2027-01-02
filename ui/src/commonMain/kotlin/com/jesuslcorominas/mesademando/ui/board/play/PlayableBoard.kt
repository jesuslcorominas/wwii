package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.Board
import com.jesuslcorominas.mesademando.ui.board.BoardCamera
import com.jesuslcorominas.mesademando.ui.board.BoardData
import com.jesuslcorominas.mesademando.ui.board.BoardHighlights
import com.jesuslcorominas.mesademando.ui.board.isAtPlayZoom
import com.jesuslcorominas.mesademando.ui.board.rememberBoardCamera
import com.jesuslcorominas.mesademando.ui.board.zoomToPlay
import com.jesuslcorominas.mesademando.ui.navigation.BackInterceptor
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.combat_advance
import com.jesuslcorominas.mesademando.ui.resources.combat_roll
import com.jesuslcorominas.mesademando.ui.resources.combat_war_text
import com.jesuslcorominas.mesademando.ui.settings.LocalAnimationLevel

/**
 * The board of a game being played by the sides in [humanSides]. In the phase that takes moves, taps
 * select, preview and confirm them ([MoveInteraction]) and the panel carries the cargo list, Undo, Cancel
 * and Move. In the phase that takes combats, taps put a combat together ([CombatInteraction]) and the
 * combat panel shows its odds, rolls the dice, shows the result and proposes the advance. In the phases that
 * take placements (the initial deployment and the reinforcements), the tray ([PlacementPanel]) chooses what to
 * place and taps place or withdraw it ([PlacementInteraction]). Which phase is
 * which, the ruleset says ([com.jesuslcorominas.mesademando.core.game.Ruleset.actionsIn]). The game lives in
 * [log], owned by the caller, which gets every new log through [onLog].
 *
 * Layout by the shape of the window (ADR 0007): [topBar] above everything (told whether the window is
 * taller than wide, for its compact form); then the map on the left and the panel on the right when it is
 * wider than tall, the panel below otherwise. The panel shows the movement or combat controls while a
 * counter or a combat is selected, and [idlePanel] when not (under the pending obligations, in the combat
 * phase), with the height that is left: it scrolls its own content. Both [topBar] and [idlePanel] are told the
 * game the map shows: while the dice of a combat roll, the one before it, so they do not tell the result early. [panelFooter] stays at its foot in all
 * cases (the main action, under the thumb). Without [idlePanel], the panel only shows while a human side
 * moves or fights. A tap that neither the movement nor the combat uses (an empty hex, a hex out of reach,
 * any hex outside one's own turn) goes to [onHexInspect]. [camera] is the caller's when it moves the map
 * itself. [overlay] draws over the map. [marks], when not empty, are what the map highlights in place of
 * the selection (the plays of the AI).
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
    topBar: @Composable (compact: Boolean, shown: GameState) -> Unit = { _, _ -> },
    idlePanel: (@Composable ColumnScope.(shown: GameState) -> Unit)? = null,
    panelFooter: @Composable ColumnScope.() -> Unit = {},
    onHexInspect: (HexCoord) -> Unit = {},
    marks: BoardHighlights = BoardHighlights.NONE,
) {
    val context = data.context
    val density = LocalDensity.current.density
    val interaction = remember(humanSides) { MoveInteraction(humanSides) }
    val combatInteraction = remember(humanSides) { CombatInteraction(humanSides) }
    val placementInteraction = remember(humanSides) { PlacementInteraction(humanSides) }
    // The tray keeps the nation and the type chosen from one placement to the next, inside one phase: a new
    // phase starts with nothing chosen, and a type with nothing left is no longer chosen.
    var chosenPlacement by remember(humanSides, log.state.position) { mutableStateOf(PlacementSelection.NONE) }
    val placementSelection = remember(log, chosenPlacement) { placementInteraction.current(log, chosenPlacement) }
    // A new log (a move played, undone or a phase closed) starts with nothing selected.
    var selection by remember(log) { mutableStateOf<Selection>(Selection.None) }
    // The combat selection is kept with the log it belongs to: a combat played sets it with the new log
    // (the dice, the result); any other new log (a game loaded, a phase closed) starts with the advance it
    // left open, if any, or with nothing selected.
    val fresh = remember(log, combatInteraction) { combatInteraction.next(log) }
    var combat by remember { mutableStateOf(CombatHolder(log, fresh)) }
    val combatSelection = if (combat.log === log) combat.selection else fresh
    val moving = interaction.canPlay(log)
    val fighting = combatInteraction.canPlay(log)
    val placing = placementInteraction.canPlay(log)
    val placementView =
        remember(log, placementSelection, placing) {
            if (placing) PlacementView.of(log, placementSelection) else null
        }
    val view = remember(log, selection) { SelectionView.of(context, log.state, selection) }
    val combatView =
        remember(log, combatSelection, fighting) {
            if (fighting) CombatView.of(context, log.state, combatSelection) else null
        }
    val animation = LocalAnimationLevel.current
    // While the dice of a combat roll the map stays as it was before it (the engine has already played it). Only
    // while this screen fights: the panel that rolls them, and stops them, is not there otherwise.
    val boardState = if (fighting) combatInteraction.boardState(log, combatSelection) else log.state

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
                                combatInteraction.rolled(battle, step.events, log.state)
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

    fun handlePlacement(outcome: PlacementOutcome) {
        chosenPlacement = outcome.selection
        when (val effect = outcome.effect) {
            PlacementEffect.Nothing -> Unit
            is PlacementEffect.ZoomTo -> camera.zoomToPlay(data, effect.hex, density)
            is PlacementEffect.Withdraw -> onLog(log.withdraw(effect.counter))
            is PlacementEffect.Apply ->
                when (val step = log.apply(effect.action)) {
                    is PlayLog.Step.Applied -> {
                        // The type chosen is dropped once nothing of it is left, so a tap withdraws again.
                        chosenPlacement = placementInteraction.current(step.log, outcome.selection)
                        onLog(step.log)
                    }
                    // Only offered hexes get here, and the engine accepts every one of them.
                    is PlayLog.Step.Rejected -> Unit
                }
        }
    }

    fun placeAutomatically() {
        var next = log
        for (place in AutoDeployment.placeActive(context, log.state)) {
            next = (next.apply(place) as? PlayLog.Step.Applied)?.log ?: continue
        }
        chosenPlacement = placementInteraction.cancel(placementSelection)
        onLog(next)
    }

    // «Back» drops the selection, the preview, the combat being put together or the type chosen in the tray
    // first (a result goes on as «Continue»); only with nothing selected does it reach the game.
    val backTakesSelection =
        when {
            placing -> placementSelection.picking
            fighting -> combatSelection != CombatSelection.None
            else -> selection != Selection.None
        }
    BackInterceptor(enabled = backEnabled && backTakesSelection) {
        when {
            placing -> chosenPlacement = placementInteraction.cancel(placementSelection)
            !fighting -> handle(interaction.cancel(selection))
            combatSelection is CombatSelection.Result -> combat = CombatHolder(log, combatInteraction.next(log))
            else -> handleCombat(combatInteraction.cancel(combatSelection))
        }
    }

    // The popup of the roll: the player's own dice in large, open while they roll and until the player closes
    // it; the panel underneath keeps the result. Its «Back» wins over the board's while it is open.
    var dismissed by remember { mutableStateOf<CombatResult?>(null) }
    val rolled =
        when (combatSelection) {
            is CombatSelection.Rolling -> combatSelection.result
            is CombatSelection.Result -> combatSelection.result
            else -> null
        }
    val popupOpen = combatView != null && rolled != null && rolled !== dismissed
    val stopRolling = { combat = CombatHolder(log, combatInteraction.stopRolling(combatSelection)) }
    val skipOrClose = { if (combatSelection is CombatSelection.Rolling) stopRolling() else dismissed = rolled }
    BackInterceptor(enabled = backEnabled && popupOpen) { skipOrClose() }

    fun tap(hex: HexCoord) {
        val close = camera.isAtPlayZoom(density)
        val placement = placementView
        if (placing && placement != null) {
            val outcome = placementInteraction.tap(log, placement, placementSelection, hex, close)
            handlePlacement(outcome)
            if (!placementSelection.picking && outcome.effect == PlacementEffect.Nothing) onHexInspect(hex)
        } else if (fighting) {
            val outcome = combatInteraction.tap(log, combatSelection, hex, close)
            handleCombat(outcome)
            if (outcome.selection == CombatSelection.None && outcome.effect == CombatEffect.Nothing) onHexInspect(hex)
        } else {
            val outcome = interaction.tap(log, selection, hex, close)
            handle(outcome)
            if (outcome.selection == Selection.None && outcome.effect == Effect.Nothing) onHexInspect(hex)
        }
    }

    val board: @Composable (Modifier) -> Unit = { boardModifier ->
        // The canvas draws past its bounds while panning: clipped so it never shows under the panel.
        Box(boardModifier.clipToBounds().testTag(BOARD_TEST_TAG)) {
            Board(
                data = data,
                state = boardState,
                modifier = Modifier.fillMaxSize(),
                highlights =
                    if (!marks.isEmpty) {
                        marks
                    } else {
                        placementView?.highlights ?: combatView?.highlights
                            ?: view.highlights
                    },
                preview = if (combatView != null) combatView.preview else view.preview,
                camera = camera,
                // A lambda, not `::tap`: the Compose compiler keeps a reference to a local function across
                // recompositions, so it would tap with the log and selection of an earlier composition.
                onHexTap = { tap(it) },
            )
            overlay()
        }
    }
    val playing = moving || fighting || placing
    val picking = moving && selection != Selection.None
    val inCombat = combatView != null && combatSelection != CombatSelection.None
    val showPanel = playing || idlePanel != null
    val panel: @Composable (Modifier, Boolean) -> Unit = { panelModifier, wrapNations ->
        Column(panelModifier.background(data.style.floatingSurface.copy(alpha = 1f))) {
            val bodyModifier = Modifier.weight(1f, fill = idlePanel != null).fillMaxWidth()
            when {
                placementView != null ->
                    PlacementPanel(
                        context = context,
                        style = data.style,
                        view = placementView,
                        onNation = { chosenPlacement = placementInteraction.pickNation(it) },
                        onType = { chosenPlacement = placementInteraction.pickType(placementSelection, it) },
                        onUndo = { onLog(log.undo()) },
                        onAutomatic = ::placeAutomatically,
                        wrapNations = wrapNations,
                        modifier = bodyModifier,
                    )
                combatView != null && (inCombat || idlePanel == null) ->
                    CombatPanel(
                        context = context,
                        style = data.style,
                        model = combatView.panel,
                        animation = animation,
                        onObligation = { handleCombat(combatInteraction.goToObligation(log, it)) },
                        onCancel = { handleCombat(combatInteraction.cancel(combatSelection)) },
                        onConfirm = { handleCombat(combatInteraction.confirm(combatSelection)) },
                        onRolled = stopRolling,
                        onContinue = { combat = CombatHolder(log, combatInteraction.next(log)) },
                        modifier = bodyModifier,
                    )
                picking || idlePanel == null ->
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
                        modifier = bodyModifier,
                        canEditRoute = interaction.canEditRoute(selection),
                        onEditRoute = { handle(interaction.editRoute(log, selection)) },
                        onRemoveStop = { handle(interaction.removeStop(log, selection)) },
                    )
                else ->
                    // Not scrolled here: [idlePanel] gets the height that is left and scrolls what it needs to,
                    // so a long list inside it can be lazy.
                    Column(
                        bodyModifier.padding(PANEL_PADDING.dp),
                        verticalArrangement = Arrangement.spacedBy(PANEL_GAP.dp),
                    ) {
                        if (combatView != null) {
                            CombatPrompt(
                                context = context,
                                style = data.style,
                                model = combatView.panel,
                                onObligation = { handleCombat(combatInteraction.goToObligation(log, it)) },
                            )
                        }
                        idlePanel(boardState)
                    }
            }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = PANEL_PADDING.dp, vertical = PANEL_GAP.dp),
                verticalArrangement = Arrangement.spacedBy(PANEL_GAP.dp),
            ) { panelFooter() }
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().safeDrawingPadding()) {
        val wide = maxWidth > maxHeight
        val wrapNations = !wide || maxHeight >= WRAP_FROM_HEIGHT.dp
        val panelMaxHeight = maxHeight * PORTRAIT_PANEL_SHARE
        // Under the popup, the board and the panel say nothing (the screen reader hears the roll and its result
        // once) and the keyboard focus does not go into them.
        val underPopup =
            if (popupOpen) {
                Modifier.clearAndSetSemantics {}.focusProperties { onEnter = { cancelFocusChange() } }.focusGroup()
            } else {
                Modifier
            }
        Column(Modifier.fillMaxSize().then(underPopup)) {
            topBar(!wide, boardState)
            when {
                !showPanel -> board(Modifier.weight(1f).fillMaxWidth())
                wide ->
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        board(Modifier.weight(1f).fillMaxHeight())
                        panel(Modifier.width(PANEL_WIDTH.dp).fillMaxHeight(), wrapNations)
                    }
                else -> {
                    board(Modifier.weight(1f).fillMaxWidth())
                    panel(Modifier.fillMaxWidth().heightIn(max = panelMaxHeight), wrapNations)
                }
            }
        }
        DicePopup(
            context = context,
            stage = if (popupOpen) combatView?.panel?.stage else null,
            animation = animation,
            wide = wide,
            onSkip = stopRolling,
            onClose = skipOrClose,
        )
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

/** Share of the height the panel may take in portrait, under the map (DESIGN: map ~50 %). */
internal const val PORTRAIT_PANEL_SHARE = 0.45f

private const val PANEL_PADDING = 16

private const val PANEL_GAP = 12

/** Width of the side panel in landscape (DESIGN: 220–340 dp). */
private const val PANEL_WIDTH = 300

/** Height of the window from which the side panel has room for several lines of nations: not in a landscape phone. */
private const val WRAP_FROM_HEIGHT = 480

/** Test tag of the board inside the layout: where it sits in the window, under the top bar or beside the panel. */
internal const val BOARD_TEST_TAG = "playable-board"

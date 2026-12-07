package com.jesuslcorominas.wwii.ui.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.ui.board.AutoDeployment
import com.jesuslcorominas.wwii.ui.board.BoardData
import com.jesuslcorominas.wwii.ui.board.play.PlayLog
import com.jesuslcorominas.wwii.ui.board.play.PlayableBoard
import com.jesuslcorominas.wwii.ui.board.rememberBoardCamera
import com.jesuslcorominas.wwii.ui.board.zoomToPlay
import com.jesuslcorominas.wwii.ui.game.hud.EventLog
import com.jesuslcorominas.wwii.ui.game.hud.HexDetail
import com.jesuslcorominas.wwii.ui.game.hud.HexDetailPanel
import com.jesuslcorominas.wwii.ui.game.hud.HudBar
import com.jesuslcorominas.wwii.ui.game.hud.HudModel
import com.jesuslcorominas.wwii.ui.game.hud.HudPanel
import com.jesuslcorominas.wwii.ui.game.hud.ObjectivesPanel
import com.jesuslcorominas.wwii.ui.game.hud.ObjectivesSummary
import com.jesuslcorominas.wwii.ui.game.hud.PhaseAdvance
import com.jesuslcorominas.wwii.ui.game.hud.PhaseButton
import com.jesuslcorominas.wwii.ui.game.hud.SummaryPanel
import com.jesuslcorominas.wwii.ui.newgame.GameSession
import com.jesuslcorominas.wwii.ui.resources.Res
import com.jesuslcorominas.wwii.ui.resources.board_error
import com.jesuslcorominas.wwii.ui.resources.board_loading
import com.jesuslcorominas.wwii.ui.settings.LocalSettings
import com.jesuslcorominas.wwii.ui.theme.AppColors
import com.jesuslcorominas.wwii.ui.theme.AppSpacing
import com.jesuslcorominas.wwii.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The game destination: the board of [session] with its HUD. The game rotates with the device (only the
 * menus stay in portrait). Until the deployment screen exists (#21) the initial deployment is placed
 * automatically. When the state has a result, [onGameOver] takes it to the end of the game. The game menu
 * comes with #24 and fills the menu slot of the bar; «back» leaves to the main menu meanwhile.
 *
 * The sides the person plays ([GameSession.yourSides]) move their counters on the board
 * ([PlayableBoard]); the game lives in a [PlayLog]. The HUD shows where the game stands ([HudBar]), closes
 * phases ([PhaseButton]) and, with no counter selected, shows the summary, a hex or the objectives
 * ([HudPanel]). Until the AI plays its turns in the game (#105), the button also closes the AI's phases.
 */
@Composable
internal fun GameScreen(
    session: GameSession,
    onGameOver: (GameState) -> Unit,
) {
    var data by remember(session) { mutableStateOf<BoardData?>(null) }
    var failed by remember(session) { mutableStateOf(false) }
    var log by remember(session) {
        mutableStateOf(PlayLog.of(session.context, AutoDeployment.deploy(session.context, session.initialState)))
    }
    val state = log.state
    LaunchedEffect(session) {
        runCatching { BoardData.forGame(session.context) { Res.readBytes(it).decodeToString() } }
            .onSuccess { data = it }
            .onFailure { failed = true }
    }
    LaunchedEffect(state) { if (state.result != null) onGameOver(state) }

    val ready = data
    when {
        ready != null -> GameHud(ready, session, log) { log = it }
        failed -> Message { Text(stringResource(Res.string.board_error), color = AppColors["error"]) }
        else ->
            Message {
                CircularProgressIndicator(color = AppColors.primary)
                Text(
                    stringResource(Res.string.board_loading),
                    style = AppTheme.type.bodyLg,
                    color = AppColors.onSurface,
                )
            }
    }
}

/** The board of [log] with the bar, the panel (starting at [initialPanel]) and the «next phase» button. */
@Composable
internal fun GameHud(
    data: BoardData,
    session: GameSession,
    log: PlayLog,
    initialPanel: HudPanel = HudPanel.Summary,
    onLog: (PlayLog) -> Unit,
) {
    val context = session.context
    val state = log.state
    val settings = LocalSettings.current
    val confirm by settings.settings.collectAsState()
    val density = LocalDensity.current.density
    val camera = rememberBoardCamera(data)
    var panel by remember(session) { mutableStateOf(initialPanel) }
    var refused by remember(log) { mutableStateOf(false) }

    val hud = remember(log) { HudModel.of(context, state, session.sides, session.yourSides) }
    val objectives = remember(log) { ObjectivesSummary.of(context, state, session.sides) }
    val events = remember(log) { EventLog.of(log) }
    val next = remember(log) { PhaseAdvance.nextStop(context, state) }
    val pending = remember(log) { PhaseAdvance.unmovedCounters(log) }

    PlayableBoard(
        data = data,
        log = log,
        onLog = onLog,
        humanSides = session.yourSides,
        modifier = Modifier.fillMaxSize(),
        camera = camera,
        topBar = { compact ->
            HudBar(hud, compact, onCounters = { panel = HudPanel.Objectives })
        },
        idlePanel = {
            when (val shown = panel) {
                HudPanel.Summary -> SummaryPanel(context, objectives, events) { panel = HudPanel.Objectives }
                HudPanel.Objectives ->
                    ObjectivesPanel(
                        objectives,
                        onCity = { camera.zoomToPlay(data, it.hex, density) },
                        onClose = { panel = HudPanel.Summary },
                    )
                is HudPanel.Hex -> {
                    val detail = remember(log, shown.hex) { HexDetail.of(context, state, shown.hex) }
                    if (detail == null) {
                        SummaryPanel(context, objectives, events) { panel = HudPanel.Objectives }
                    } else {
                        HexDetailPanel(context, detail) { panel = HudPanel.Summary }
                    }
                }
            }
        },
        panelFooter = {
            PhaseButton(
                next = next,
                pending = pending,
                confirm = confirm.confirmPhaseWithPending,
                enabled = !state.isOver,
                refused = refused,
                onAdvance = {
                    when (val outcome = PhaseAdvance.advance(log)) {
                        is PhaseAdvance.Outcome.Advanced -> onLog(outcome.log)
                        is PhaseAdvance.Outcome.Refused -> refused = true
                    }
                },
                onStopAsking = { settings.update { it.copy(confirmPhaseWithPending = false) } },
            )
        },
        onHexInspect = { panel = HudPanel.Hex(it) },
    )
}

@Composable
private fun Message(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) { content() }
    }
}

package com.jesuslcorominas.mesademando.ui.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.jesuslcorominas.mesademando.core.ai.AiProfiles
import com.jesuslcorominas.mesademando.core.ai.HeuristicAi
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.victory.Victory
import com.jesuslcorominas.mesademando.ui.board.BoardCamera
import com.jesuslcorominas.mesademando.ui.board.BoardData
import com.jesuslcorominas.mesademando.ui.board.BoardHighlights
import com.jesuslcorominas.mesademando.ui.board.play.GameHistory
import com.jesuslcorominas.mesademando.ui.board.play.HistoryLine
import com.jesuslcorominas.mesademando.ui.board.play.HistoryMark
import com.jesuslcorominas.mesademando.ui.board.play.HistoryMarks
import com.jesuslcorominas.mesademando.ui.board.play.OtherTurn
import com.jesuslcorominas.mesademando.ui.board.play.PlacementPhase
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.board.play.PlayableBoard
import com.jesuslcorominas.mesademando.ui.board.play.diceLevel
import com.jesuslcorominas.mesademando.ui.board.rememberBoardCamera
import com.jesuslcorominas.mesademando.ui.board.zoomToPlay
import com.jesuslcorominas.mesademando.ui.game.ai.AiActivity
import com.jesuslcorominas.mesademando.ui.game.ai.AiTurnDriver
import com.jesuslcorominas.mesademando.ui.game.ai.AiTurnFooter
import com.jesuslcorominas.mesademando.ui.game.ai.AiTurnPanel
import com.jesuslcorominas.mesademando.ui.game.ai.AiTurnSummary
import com.jesuslcorominas.mesademando.ui.game.ai.AiTurnUi
import com.jesuslcorominas.mesademando.ui.game.ai.ReplayFooter
import com.jesuslcorominas.mesademando.ui.game.ai.ReplayPanel
import com.jesuslcorominas.mesademando.ui.game.hotseat.Handoff
import com.jesuslcorominas.mesademando.ui.game.hotseat.PassDeviceScreen
import com.jesuslcorominas.mesademando.ui.game.hud.EventLog
import com.jesuslcorominas.mesademando.ui.game.hud.HexDetail
import com.jesuslcorominas.mesademando.ui.game.hud.HexDetailPanel
import com.jesuslcorominas.mesademando.ui.game.hud.HistoryPanel
import com.jesuslcorominas.mesademando.ui.game.hud.HudBar
import com.jesuslcorominas.mesademando.ui.game.hud.HudModel
import com.jesuslcorominas.mesademando.ui.game.hud.HudPanel
import com.jesuslcorominas.mesademando.ui.game.hud.ObjectivesPanel
import com.jesuslcorominas.mesademando.ui.game.hud.ObjectivesSummary
import com.jesuslcorominas.mesademando.ui.game.hud.OtherTurnCard
import com.jesuslcorominas.mesademando.ui.game.hud.PendingWarning
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseAdvance
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseButton
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseRefusal
import com.jesuslcorominas.mesademando.ui.game.hud.SummaryPanel
import com.jesuslcorominas.mesademando.ui.navigation.BackInterceptor
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.ai_failed_ok
import com.jesuslcorominas.mesademando.ui.resources.ai_failed_text
import com.jesuslcorominas.mesademando.ui.resources.ai_failed_title
import com.jesuslcorominas.mesademando.ui.resources.board_error
import com.jesuslcorominas.mesademando.ui.resources.board_loading
import com.jesuslcorominas.mesademando.ui.rulebook.ChapterId
import com.jesuslcorominas.mesademando.ui.rulebook.LocalOpenRule
import com.jesuslcorominas.mesademando.ui.rulebook.RulebookOverlay
import com.jesuslcorominas.mesademando.ui.saves.GameSaver
import com.jesuslcorominas.mesademando.ui.saves.SaveStatus
import com.jesuslcorominas.mesademando.ui.saves.SavedGames
import com.jesuslcorominas.mesademando.ui.saves.rememberNow
import com.jesuslcorominas.mesademando.ui.settings.LocalAnimationLevel
import com.jesuslcorominas.mesademando.ui.settings.LocalSettings
import com.jesuslcorominas.mesademando.ui.settings.OtherTurnPace
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import com.jesuslcorominas.mesademando.ui.tutorial.Tutorial
import com.jesuslcorominas.mesademando.ui.tutorial.TutorialCard
import com.jesuslcorominas.mesademando.ui.tutorial.TutorialRun
import com.jesuslcorominas.mesademando.ui.tutorial.withTutorialProgress
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/**
 * The game destination: the board of [session] with its HUD. The game rotates with the device (only the
 * menus stay in portrait). A new game ([loaded] null) starts in its initial deployment: the person places
 * the counters of their sides on the board, and the AI deploys the other sides ([AiTurnDriver]). When the
 * state has a result, the saved entry goes and [onGameOver] takes it to the end of the game.
 *
 * The sides the person plays ([GameSession.yourSides]) move their counters on the board
 * ([PlayableBoard]); the game lives in a [PlayLog], saved as the entry [saveId] of [saves] when the game
 * starts, at the end of each phase, from the game menu and when the app leaves the screen, as the system may
 * then close it without another word ([GameSaver]). The HUD shows where the game
 * stands ([HudBar], with the game menu button in its slot), closes phases ([PhaseButton]) and, with no
 * counter selected, shows the summary, a hex or the objectives ([HudPanel]). The phases of the sides the
 * person does not play are played by the AI ([AiTurnDriver]), off the main thread, with the «AI turn» layer
 * in place of the panel and the button; the game menu and the rulebook pause it, and saving while it plays
 * keeps the start of its phase in progress. If the AI stalls or fails on a phase, the person can close it by
 * hand (a failure is told in a dialog), and the AI goes on with the next one of its own. «Back» opens and
 * closes the game menu, once the board has dropped any selection. In a game of several people, «pass the
 * device» hides the board whenever the turn goes to another of them ([Handoff]).
 *
 * With [guide], the game is the one of the tutorial: the card of its current step is drawn over the map
 * ([TutorialCard]) until the guide is over, and its progress goes to the settings. A null [saveId] means the
 * game is never saved: [saves] is not touched, the game menu offers no saving and leaving does not save.
 */
@Composable
internal fun GameScreen(
    session: GameSession,
    saveId: String?,
    loaded: PlayLog?,
    saves: SavedGames,
    onGameOver: (finalState: GameState, takenLastTurn: List<CityId>) -> Unit,
    onExit: () -> Unit,
    guide: Tutorial? = null,
) {
    var data by remember(session) { mutableStateOf<BoardData?>(null) }
    var failed by remember(session) { mutableStateOf(false) }
    var log by remember(session) { mutableStateOf(loaded ?: PlayLog.of(session.context, session.initialState)) }
    var menuOpen by remember(session) { mutableStateOf(false) }
    // The rulebook over the board, and the chapter it opens at (null: the list).
    var rulesOpen by remember(session) { mutableStateOf(false) }
    var rulesChapter by remember(session) { mutableStateOf<ChapterId?>(null) }
    // Hotseat: the last player who took the device (none yet when the game opens).
    var holder by remember(session) { mutableStateOf<PlayerId?>(null) }
    val scope = rememberCoroutineScope()
    val saver = remember(session, saveId) { saveId?.let { GameSaver(saves, it, session) } }
    val status = saver?.status?.collectAsState()?.value ?: SaveStatus.NotYet
    val state = log.state
    val settings = LocalSettings.current
    var run by remember(session) {
        mutableStateOf(
            guide?.let {
                val saved = settings.settings.value
                TutorialRun.resume(session.yourSides, saved.tutorialFurthestStep, saved.tutorialCompleted)
            },
        )
    }
    val driver =
        remember(session) {
            AiTurnDriver(session.yourSides, HeuristicAi(AiProfiles.byIdOrDefault(session.aiProfileId)))
        }
    val activity by driver.activity.collectAsState()
    val stalled by driver.stalled.collectAsState()
    val aiFailed by driver.failed.collectAsState()
    val aiAwaitsNext by driver.awaitingNext.collectAsState()
    // Bumped when the person closes by hand a phase the AI stalled on and the next one is the AI's too: the
    // other keys of the AI's effect do not change then, and nothing else would start it again.
    var aiResumes by remember(session) { mutableIntStateOf(0) }
    val animation by rememberUpdatedState(LocalAnimationLevel.current)
    val diceAnimation by rememberUpdatedState(diceLevel(LocalAnimationLevel.current))
    val pace by rememberUpdatedState(
        settings.settings
            .collectAsState()
            .value.otherTurnPace,
    )
    val aiPlays = driver.plays(state)

    /** What saving keeps now ([AiTurnDriver.savable]). */
    fun savable(): PlayLog = driver.savable(log)

    fun onGuide(next: TutorialRun) {
        val previous = run
        run = next
        if (next.furthest != previous?.furthest || next.finished != previous.finished) {
            settings.update { it.withTutorialProgress(next) }
        }
    }

    fun onLog(next: PlayLog) {
        saver?.onStep(log.state, next.state, next.saved)
        run?.let { onGuide(it.after(log, next)) }
        if (driver.resumesAfter(next.state)) aiResumes++
        log = next
    }

    LaunchedEffect(saver) { if (loaded == null) saver?.save(log.saved, log.state) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        // The entry of a finished game is already gone: saving it would bring it back.
        if (!log.state.isOver) savable().let { saver?.save(it.saved, it.state) }
    }
    DisposableEffect(saver) { onDispose { saver?.close() } }
    LaunchedEffect(driver, data != null, aiPlays, aiResumes) {
        if (data != null && aiPlays) driver.run(log, { animation }, { diceAnimation }, { pace }, ::onLog)
    }
    LaunchedEffect(driver, menuOpen, rulesOpen) { driver.pause(menuOpen || rulesOpen) }
    // A play that waits for «next» while the pace is no longer the step by step goes on: the new pace applies from
    // the next one. Between the other paces nothing waits, so nothing is cut short.
    LaunchedEffect(driver, pace, aiAwaitsNext) { if (aiAwaitsNext && pace != OtherTurnPace.STEP) driver.next() }
    LaunchedEffect(session) {
        runCatching { BoardData.forGame(session.context) { Res.readBytes(it).decodeToString() } }
            .onSuccess { data = it }
            .onFailure { failed = true }
    }
    LaunchedEffect(state) {
        if (state.result != null) {
            saver?.delete()?.await()
            onGameOver(state, EventLog.takenLastTurn(log))
        }
    }
    // Registered before the board, so a selection on the board takes «back» first; with the menu open the
    // board lets it through, so «back» closes the menu first.
    BackInterceptor { menuOpen = !menuOpen }

    val handoff = Handoff.due(session, state, holder)

    Box(Modifier.fillMaxSize()) {
        val ready = data
        when {
            // The board is not even composed while the device changes hands: nothing of it can be seen or reached.
            handoff != null -> PassDeviceScreen(state, handoff, onReady = { holder = handoff })
            ready != null ->
                CompositionLocalProvider(
                    LocalOpenRule provides { chapter ->
                        rulesChapter = chapter
                        rulesOpen = true
                    },
                ) {
                    GameHud(
                        data = ready,
                        session = session,
                        log = log,
                        backEnabled = !menuOpen && !rulesOpen,
                        menu = { GameMenuButton(onClick = { menuOpen = true }) },
                        ai =
                            if (aiPlays && !stalled) {
                                AiTurnUi(
                                    activity ?: AiActivity.Thinking(state.activeSide, state.phase, emptyList()),
                                    driver::skipToEnd,
                                    awaitingNext = aiAwaitsNext,
                                    onNext = driver::next,
                                )
                            } else {
                                null
                            },
                        overlay = {
                            val current = run
                            if (guide != null && current != null && !current.finished) {
                                TutorialCard(
                                    run = current,
                                    scenario = session.context.setup.name,
                                    side = guide.side,
                                    objectiveCities =
                                        remember(log) { Victory.objectiveCities(session.context, log.state).size },
                                    onNext = { run?.let { onGuide(it.next()) } },
                                    onExit = onExit,
                                )
                            }
                        },
                        onLog = ::onLog,
                    )
                }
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
        if (menuOpen) {
            GameMenu(
                session = session,
                status = status,
                now = rememberNow(),
                onSave = saver?.let { { savable().let { current -> it.save(current.saved, current.state) } } },
                onExit = {
                    if (saver == null) {
                        onExit()
                    } else {
                        val current = savable()
                        scope.launch {
                            saver.save(current.saved, current.state).await()
                            onExit()
                        }
                    }
                },
                onClose = { menuOpen = false },
                onRules = {
                    menuOpen = false
                    rulesChapter = null
                    rulesOpen = true
                },
            )
        }
        if (rulesOpen) RulebookOverlay(session, rulesChapter, onClose = { rulesOpen = false })
        if (aiFailed) {
            AlertDialog(
                onDismissRequest = driver::dismissFailure,
                title = { Text(stringResource(Res.string.ai_failed_title)) },
                text = { Text(stringResource(Res.string.ai_failed_text)) },
                confirmButton = {
                    TextButton(driver::dismissFailure) { Text(stringResource(Res.string.ai_failed_ok)) }
                },
            )
        }
    }
}

/**
 * The board of [log] with the bar, the panel (starting at [initialPanel]) and the «next phase» button.
 * [menu] fills the slot of the bar for the game menu button; [backEnabled] is off while the menu is open, so
 * «back» reaches it and not the selection of the board. With [ai], the AI is playing: the «AI turn» layer
 * takes the panel and the place of the button, and the map shows its plays. The counters still to move, which
 * the button counts, are looked for on [compute], off the main thread. [overlay] draws over the map.
 */
@Composable
internal fun GameHud(
    data: BoardData,
    session: GameSession,
    log: PlayLog,
    initialPanel: HudPanel = HudPanel.Summary,
    backEnabled: Boolean = true,
    menu: @Composable () -> Unit = {},
    ai: AiTurnUi? = null,
    camera: BoardCamera = rememberBoardCamera(data),
    compute: CoroutineDispatcher = Dispatchers.Default,
    overlay: @Composable BoxScope.() -> Unit = {},
    onLog: (PlayLog) -> Unit,
) {
    val context = session.context
    val state = log.state
    val settings = LocalSettings.current
    val confirm by settings.settings.collectAsState()
    val density = LocalDensity.current.density
    var panel by remember(session) { mutableStateOf(initialPanel) }
    var refused by remember(log) { mutableStateOf<PhaseRefusal?>(null) }

    val history = remember(log) { GameHistory.of(log) }
    // The line of the history picked to see on the map; a new log (a play, an undo) lets it go.
    var picked by remember(log) { mutableStateOf<HistoryLine?>(null) }
    // Its marks need the state before its action, played again from the start: off the main thread. A mark is
    // shown only with the line it was worked out for, and only while the history is open.
    val worked by produceState<Pair<HistoryLine, HistoryMark>?>(null, log, picked, compute) {
        val line = picked
        value = if (line == null) null else line to withContext(compute) { HistoryMarks.of(log, line) }
    }
    val historyMark = worked?.takeIf { panel == HudPanel.History && it.first == picked }?.second
    // Each tap on a line, the one already picked too, takes the map back to it.
    var taps by remember(log) { mutableIntStateOf(0) }
    LaunchedEffect(historyMark, taps) { historyMark?.focus?.let { camera.zoomToPlay(data, it, density) } }
    // What the others did since the side in control played last, when that side is played here: shown on its
    // turn, until closed. It only knows which sides are played here, so it tells the turn of the AI, of another
    // person on this device or of a player online the same.
    val otherTurn = remember(log) { OtherTurn.forActive(log, history, session.seats, session.yourSides) }
    var seenUpTo by remember(session) { mutableIntStateOf(-1) }
    val unseen = otherTurn?.takeIf { it.range.last > seenUpTo }
    val replay =
        rememberReplay(
            data = data,
            log = log,
            history = history,
            own = OtherTurn.ownSides(state.activeSide, session.seats),
            camera = camera,
            hold = !backEnabled,
            compute = compute,
        )
    val replaying = replay.ui
    val next = remember(log) { PhaseAdvance.nextStop(context, state) }
    // Looking for the counters that can still move searches the reach of each one: off the composition, for
    // the text under the button. A count is kept with the log it was worked out for and shown only with that
    // log: while the one of a new log is on its way, the text says nothing. The tap does not decide with it.
    val moving = !state.isOver && state.phase == log.undoablePhase
    val counted by produceState<Pair<PlayLog, Int>?>(null, log, compute) {
        if (moving) value = log to withContext(compute) { PhaseAdvance.unmovedCounters(log) }
    }
    val unmoved = counted?.takeIf { moving && it.first === log }?.second ?: 0
    val unplaced = remember(log) { PhaseAdvance.unplacedCounters(log) }
    val warning = PendingWarning.of(unplaced)
    val deploying = remember(log) { PlacementPhase.of(log) == PlacementPhase.DEPLOYMENT }
    val aiActivity = ai?.activity
    val plays =
        remember(log, aiActivity?.marks, aiActivity?.side) {
            aiActivity?.let { AiTurnSummary.of(log, it.marks, it.side) }.orEmpty()
        }

    PlayableBoard(
        data = data,
        // While the turn of the others is played again, the board shows the replay, and only answers looking.
        log = replay.log ?: log,
        onLog = if (replaying == null) onLog else { _ -> },
        humanSides = if (replaying == null) session.yourSides else emptySet(),
        modifier = Modifier.fillMaxSize(),
        backEnabled = backEnabled,
        overlay = overlay,
        camera = camera,
        // The bar and the panel tell the game the map shows: while the dice of a combat roll, the one before it.
        topBar = { compact, shown ->
            val hud = remember(shown) { HudModel.of(context, shown, session.sides, session.yourSides) }
            HudBar(
                hud,
                compact,
                onCounters = { panel = HudPanel.Objectives },
                menu = menu,
                busy = ai != null || replaying != null,
            )
        },
        idlePanel = { shown ->
            val objectives = remember(shown) { ObjectivesSummary.of(context, shown, session.sides) }
            if (aiActivity != null) {
                Scrolling { AiTurnPanel(context, aiActivity, plays) }
                return@PlayableBoard
            }
            if (replaying != null) {
                Scrolling { ReplayPanel(context, replaying) }
                return@PlayableBoard
            }
            when (val shown = panel) {
                // The card takes the place of the summary until it is closed: on a phone in portrait the panel has
                // no room for both, and the card leads to the history by itself.
                HudPanel.Summary ->
                    if (unseen != null) {
                        OtherTurnCard(
                            context,
                            unseen,
                            onDetail = { panel = HudPanel.History },
                            onClose = { seenUpTo = unseen.range.last },
                            onReplay = { replay.open(unseen) },
                        )
                    } else {
                        SummaryPanel(context, objectives, history, { panel = HudPanel.History }) {
                            panel = HudPanel.Objectives
                        }
                    }
                HudPanel.Objectives ->
                    Scrolling {
                        ObjectivesPanel(
                            objectives,
                            context,
                            onCity = { camera.zoomToPlay(data, it.hex, density) },
                            onClose = { panel = HudPanel.Summary },
                        )
                    }
                HudPanel.History ->
                    HistoryPanel(
                        context,
                        history,
                        session.sides,
                        selected = picked,
                        onLine = {
                            picked = it
                            taps++
                        },
                        onClose = {
                            picked = null
                            panel = HudPanel.Summary
                        },
                    )
                is HudPanel.Hex -> {
                    val detail = remember(log, shown.hex) { HexDetail.of(context, state, shown.hex) }
                    if (detail == null) {
                        SummaryPanel(context, objectives, history, { panel = HudPanel.History }) {
                            panel =
                                HudPanel.Objectives
                        }
                    } else {
                        Scrolling { HexDetailPanel(context, detail) { panel = HudPanel.Summary } }
                    }
                }
            }
        },
        panelFooter = {
            if (ai != null) {
                AiTurnFooter(ai)
                return@PlayableBoard
            }
            if (replaying != null) {
                ReplayFooter(replaying)
                return@PlayableBoard
            }
            PhaseButton(
                next = next,
                pending = if (unplaced > 0) unplaced else unmoved,
                // On a tap, what is pending in the log on screen, worked out then: the count of the text may still
                // be on its way, and a phase closed without asking cannot be undone.
                pendingNow = { if (unplaced > 0) unplaced else PhaseAdvance.unmovedCounters(log) },
                confirm = warning.asks(confirm),
                // The deployment does not close while a counter can still be placed: the engine refuses it.
                enabled = !state.isOver && !(deploying && unplaced > 0),
                refused = refused,
                onAdvance = {
                    when (val outcome = PhaseAdvance.advance(log)) {
                        is PhaseAdvance.Outcome.Advanced -> onLog(outcome.log)
                        is PhaseAdvance.Outcome.Refused -> refused = PhaseAdvance.refusalOf(log, outcome.reason)
                    }
                },
                // «Do not ask again» turns off only the warning it was asked with.
                onStopAsking = { settings.update(warning::stopAsking) },
                pendingText = warning.pendingText,
                confirmText = warning.confirmText,
                // The map centres the obliged counter; its open targets show with the dashed border.
                onObligation = { camera.zoomToPlay(data, it.hex, density) },
            )
        },
        onHexInspect = { panel = HudPanel.Hex(it) },
        marks =
            replay.highlights
                ?: (aiActivity as? AiActivity.Playing)?.highlights
                ?: historyMark?.highlights
                ?: BoardHighlights.NONE,
    )
}

/**
 * A panel under the board that scrolls as a whole, in the height the panel leaves it. The summary does not
 * go here: its log is a lazy list that scrolls by itself.
 */
@Composable
private fun ColumnScope.Scrolling(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        content = content,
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

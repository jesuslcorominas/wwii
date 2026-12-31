package com.jesuslcorominas.mesademando.ui.game

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.board.BoardCamera
import com.jesuslcorominas.mesademando.ui.board.BoardData
import com.jesuslcorominas.mesademando.ui.board.BoardHighlights
import com.jesuslcorominas.mesademando.ui.board.play.HistoryTurn
import com.jesuslcorominas.mesademando.ui.board.play.OtherTurn
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.board.play.TurnReplay
import com.jesuslcorominas.mesademando.ui.board.play.diceLevel
import com.jesuslcorominas.mesademando.ui.board.zoomToPlay
import com.jesuslcorominas.mesademando.ui.game.ai.PlaybackFrame
import com.jesuslcorominas.mesademando.ui.game.ai.ReplayUi
import com.jesuslcorominas.mesademando.ui.game.ai.TurnPlayback
import com.jesuslcorominas.mesademando.ui.navigation.BackInterceptor
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import com.jesuslcorominas.mesademando.ui.settings.LocalAnimationLevel
import com.jesuslcorominas.mesademando.ui.settings.LocalSettings
import com.jesuslcorominas.mesademando.ui.settings.OtherTurnPace
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * The replay of the turn of the others in the game HUD: what the panel shows ([ui], null while there is none), the
 * log the board shows instead of the game's ([log]) and what the map marks ([highlights]). [open] starts one.
 */
internal class ReplayState(
    val ui: ReplayUi?,
    val log: PlayLog?,
    val highlights: BoardHighlights?,
    val open: (OtherTurn) -> Unit,
)

/**
 * The replay of a turn of the others over [log], seen by the sides in [own], with the [history] of the same log.
 * It is worked out on [compute], off the main thread, and played by a [TurnPlayback] at the pace of the settings,
 * taking the map to each step; [hold] holds it (a menu is open over the board). «Back» closes it. It never reaches
 * the game: closing it leaves the board on [log] with no marks, and a new log (nothing else changes it while the
 * board only answers looking) lets it go.
 */
@Composable
internal fun rememberReplay(
    data: BoardData,
    log: PlayLog,
    history: List<HistoryTurn>,
    own: Set<Side>,
    camera: BoardCamera,
    hold: Boolean,
    compute: CoroutineDispatcher,
): ReplayState {
    var turn by remember(log) { mutableStateOf<OtherTurn?>(null) }
    val built by produceState<Pair<OtherTurn, TurnReplay?>?>(null, log, turn, compute) {
        val asked = turn
        value = null
        if (asked != null) value = asked to withContext(compute) { TurnReplay.of(log, history, asked, own) }
    }
    val replay = built?.takeIf { it.first == turn }?.second
    val playback = remember(log) { TurnPlayback() }
    var frame by remember(log) { mutableStateOf<PlaybackFrame?>(null) }
    var ended by remember(log) { mutableStateOf(false) }
    var paused by remember(log) { mutableStateOf(false) }
    var runs by remember(log) { mutableIntStateOf(0) }
    val awaiting by playback.awaitingNext.collectAsState()
    val animation by rememberUpdatedState(LocalAnimationLevel.current)
    val dice by rememberUpdatedState(diceLevel(LocalAnimationLevel.current))
    val pace by rememberUpdatedState(
        LocalSettings.current.settings
            .collectAsState()
            .value.otherTurnPace,
    )
    val density = LocalDensity.current.density

    fun close() {
        turn = null
        frame = null
        ended = false
        paused = false
    }

    // A turn the log no longer holds has nothing to play.
    LaunchedEffect(built) { if (built?.let { it.first == turn && it.second == null } == true) close() }
    LaunchedEffect(playback, paused, hold) { playback.pause(paused || hold) }
    // A step that waits for «next» while the pace is no longer the step by step goes on: once the pace leaves it,
    // or once the pause is lifted after it left it. Between the other paces nothing waits, so nothing is cut short.
    LaunchedEffect(playback, pace, paused, awaiting) {
        if (awaiting && pace != OtherTurnPace.STEP && !paused) playback.next()
    }
    LaunchedEffect(replay, runs) {
        val current = replay ?: return@LaunchedEffect
        frame = null
        ended = false
        playback.show(current.start, current.steps, { animation }, { dice }, { replayPace(pace, animation) }) {
            frame = it
        }
        ended = true
    }
    LaunchedEffect(frame) {
        val shown = frame ?: return@LaunchedEffect
        replay?.focusOf(shown.index)?.let { camera.zoomToPlay(data, it, density) }
    }
    BackInterceptor(enabled = turn != null && !hold) { close() }

    val ui =
        turn?.let {
            ReplayUi(
                replay = replay,
                shown = frame?.index ?: -1,
                paused = paused,
                ended = ended,
                awaitingNext = awaiting,
                onPause = { on -> paused = on },
                onNext = playback::next,
                onAgain = {
                    paused = false
                    runs++
                },
                onClose = ::close,
            )
        }
    return ReplayState(
        ui = ui,
        log = if (ui == null) null else frame?.log ?: replay?.start,
        highlights = if (ui == null) null else frame?.highlights,
        open = { asked ->
            close()
            turn = asked
        },
    )
}

/**
 * The pace of a replay: the one of the settings, except with no animations at the normal pace, where the turn of
 * the others goes by at once. A replay at once would show nothing, so it goes at the slow one.
 */
internal fun replayPace(
    pace: OtherTurnPace,
    animation: AnimationLevel,
): OtherTurnPace = if (animation == AnimationLevel.NONE && pace == OtherTurnPace.NORMAL) OtherTurnPace.SLOW else pace

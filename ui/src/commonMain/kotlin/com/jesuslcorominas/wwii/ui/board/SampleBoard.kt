package com.jesuslcorominas.wwii.ui.board

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.ui.board.play.PlayLog
import com.jesuslcorominas.wwii.ui.board.play.PlayableBoard
import com.jesuslcorominas.wwii.ui.board.play.ProvisionalPhaseButton
import com.jesuslcorominas.wwii.ui.resources.Res
import com.jesuslcorominas.wwii.ui.resources.board_error
import com.jesuslcorominas.wwii.ui.resources.board_loading
import org.jetbrains.compose.resources.stringResource

/** Loads [ids] from the resources and the board style, ready to draw. */
suspend fun loadBoardData(ids: GameDataIds): BoardData = BoardData.load(ids) { Res.readBytes(it).decodeToString() }

/**
 * Entry point while there are no menus (#23): the board of the sample campaign with its deployment
 * placed. The navigation replaces this with the game it opens.
 */
@Composable
fun SampleBoard(
    modifier: Modifier = Modifier,
    measureOnStart: Boolean = false,
) {
    var loaded by remember { mutableStateOf<Pair<BoardData, GameState>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        runCatching {
            val data = loadBoardData(SampleCampaign.ids)
            data to SampleDeployment.start(data.context, SampleCampaign.SEED)
        }.onSuccess { loaded = it }
            .onFailure {
                println("Board failed to load: $it")
                failed = true
            }
    }
    val ready = loaded
    when {
        ready != null && measureOnStart ->
            Board(ready.first, ready.second, modifier.fillMaxSize(), measureOnStart = true)
        ready != null -> SampleGame(ready.first, ready.second, modifier)
        failed ->
            Centred(
                modifier,
            ) { Text(stringResource(Res.string.board_error), color = MaterialTheme.colorScheme.error) }
        else ->
            Centred(modifier) {
                CircularProgressIndicator()
                Text(stringResource(Res.string.board_loading))
            }
    }
}

/** The sample game played on the board: every side that plays is moved here, one after another. */
@Composable
private fun SampleGame(
    data: BoardData,
    initial: GameState,
    modifier: Modifier,
) {
    var log by remember(data, initial) { mutableStateOf(PlayLog.of(data.context, initial)) }
    PlayableBoard(
        data = data,
        log = log,
        onLog = { log = it },
        humanSides = initial.turnOrder.toSet(),
        modifier = modifier.fillMaxSize(),
        overlay = {
            ProvisionalPhaseButton(
                log,
                { log = it },
                Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(12.dp),
            )
        },
    )
}

@Composable
private fun Centred(
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.layout
            .Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

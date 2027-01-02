package com.jesuslcorominas.mesademando.ui.board

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.services.CrashReporter
import com.jesuslcorominas.mesademando.ui.LocalAppServices
import com.jesuslcorominas.mesademando.ui.gamedata.DataNames
import com.jesuslcorominas.mesademando.ui.gamedata.ResourceGameData
import com.jesuslcorominas.mesademando.ui.loadOrReport
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.board_error
import com.jesuslcorominas.mesademando.ui.resources.board_loading
import com.jesuslcorominas.mesademando.ui.settings.LocalLanguage
import org.jetbrains.compose.resources.stringResource

/**
 * Loads [ids] from the resources and the board style, named in [language] if the data have it, ready to draw. A
 * broken file of names goes to [crashReporter] and leaves the names of the data.
 */
internal suspend fun loadBoardData(
    ids: GameDataIds,
    language: String,
    crashReporter: CrashReporter,
    names: suspend (String) -> DataNames = ResourceGameData::names,
): BoardData {
    val named = loadOrReport(crashReporter) { ResourceGameData.languages() }.orEmpty().filter { it == language }
    return BoardData.load(ids, named.firstNotNullOfOrNull { loadOrReport(crashReporter) { names(it) } }) {
        Res.readBytes(it).decodeToString()
    }
}

/**
 * The board of the sample campaign with its deployment placed, for the measuring tour
 * (`docs/rendimiento-tablero.md`); the app opens the games the menus start instead.
 */
@Composable
fun SampleBoard(
    modifier: Modifier = Modifier,
    measureOnStart: Boolean = false,
) {
    var loaded by remember { mutableStateOf<Pair<BoardData, GameState>?>(null) }
    var failed by remember { mutableStateOf(false) }
    val language = LocalLanguage.current
    val crashReporter = LocalAppServices.current.crashReporter
    LaunchedEffect(language) {
        runCatching {
            val data = loadBoardData(SampleCampaign.ids, language, crashReporter)
            data to AutoDeployment.start(data.context, SampleCampaign.SEED)
        }.onSuccess { loaded = it }
            .onFailure {
                println("Board failed to load: $it")
                failed = true
            }
    }
    val ready = loaded
    when {
        ready != null -> Board(ready.first, ready.second, modifier.fillMaxSize(), measureOnStart = measureOnStart)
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

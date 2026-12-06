package com.jesuslcorominas.wwii.ui.board.play

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jesuslcorominas.wwii.core.game.GameAction
import com.jesuslcorominas.wwii.ui.resources.Res
import com.jesuslcorominas.wwii.ui.resources.move_provisional_end_phase
import org.jetbrains.compose.resources.stringResource

/**
 * PROVISIONAL, until the HUD of #22 brings the real «next phase» button: closes the current phase of the
 * active side, whatever it is, so the movement of every side can be tried. It shows the raw position
 * (turn, side and phase ids). Delete this file when #22 lands.
 */
@Composable
fun ProvisionalPhaseButton(
    log: PlayLog,
    onLog: (PlayLog) -> Unit,
    modifier: Modifier = Modifier,
) {
    val position = log.state.position
    Button(
        onClick = {
            val step = log.apply(GameAction.EndPhase(log.state.activeSide))
            if (step is PlayLog.Step.Applied) onLog(step.log)
        },
        enabled = !log.state.isOver,
        modifier = modifier.heightIn(min = 44.dp),
    ) {
        // The position goes inside the button, so it reads over any part of the map.
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(Res.string.move_provisional_end_phase))
            Text("${position.turn} · ${position.side.name.lowercase()} · ${position.phase}", fontSize = 11.sp)
        }
    }
}

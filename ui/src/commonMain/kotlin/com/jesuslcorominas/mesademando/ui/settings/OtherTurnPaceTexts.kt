package com.jesuslcorominas.mesademando.ui.settings

import androidx.compose.runtime.Composable
import com.jesuslcorominas.mesademando.ui.components.Segmented
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.pace_normal
import com.jesuslcorominas.mesademando.ui.resources.pace_slow
import com.jesuslcorominas.mesademando.ui.resources.pace_step
import org.jetbrains.compose.resources.stringResource

/** The name of [pace], as the settings and the game show it. */
@Composable
internal fun paceName(pace: OtherTurnPace): String =
    when (pace) {
        OtherTurnPace.NORMAL -> stringResource(Res.string.pace_normal)
        OtherTurnPace.SLOW -> stringResource(Res.string.pace_slow)
        OtherTurnPace.STEP -> stringResource(Res.string.pace_step)
    }

/** The three paces of the turn of the others, side by side, [selected] in brass. */
@Composable
internal fun OtherTurnPaceSegmented(
    selected: OtherTurnPace,
    onSelect: (OtherTurnPace) -> Unit,
) {
    Segmented(OtherTurnPace.entries.map { it to paceName(it) }, selected, onSelect)
}

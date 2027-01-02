package com.jesuslcorominas.mesademando.ui.game.ai

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.pace_button
import com.jesuslcorominas.mesademando.ui.resources.pace_menu_description
import com.jesuslcorominas.mesademando.ui.settings.LocalSettings
import com.jesuslcorominas.mesademando.ui.settings.OtherTurnPace
import com.jesuslcorominas.mesademando.ui.settings.paceName
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import org.jetbrains.compose.resources.stringResource

/**
 * «Pace: normal ▾»: the pace of the turn of the others, chosen during it. It is the setting of the same name, so a
 * change here stays in the settings, and the turn on screen follows it from its next action.
 */
@Composable
internal fun PaceMenu(modifier: Modifier = Modifier) {
    val settings = LocalSettings.current
    val pace =
        settings.settings
            .collectAsState()
            .value.otherTurnPace
    var open by remember { mutableStateOf(false) }
    val name = paceName(pace)
    val description = stringResource(Res.string.pace_menu_description, name)
    Box(modifier) {
        TextButton(
            onClick = { open = true },
            modifier = Modifier.heightIn(min = AppSpacing.touchTarget).semantics { contentDescription = description },
        ) {
            Text("${stringResource(Res.string.pace_button, name)} ▾", color = AppColors.primary)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (option in OtherTurnPace.entries) {
                val chosen = option == pace
                DropdownMenuItem(
                    text = { Text(paceName(option), color = if (chosen) AppColors.primary else AppColors.onSurface) },
                    onClick = {
                        settings.update { it.copy(otherTurnPace = option) }
                        open = false
                    },
                    leadingIcon = { Text(if (chosen) "✓" else " ", color = AppColors.primary) },
                    modifier =
                        Modifier.heightIn(min = AppSpacing.touchTarget).semantics {
                            role = Role.RadioButton
                            selected = chosen
                        },
                )
            }
        }
    }
}

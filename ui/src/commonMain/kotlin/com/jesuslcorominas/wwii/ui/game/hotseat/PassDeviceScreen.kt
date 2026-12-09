package com.jesuslcorominas.wwii.ui.game.hotseat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.core.game.PlayerId
import com.jesuslcorominas.wwii.ui.components.PrimaryButton
import com.jesuslcorominas.wwii.ui.components.SideSwatch
import com.jesuslcorominas.wwii.ui.components.sideName
import com.jesuslcorominas.wwii.ui.newgame.GameSession
import com.jesuslcorominas.wwii.ui.resources.Res
import com.jesuslcorominas.wwii.ui.resources.hud_deployment
import com.jesuslcorominas.wwii.ui.resources.hud_turn
import com.jesuslcorominas.wwii.ui.resources.pass_device_body
import com.jesuslcorominas.wwii.ui.resources.pass_device_ready
import com.jesuslcorominas.wwii.ui.theme.AppColors
import com.jesuslcorominas.wwii.ui.theme.AppSpacing
import com.jesuslcorominas.wwii.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/** Widest the text of the screen grows in a large window. */
private val CONTENT_MAX_WIDTH = 560.dp

/**
 * «Pass the device» (mock `PasaDispositivo`): an opaque layer over the whole game that hides the board until
 * [player], who plays the active side of [state], says they have the device ([onReady]). A transition screen:
 * centered, with one primary action. It takes every touch, so nothing on the board below can be reached.
 */
@Composable
internal fun PassDeviceScreen(
    state: GameState,
    player: PlayerId,
    onReady: () -> Unit,
) {
    val number = GameSession.playerNumber(player) ?: 1
    val side = state.activeSide
    Box(
        Modifier
            .fillMaxSize()
            .background(AppColors.background)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = CONTENT_MAX_WIDTH)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.xxl, vertical = AppSpacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            SideSwatch(side, size = 64.dp)
            Spacer(Modifier.height(AppSpacing.sm))
            Text(
                // Turn 0 is the initial deployment, as in the bar of the HUD.
                (
                    if (state.turn == 0) {
                        stringResource(Res.string.hud_deployment)
                    } else {
                        stringResource(Res.string.hud_turn, state.turn)
                    }
                ).uppercase(),
                style = AppTheme.type.labelSm,
                color = AppColors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Text(
                sideName(side),
                style = AppTheme.type.headlineLg,
                color = AppColors.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(Res.string.pass_device_body, number),
                style = AppTheme.type.bodyLg,
                color = AppColors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(AppSpacing.md))
            PrimaryButton(
                stringResource(Res.string.pass_device_ready, number),
                onReady,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

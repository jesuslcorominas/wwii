package com.jesuslcorominas.mesademando.ui.game.hotseat

import androidx.compose.runtime.Composable
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.pass_device_body
import com.jesuslcorominas.mesademando.ui.resources.pass_device_body_next
import com.jesuslcorominas.mesademando.ui.resources.pass_device_ready
import com.jesuslcorominas.mesademando.ui.resources.pass_device_ready_next
import org.jetbrains.compose.resources.stringResource

/**
 * Who «pass the device» names: a player of the device by number, or, for an id that is not one of them (a game
 * saved by another version, say), the next player with no number, so the screen never shows a wrong one.
 */
internal sealed interface PassDeviceText {
    data class Numbered(
        val number: Int,
    ) : PassDeviceText

    data object Next : PassDeviceText

    @Composable
    fun body(): String =
        when (this) {
            is Numbered -> stringResource(Res.string.pass_device_body, number)
            Next -> stringResource(Res.string.pass_device_body_next)
        }

    @Composable
    fun ready(): String =
        when (this) {
            is Numbered -> stringResource(Res.string.pass_device_ready, number)
            Next -> stringResource(Res.string.pass_device_ready_next)
        }

    companion object {
        fun of(player: PlayerId): PassDeviceText = GameSession.playerNumber(player)?.let(::Numbered) ?: Next
    }
}

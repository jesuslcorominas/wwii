package com.jesuslcorominas.mesademando.ui.game.hotseat

import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.ui.newgame.GameSession

/**
 * When the device has to change hands in a game of several people (hotseat): the board stays hidden until the
 * player of the active side says they have it. Only games with two or more people ([GameSession.isHotseat])
 * ever hand the device over; a game of one person against the AI never does.
 */
internal object Handoff {
    /**
     * The player the device has to go to in [state], or null when the board can be shown. [holder] is the last
     * player who took the device (null when nobody has yet: a game just started or loaded). The device changes
     * hands when the active side is played by a person other than [holder]; never for a side of the AI, between
     * phases of one side or between sides of one player.
     */
    fun due(
        session: GameSession,
        state: GameState,
        holder: PlayerId?,
    ): PlayerId? {
        if (!session.isHotseat || state.isOver) return null
        val player = session.seats.activePlayer(state) ?: return null
        return player.takeIf { it != GameSession.AI && it != holder }
    }
}

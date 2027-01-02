package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.PlayerId

/**
 * Says when what failed is tried again without the player asking for it. Every attempt spends quota, so a failure
 * never leads to the next one: something has to change outside first.
 */
internal class RetryGate {
    private data class Mark(
        val last: Int,
        val state: OnlineGameState,
        val turn: PlayerId?,
        /** In a room, one guest may take the place of another between two looks. */
        val seats: List<PlayerId>,
    )

    private var mark: Mark? = null
    private var returns = 0

    /** Why the last attempt failed, or null if there is nothing to repeat. */
    var error: OnlineError? = null
        private set

    /** An attempt failed with the server having [game]. */
    fun failed(
        error: OnlineError,
        game: OnlineGame,
    ) {
        this.error = error
        mark = game.mark()
    }

    /** Everything is done, or the player asks for it again. */
    fun clear() {
        error = null
        mark = null
        returns = 0
    }

    /** Whether to go on, now that the server has [game]. [backOnline]: what was read before came from the cache. */
    fun opens(
        game: OnlineGame,
        backOnline: Boolean,
    ): Boolean {
        val error = error ?: return true
        if (mark != game.mark()) {
            returns = 0
            return true
        }
        if (error != OnlineError.NoConnection || !backOnline || returns == MAX_RETURNS) return false
        returns++
        return true
    }

    private fun OnlineGame.mark() = Mark(last, state, turn, seats)

    private companion object {
        /** A connection that comes and goes does not repeat the same thing for ever. */
        const val MAX_RETURNS = 3
    }
}

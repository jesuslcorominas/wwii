package com.jesuslcorominas.mesademando.online

/**
 * What the app does by itself with a room that somebody follows, starting it or leaving it: one thing at a time,
 * and a failure never leads to the next attempt ([RetryGate]).
 */
internal class RoomTry {
    private val gate = RetryGate()
    private var attempted: OnlineGame? = null
    private var backMeanwhile = false
    private var started = false

    /** The server says that the room has expired, whatever the clock of the device says. */
    var hasExpired = false
        private set

    /** The server asks for a newer app to start it. */
    var needsUpdate = false
        private set

    /** What to tell the player; what the state of the room says already is left out. */
    val error: OnlineError?
        get() =
            when (val error = gate.error) {
                OnlineError.OutOfDate, OnlineError.RoomExpired, OnlineError.RoomNotFound -> null
                is OnlineError.UpdateRequired -> null
                else -> error
            }

    /** Whether to try now with [game], and if so, notes that it is being done. */
    fun begins(
        game: OnlineGame,
        backOnline: Boolean,
    ): Boolean {
        if (attempted != null) {
            backMeanwhile = backMeanwhile || backOnline
            return false
        }
        if (started || hasExpired || needsUpdate || !gate.opens(game, backOnline)) return false
        attempted = game
        backMeanwhile = false
        return true
    }

    /** It went well. */
    fun done() {
        attempted = null
        started = true
        gate.clear()
    }

    /** It did not. Gives whether the connection came back while it was being tried. */
    fun failed(error: OnlineError): Boolean {
        // With the room as it was then: if it has changed since, there is something new to try.
        attempted?.let { gate.failed(error, it) }
        attempted = null
        when (error) {
            OnlineError.RoomExpired -> hasExpired = true
            is OnlineError.UpdateRequired -> needsUpdate = true
            else -> Unit
        }
        return backMeanwhile
    }

    /** There is nothing to do with the room as it is, or the player asks to try again. */
    fun clear() = gate.clear()
}

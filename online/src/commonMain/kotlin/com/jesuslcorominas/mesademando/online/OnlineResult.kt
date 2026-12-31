package com.jesuslcorominas.mesademando.online

sealed interface OnlineResult<out T> {
    data class Success<T>(
        val value: T,
    ) : OnlineResult<T>

    data class Failure(
        val error: OnlineError,
    ) : OnlineResult<Nothing>
}

/** Why an operation failed (docs/online.md, section 10). */
sealed interface OnlineError {
    /**
     * No network or no answer. The change may be in: the operation is repeated with the same data, which is safe.
     * Also an incomplete list of submissions.
     */
    data object NoConnection : OnlineError

    data object NotSignedIn : OnlineError

    /** The quota of the plan ran out. */
    data object QuotaExceeded : OnlineError

    /** The code does not exist: mistyped, the room was closed or the game has already started. */
    data object RoomNotFound : OnlineError

    /** The code exists, but the room takes nobody else. */
    data object RoomFull : OnlineError

    data object RoomExpired : OnlineError

    /** The creator tries to join their own room. */
    data object OwnRoom : OnlineError

    /** `config/online` asks for more than the compatibility of the game: [required]. */
    data class UpdateRequired(
        val required: Int,
    ) : OnlineError

    data object NotYourTurn : OnlineError

    /** The turn is claimed before its deadline is over. */
    data object DeadlineNotOver : OnlineError

    /** The rival claimed the turn before the submission got in. */
    data object TurnClaimed : OnlineError

    /** The number is taken for another reason, or the game has changed since it was read: read it again. */
    data object OutOfDate : OnlineError

    /** The game is not being played any more. */
    data class GameClosed(
        val state: OnlineGameState,
    ) : OnlineError

    /** Denied, and reading the game again does not explain why. */
    data object Rejected : OnlineError

    data class Unexpected(
        val detail: String,
    ) : OnlineError
}

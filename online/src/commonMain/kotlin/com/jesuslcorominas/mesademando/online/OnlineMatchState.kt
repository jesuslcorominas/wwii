package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.game.Rejection

/** What the screen of an online game shows: one status and the notices that go with it. */
data class OnlineMatchState(
    val status: OnlineStatus = OnlineStatus.Loading,
    val notices: Set<OnlineNotice> = emptySet(),
    /** Names, sides and what was agreed; null until it is read. */
    val game: OnlineGame? = null,
    /** Null until the game is judged, or if this app cannot repeat it. */
    val board: OnlineBoard? = null,
    /** When the turn being played runs out, in epoch milliseconds; null if it does not run or is not known yet. */
    val deadlineAt: Long? = null,
)

/** The game as it is played in this device. */
class OnlineBoard(
    val initial: GameState,
    /** Those already in the server. The ones this device has sent may have no [Submission.at]. */
    val submissions: List<Submission>,
    /** Everything played since [initial]: sent, on its way and the draft. */
    val actions: List<GameAction>,
    /** The first [fixed] actions cannot be undone: they are sent or on their way. */
    val fixed: Int,
    /** The state after [actions]. */
    val state: GameState,
)

/** docs/online.md, section 11. */
sealed interface OnlineStatus {
    /** It is not known yet how the game stands. */
    data object Loading : OnlineStatus

    data object WaitingForRival : OnlineStatus

    data object Starting : OnlineStatus

    /** The half of the seed is not in this device: the room can only be closed. */
    data object CannotStartHere : OnlineStatus

    data object WaitingForStart : OnlineStatus

    data object RoomClosed : OnlineStatus

    data object RoomExpired : OnlineStatus

    data object YourTurn : OnlineStatus

    data class RivalTurn(
        val player: PlayerId,
    ) : OnlineStatus

    /** [author] sent something illegal and the game is not closed yet: nobody plays. */
    data class IllegalSubmission(
        val author: PlayerId,
        val number: Int,
    ) : OnlineStatus

    data object UpdateApp : OnlineStatus

    /** The game is of an older version than the app. */
    data class OlderVersion(
        val canVoid: Boolean,
    ) : OnlineStatus

    /** This app cannot repeat the game: nobody is blamed. */
    data object Unverifiable : OnlineStatus

    data class Finished(
        val result: GameResult,
    ) : OnlineStatus

    /** [loser] left, or closed as not valid a game where everything was legal ([closedLegalGame]). */
    data class Left(
        val loser: PlayerId,
        val closedLegalGame: Boolean,
    ) : OnlineStatus

    data object Voided : OnlineStatus

    /** Closed without a winner because of the submission [number] of [author]. */
    data class Invalid(
        val author: PlayerId,
        val number: Int,
    ) : OnlineStatus
}

/** docs/online.md, section 11. */
sealed interface OnlineNotice {
    /** It is this player's turn and it has run out: the rival can claim it at any moment. */
    data object PastDeadline : OnlineNotice

    /** The turn of [player] has run out: it can be claimed. */
    data class RivalPastDeadline(
        val player: PlayerId,
    ) : OnlineNotice

    /** [player] has lost so many turns running that the game can be given up for them. */
    data class RivalAbsent(
        val player: PlayerId,
    ) : OnlineNotice

    data object Sending : OnlineNotice

    /** Something played here is saved and not sent: nothing else is played until it is solved. */
    data object PendingSubmission : OnlineNotice

    data object NoConnection : OnlineNotice

    /** What is shown may be out of date: it can be looked at, not played. */
    data object Unconfirmed : OnlineNotice

    data object QuotaExceeded : OnlineNotice

    /** What was not sent is lost, because of [reason]. It stays until the next play. */
    data class PlayDiscarded(
        val reason: DiscardReason,
    ) : OnlineNotice

    /** The last turn that ended was lost by [player], in the submission [number]. */
    data class LostTurn(
        val player: PlayerId,
        val number: Int,
        /** Null if this device claimed it and has not read it again. */
        val at: Long?,
    ) : OnlineNotice

    /** Something the app does by itself failed for a reason without a notice of its own. */
    data class Failed(
        val error: OnlineError,
    ) : OnlineNotice
}

sealed interface DiscardReason {
    /** The server did not take it. */
    data class Refused(
        val error: OnlineError,
    ) : DiscardReason

    /** What the device had saved could not be used. */
    data object Unreadable : DiscardReason
}

/** What becomes of a play or a claim. How the sending ends is seen in the state of the match. */
sealed interface PlayOutcome {
    /** Saved as a draft: nothing to send yet. */
    data object Kept : PlayOutcome

    /** Saved and on its way, so the dice can be shown: closing the app does not undo them. */
    data object Committed : PlayOutcome

    /** Nothing has changed. */
    data class Refused(
        val reason: PlayRefusal,
    ) : PlayOutcome
}

sealed interface PlayRefusal {
    /** Not this player's turn, something still to be sent, data not confirmed, or a game closed. */
    data object NotNow : PlayRefusal

    /** The list does not start with what is already played: it was worked out from another position. */
    data object Outdated : PlayRefusal

    /** The action [index] of the list cannot be played. [reason] is null if it is not the engine who refuses it. */
    data class Illegal(
        val index: Int,
        val reason: Rejection?,
    ) : PlayRefusal

    /** The device could not save it. */
    data object NotStored : PlayRefusal

    /** The game has no room for more submissions: it can only be left. */
    data object TooManySubmissions : PlayRefusal
}

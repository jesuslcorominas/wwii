package com.jesuslcorominas.mesademando.online

/** A game in the list. */
data class GameEntry(
    val game: OnlineGame,
    /**
     * Null if it is over and this device has not judged it: it is known by opening it. While it is being played,
     * the turn is the one the document says, which has not been checked.
     */
    val status: OnlineStatus?,
)

/** What a code leads to, before joining (docs/online.md, section 9). */
sealed interface RoomPreview {
    data class Joinable(
        val game: OnlineGame,
    ) : RoomPreview

    /** This player has a seat in it already: it is only to be opened. */
    data class AlreadyIn(
        val game: OnlineGame,
    ) : RoomPreview

    data class NotJoinable(
        val reason: JoinRefusal,
    ) : RoomPreview
}

sealed interface JoinRefusal {
    /** The room does not take anybody, or it could not be read. */
    data class Refused(
        val error: OnlineError,
    ) : JoinRefusal

    /** The game is of a newer version than this app. */
    data object UpdateApp : JoinRefusal

    /** The game is of an older version: whoever created it has to update. */
    data object CreatorMustUpdate : JoinRefusal

    /** It is of the same version, but this app does not have its scenario, ruleset, sides or dice. */
    data object UnknownData : JoinRefusal
}

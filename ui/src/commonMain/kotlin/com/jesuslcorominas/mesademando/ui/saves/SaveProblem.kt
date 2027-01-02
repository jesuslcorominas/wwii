package com.jesuslcorominas.mesademando.ui.saves

/** Why a saved game cannot be listed, loaded or written. Never an exception: the interface shows it. */
sealed interface SaveProblem {
    /** The storage of the platform refused to read or write. */
    data object StorageFailed : SaveProblem

    /** The device or the browser has no room left for the game. */
    data object StorageFull : SaveProblem

    /** The entry is gone (deleted meanwhile). */
    data object Missing : SaveProblem

    /** The header (first line) is not one this version of the app reads. */
    data object UnreadableHeader : SaveProblem

    /** The game is in a format version this version of the app does not read. */
    data class UnsupportedVersion(
        val found: Int,
    ) : SaveProblem

    /** The game text is damaged. */
    data object MalformedGame : SaveProblem

    /** The game is of a campaign or scenario that is not in the data of this version of the app. */
    data class UnknownSetup(
        val setup: String,
    ) : SaveProblem

    /** The data of the game (map, catalog, setup and rules) do not make a valid game any more. */
    data object InvalidContext : SaveProblem

    /** The engine rejects the action at [index] when the game is replayed. */
    data class ReplayRejected(
        val index: Int,
    ) : SaveProblem
}

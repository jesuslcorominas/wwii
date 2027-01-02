package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.PlayerId
import kotlinx.coroutines.flow.StateFlow

/** [name] is null while the player has no profile: the app asks for one and calls [OnlineAccount.rename]. */
data class OnlinePlayer(
    val id: PlayerId,
    val name: String?,
    val anonymous: Boolean,
)

interface OnlineAccount {
    val player: StateFlow<OnlinePlayer?>

    /** Signs in and writes the profile. */
    suspend fun playWithoutAccount(name: String): AccountResult

    /**
     * Signs in or, with an anonymous player, links the account to it. [name] is only for a player without a
     * profile. [idToken] comes from the launcher, which shows the system dialog.
     */
    suspend fun continueWithGoogle(
        idToken: String,
        name: String?,
    ): AccountResult

    /**
     * Leaves the anonymous player for the one that Google account already has. It checks on the server that
     * there are no open games, and returns [AccountResult.OpenGames] without touching anything if there are.
     * The order and what happens if it fails halfway are in docs/online.md, section 12.
     */
    suspend fun switchToGoogle(idToken: String): AccountResult

    /** Confirms who the player is, before deleting anything. Only for a player with Google. */
    suspend fun reauthenticate(idToken: String): AccountResult

    /** Also creates the profile if it is missing. The name copied in each game does not change. */
    suspend fun rename(name: String): AccountResult

    /** Deletes the profile and then the identifier. The games are left before, by whoever calls. */
    suspend fun delete(): AccountResult
}

sealed interface AccountResult {
    data object Done : AccountResult

    data object NoConnection : AccountResult

    /** The quota of the plan ran out. */
    data object QuotaExceeded : AccountResult

    /** Signed in, but there is no profile and no name was given: ask for it and call `rename`. */
    data object NameNeeded : AccountResult

    /** That Google account already has a player. */
    data object AlreadyInUse : AccountResult

    /** There are rooms or games not over: nothing has been changed. */
    data object OpenGames : AccountResult

    /** The Google account confirmed is not the one of this player. */
    data object OtherAccount : AccountResult

    /** Too long since the last confirmation: call `reauthenticate`. */
    data object SignInAgain : AccountResult

    /** The data is gone, but the empty identifier could not be deleted. */
    data object IdentifierKept : AccountResult

    /** Also without a session, or with a name that is not valid: the app checks both before. */
    data class Unexpected(
        val detail: String,
    ) : AccountResult
}

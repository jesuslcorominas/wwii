package com.jesuslcorominas.mesademando.online.memory

import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.online.AccountResult
import com.jesuslcorominas.mesademando.online.OnlineAccount
import com.jesuslcorominas.mesademando.online.OnlinePlayer
import com.jesuslcorominas.mesademando.online.isOver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [OnlineAccount] of the device [client]. The `idToken` is the name of the Google account, whatever it is. The
 * session is the device's; the profile and which player each Google account has are the server's.
 */
internal class InMemoryAccount(
    private val client: InMemoryClient,
) : OnlineAccount {
    private val session = MutableStateFlow<OnlinePlayer?>(null)
    private val server get() = client.server

    /** Step where the next `switchToGoogle` fails. */
    var failure: SwitchStep? = null
    var confirmationExpired = false

    override val player: StateFlow<OnlinePlayer?> = session.asStateFlow()

    override suspend fun playWithoutAccount(name: String): AccountResult =
        connected {
            if (!isName(name)) return INVALID_NAME
            val current = session.value
            session.value =
                server.transact { data ->
                    if (current == null) {
                        val (created, id) = data.withNewPlayer()
                        created.withProfile(id, name) to OnlinePlayer(id, name, anonymous = true)
                    } else {
                        // The session goes on: only the profile it may lack is written.
                        val kept = data.profiles[current.id] ?: name
                        data.withProfile(current.id, kept) to current.copy(name = kept)
                    }
                }
            AccountResult.Done
        }

    override suspend fun continueWithGoogle(
        idToken: String,
        name: String?,
    ): AccountResult =
        connected {
            if (name != null && !isName(name)) return INVALID_NAME
            val current = session.value
            val (signedIn, result) =
                server.transact { data ->
                    val owner = data.google[idToken]
                    when {
                        current == null -> data.signIn(idToken, name)
                        owner == current.id -> data.withPlayer(current.id, name)
                        !current.anonymous -> data to (current to AccountResult.OtherAccount)
                        owner != null -> data to (current to AccountResult.AlreadyInUse)
                        else -> data.copy(google = data.google + (idToken to current.id)).withPlayer(current.id, name)
                    }
                }
            session.value = signedIn
            result
        }

    override suspend fun switchToGoogle(idToken: String): AccountResult =
        connected {
            val current = session.value ?: return NOT_SIGNED_IN
            if (!current.anonymous) return AccountResult.Unexpected("the player is not anonymous")
            val failAt = failure.also { failure = null }
            val open =
                server.data.value.games.values
                    .any { current.id in it.seats && !it.state.isOver }
            if (open) return AccountResult.OpenGames

            if (failAt == SwitchStep.FORGET_NAMES) return AccountResult.NoConnection
            server.transact { it.withoutNamesOf(current.id) to Unit }
            if (failAt == SwitchStep.DELETE_PROFILE) return AccountResult.NoConnection
            server.transact { it.copy(profiles = it.profiles - current.id) to Unit }
            if (failAt == SwitchStep.SIGN_IN) {
                // Still the anonymous player: its profile is written again.
                current.name?.let { name -> server.transact { it.withProfile(current.id, name) to Unit } }
                return AccountResult.NoConnection
            }
            val (signedIn, result) = server.transact { it.signIn(idToken, name = null) }
            session.value = signedIn
            val kept = failAt == SwitchStep.DELETE_IDENTIFIER && result == AccountResult.Done
            if (kept) AccountResult.IdentifierKept else result
        }

    override suspend fun reauthenticate(idToken: String): AccountResult =
        connected {
            val current = session.value ?: return NOT_SIGNED_IN
            if (server.data.value.google[idToken] != current.id) return AccountResult.OtherAccount
            confirmationExpired = false
            AccountResult.Done
        }

    override suspend fun rename(name: String): AccountResult =
        connected {
            val current = session.value ?: return NOT_SIGNED_IN
            if (!isName(name)) return INVALID_NAME
            server.transact { it.withProfile(current.id, name) to Unit }
            session.value = current.copy(name = name)
            AccountResult.Done
        }

    override suspend fun delete(): AccountResult =
        connected {
            val current = session.value ?: return NOT_SIGNED_IN
            server.transact { it.copy(profiles = it.profiles - current.id) to Unit }
            if (confirmationExpired && !current.anonymous) {
                session.value = current.copy(name = null)
                return AccountResult.SignInAgain
            }
            server.transact { data -> data.copy(google = data.google.filterValues { it != current.id }) to Unit }
            session.value = null
            if (confirmationExpired) AccountResult.IdentifierKept else AccountResult.Done
        }

    private inline fun connected(operation: () -> AccountResult): AccountResult =
        when {
            !client.connected -> AccountResult.NoConnection
            server.quotaExceeded -> AccountResult.QuotaExceeded
            else -> operation()
        }

    /** The player of [google], created if it has none, and what its session needs. */
    private fun ServerData.signIn(
        google: String,
        name: String?,
    ): Pair<ServerData, Pair<OnlinePlayer, AccountResult>> {
        this.google[google]?.let { return withPlayer(it, name) }
        val (created, id) = withNewPlayer()
        return created.copy(google = created.google + (google to id)).withPlayer(id, name)
    }

    /** The session of [id], who has Google: [name] only counts if there is no profile. */
    private fun ServerData.withPlayer(
        id: PlayerId,
        name: String?,
    ): Pair<ServerData, Pair<OnlinePlayer, AccountResult>> {
        val known = profiles[id] ?: name
        val signedIn = OnlinePlayer(id, known, anonymous = false)
        return if (known == null) {
            this to (signedIn to AccountResult.NameNeeded)
        } else {
            withProfile(id, known) to (signedIn to AccountResult.Done)
        }
    }

    private fun ServerData.withNewPlayer(): Pair<ServerData, PlayerId> =
        copy(created = created + 1) to PlayerId("player-${created + 1}")

    private fun ServerData.withProfile(
        id: PlayerId,
        name: String,
    ) = copy(profiles = profiles + (id to name))

    private fun ServerData.withoutNamesOf(id: PlayerId) =
        copy(
            games =
                games.mapValues { (_, game) ->
                    if (id in game.seats) game.copy(names = game.names + (id to null)) else game
                },
        )

    private companion object {
        val NOT_SIGNED_IN = AccountResult.Unexpected("not signed in")
        val INVALID_NAME = AccountResult.Unexpected("invalid name")
    }
}

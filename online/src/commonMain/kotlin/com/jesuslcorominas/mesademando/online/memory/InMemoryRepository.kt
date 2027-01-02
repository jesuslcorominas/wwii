package com.jesuslcorominas.mesademando.online.memory

import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.online.GameCode
import com.jesuslcorominas.mesademando.online.OnlineError
import com.jesuslcorominas.mesademando.online.OnlineGame
import com.jesuslcorominas.mesademando.online.OnlineGameId
import com.jesuslcorominas.mesademando.online.OnlineGameRepository
import com.jesuslcorominas.mesademando.online.OnlineGameSetup
import com.jesuslcorominas.mesademando.online.OnlineResult
import com.jesuslcorominas.mesademando.online.Submission
import com.jesuslcorominas.mesademando.online.isOver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformWhile

/** [OnlineGameRepository] of the device [client]. */
internal class InMemoryRepository(
    private val client: InMemoryClient,
) : OnlineGameRepository {
    private val server get() = client.server

    override fun observeOpenGames(): Flow<OnlineResult<List<OnlineGame>>> =
        observe { me, data, fromCache ->
            val games = data.gamesOf(me) { !it.state.isOver }
            if (fromCache) {
                OnlineResult.Success(games.filter { client.hasSeen(it.id) }.map { it.copy(fromCache = true) })
            } else {
                client.remember(games.map { it.id })
                OnlineResult.Success(games)
            }
        }

    override fun observeGame(id: OnlineGameId): Flow<OnlineResult<OnlineGame>> =
        observe { me, data, fromCache ->
            val game = data.games[id]
            when {
                fromCache ->
                    if (game != null && client.hasSeen(id) && game.isReadableBy(me)) {
                        OnlineResult.Success(game.copy(fromCache = true))
                    } else {
                        failure(OnlineError.NoConnection)
                    }
                game == null -> failure(OnlineError.RoomNotFound)
                !game.isReadableBy(me) -> failure(OnlineError.RoomFull)
                else -> {
                    client.remember(listOf(id))
                    OnlineResult.Success(game)
                }
            }
        }.transformWhile { result ->
            emit(result)
            result != failure(OnlineError.RoomNotFound) && result != failure(OnlineError.RoomFull)
        }

    override suspend fun closedGames(after: OnlineGame?): OnlineResult<List<OnlineGame>> =
        read { me, data ->
            val closed = data.gamesOf(me) { it.state.isOver }
            val rest = if (after == null) closed else closed.filter { NEWEST_FIRST.compare(it, after) > 0 }
            OnlineResult.Success(rest.take(PAGE))
        }

    override suspend fun submissionsAfter(
        id: OnlineGameId,
        number: Int,
        last: Int,
    ): OnlineResult<List<Submission>> =
        read { me, data ->
            val game = data.games[id]
            val wanted = data.submissions[id].orEmpty().filter { it.number in number + 1..last }
            when {
                game == null -> failure(OnlineError.RoomNotFound)
                me !in game.seats -> failure(OnlineError.Rejected)
                wanted.map { it.number } != (number + 1..last).toList() -> failure(OnlineError.NoConnection)
                else -> OnlineResult.Success(wanted)
            }
        }

    override suspend fun create(
        id: OnlineGameId,
        setup: OnlineGameSetup,
        name: String,
        seedHash: String,
    ): OnlineResult<OnlineGame> =
        when (val result = write { create(id, setup, name, seedHash, server.newCode) }) {
            is OnlineResult.Failure -> result
            is OnlineResult.Success ->
                result.value.games[id]
                    ?.let { OnlineResult.Success(it) }
                    ?: failure(OnlineError.RoomNotFound)
        }

    override suspend fun find(code: GameCode): OnlineResult<OnlineGame> =
        read { me, data ->
            val game = data.codes[code]?.let(data.games::get)
            val issue = if (game == null) OnlineError.RoomNotFound else rules(data, me).roomIssue(game)
            if (game == null || issue != null) {
                failure(issue ?: OnlineError.RoomNotFound)
            } else {
                client.remember(listOf(game.id))
                OnlineResult.Success(game)
            }
        }

    override suspend fun join(
        id: OnlineGameId,
        name: String,
        seedHalf: String,
    ): OnlineResult<Unit> = write { join(id, name, seedHalf) }.done()

    override suspend fun leave(id: OnlineGameId): OnlineResult<Unit> = write { leave(id) }.done()

    override suspend fun closeRoom(id: OnlineGameId): OnlineResult<Unit> = write { closeRoom(id) }.done()

    override suspend fun start(
        id: OnlineGameId,
        seedHalf: String,
    ): OnlineResult<Unit> = write { start(id, seedHalf) }.done()

    override suspend fun submit(
        id: OnlineGameId,
        submission: Submission,
    ): OnlineResult<Unit> = write { submit(id, submission) }.done()

    override suspend fun abandon(id: OnlineGameId): OnlineResult<Unit> = write { abandon(id) }.done()

    override suspend fun dismiss(
        id: OnlineGameId,
        absent: PlayerId,
    ): OnlineResult<Unit> = write { dismiss(id, absent) }.done()

    override suspend fun voidOutdated(id: OnlineGameId): OnlineResult<Unit> = write { voidOutdated(id) }.done()

    override suspend fun invalidate(
        id: OnlineGameId,
        submission: Int,
    ): OnlineResult<Unit> = write { invalidate(id, submission) }.done()

    override suspend fun forgetName(id: OnlineGameId): OnlineResult<Unit> = write { forgetName(id) }.done()

    override suspend fun requiredCompat(): OnlineResult<Int> =
        read { _, _ ->
            server.requiredCompat
                ?.let { OnlineResult.Success(it) }
                ?: failure(OnlineError.Unexpected("config/online is missing"))
        }

    /** What [view] gives of the server or, without connection, of the cache; again each time it changes. */
    private fun <T> observe(
        view: (me: PlayerId, data: ServerData, fromCache: Boolean) -> OnlineResult<T>,
    ): Flow<OnlineResult<T>> =
        combine(
            server.data,
            server.quotaState,
            client.cached,
            client.account.player,
        ) { data, quotaExceeded, cached, player ->
            when {
                player == null -> failure(OnlineError.NotSignedIn)
                cached != null -> view(player.id, cached, true)
                quotaExceeded -> failure(OnlineError.QuotaExceeded)
                else -> view(player.id, data, false)
            }
        }.distinctUntilChanged()

    private inline fun <T> read(view: (me: PlayerId, data: ServerData) -> OnlineResult<T>): OnlineResult<T> {
        val me =
            client.account.player.value
                ?.id ?: return failure(OnlineError.NotSignedIn)
        return connectionIssue()?.let(::failure) ?: view(me, server.data.value)
    }

    /** Runs [operation] as a transaction and gives the data after it. */
    private suspend fun write(operation: GameRules.() -> Step): OnlineResult<ServerData> {
        val me =
            client.account.player.value
                ?.id ?: return failure(OnlineError.NotSignedIn)
        connectionIssue()?.let { return failure(it) }
        val result =
            server.transact { data ->
                when (val step = rules(data, me).operation()) {
                    is Step.Write -> step.data to OnlineResult.Success(step.data)
                    Step.AlreadyDone -> data to OnlineResult.Success(data)
                    is Step.Refused -> data to failure(step.error)
                }
            }
        return if (client.takeLostResponse()) failure(OnlineError.NoConnection) else result
    }

    private fun connectionIssue(): OnlineError? =
        when {
            !client.connected -> OnlineError.NoConnection
            server.quotaExceeded -> OnlineError.QuotaExceeded
            else -> null
        }

    private fun rules(
        data: ServerData,
        me: PlayerId,
    ) = GameRules(data, me, server.clock(), server.requiredCompat)

    private fun ServerData.gamesOf(
        player: PlayerId,
        which: (OnlineGame) -> Boolean,
    ) = games.values.filter { player in it.seats && which(it) }.sortedWith(NEWEST_FIRST)

    private fun OnlineResult<ServerData>.done(): OnlineResult<Unit> =
        when (this) {
            is OnlineResult.Failure -> this
            is OnlineResult.Success -> OnlineResult.Success(Unit)
        }

    private fun failure(error: OnlineError) = OnlineResult.Failure(error)

    private companion object {
        const val PAGE = 20
        val NEWEST_FIRST = compareByDescending<OnlineGame> { it.updatedAt }.thenBy { it.id.value }
    }
}

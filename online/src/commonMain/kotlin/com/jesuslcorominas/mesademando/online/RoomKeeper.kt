package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.game.Sha256
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Whether this device has the half of the seed that starts a room. */
internal enum class RoomHalf { GOOD, MISSING, UNKNOWN }

/** What comes out of starting a room. */
internal sealed interface RoomStart {
    data object Done : RoomStart

    /** This device cannot: it does not have the half of the seed. */
    data object NoHalf : RoomStart

    data class Failed(
        val error: OnlineError,
    ) : RoomStart
}

/**
 * Creates, starts and closes the rooms of this device. The list, the room and the opening of the app all start
 * rooms through it, so there is only one attempt at a time for each one.
 *
 * What it does lives in [scope]: whoever asked may go away. The half of a seed is only removed once the server
 * says it is of no use: one too many costs a reading, and one too few leaves a room that cannot start.
 */
internal class RoomKeeper(
    private val repository: OnlineGameRepository,
    private val me: PlayerId,
    private val seeds: RoomSeeds,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val clock: () -> Long,
    private val appCompat: () -> Int,
) {
    /** Guards what follows; nothing waits for the network with it. */
    private val table = Mutex()
    private val locks = mutableMapOf<OnlineGameId, Mutex>()
    private val attempts = mutableMapOf<OnlineGameId, CompletableDeferred<RoomStart>>()
    private val started = mutableSetOf<OnlineGameId>()

    /** Those somebody has already tried to start here, well or not. */
    private val tried = mutableSetOf<OnlineGameId>()

    /**
     * Those this process has tried to create. One of them that is not in the server may still get there late, so
     * its half is not removed for that.
     */
    private val created = mutableSetOf<OnlineGameId>()

    suspend fun create(
        id: OnlineGameId,
        setup: OnlineGameSetup,
        name: String,
    ): OnlineResult<OnlineGame> =
        inApp {
            alone(id) {
                table.withLock { created += id }
                when (val half = seeds.halfFor(id)) {
                    null ->
                        OnlineResult.Failure(
                            OnlineError.Unexpected("the device could not save the half of the seed"),
                        )
                    else -> repository.create(id, setup, name, Sha256.hex(half))
                }
            }
        }

    /** Starts the room [game]. If it is being started already, this is the same attempt. */
    suspend fun start(game: OnlineGame): RoomStart =
        table
            .withLock {
                attempts[game.id] ?: CompletableDeferred<RoomStart>().also { attempt ->
                    attempts[game.id] = attempt
                    tried += game.id
                    scope
                        .launch(dispatcher) {
                            val result = alone(game.id) { startAlone(game) }
                            table.withLock { attempts -= game.id }
                            attempt.complete(result)
                        }.invokeOnCompletion { attempt.complete(RoomStart.Failed(APP_ENDED)) }
                }
            }.await()

    suspend fun close(id: OnlineGameId): OnlineResult<Unit> =
        inApp {
            alone(id) {
                repository.closeRoom(id).also { if (it is OnlineResult.Success) seeds.remove(id) }
            }
        }

    suspend fun leave(id: OnlineGameId): OnlineResult<Unit> = inApp { repository.leave(id) }

    suspend fun join(
        id: OnlineGameId,
        name: String,
        half: String,
    ): OnlineResult<Unit> = inApp { repository.join(id, name, half) }

    suspend fun half(game: OnlineGame): RoomHalf {
        // In this order: starting notes the room before removing its half, and it may be happening now.
        val halves = seeds.read()
        return when {
            table.withLock { game.id in started } -> RoomHalf.GOOD
            halves == null -> RoomHalf.UNKNOWN
            halves[game.id]?.let(Sha256::hex) == game.seedHash -> RoomHalf.GOOD
            else -> RoomHalf.MISSING
        }
    }

    /** The server has the game [id] started: its half is there already. */
    suspend fun hasStarted(id: OnlineGameId) = seeds.remove(id)

    /** Looks once at each room with a half in this device, and starts those that are ready. */
    suspend fun checkPending() {
        val halves = seeds.read().orEmpty()
        coroutineScope {
            for (id in halves.keys) launch { check(id) }
        }
    }

    private suspend fun check(id: OnlineGameId) {
        val ready =
            alone(id) {
                val read =
                    withTimeoutOrNull(CHECK_MILLIS) {
                        repository.observeGame(id).firstOrNull { it is OnlineResult.Failure || !it.isFromCache }
                    }
                when {
                    read is OnlineResult.Success && !read.value.state.isRoom -> null.also { seeds.remove(id) }
                    read is OnlineResult.Success -> read.value.takeIf { it.isStartableBy(me, appCompat(), clock()) }
                    read == NOT_FOUND && !table.withLock { id in created } -> null.also { seeds.remove(id) }
                    else -> null
                }
            }
        // If the list or the room got there first, a failure of theirs is not a reason to try again.
        if (ready != null && !table.withLock { id in tried }) start(ready)
    }

    private suspend fun startAlone(game: OnlineGame): RoomStart {
        if (table.withLock { game.id in started }) return RoomStart.Done
        val halves = seeds.read() ?: return RoomStart.Failed(UNREADABLE)
        val half = halves[game.id]?.takeIf { Sha256.hex(it) == game.seedHash } ?: return RoomStart.NoHalf
        return when (val result = repository.start(game.id, half)) {
            is OnlineResult.Failure -> RoomStart.Failed(result.error)
            is OnlineResult.Success -> {
                table.withLock { started += game.id }
                seeds.remove(game.id)
                RoomStart.Done
            }
        }
    }

    /** Creating, starting, closing and checking the same room wait for each other; two rooms do not. */
    private suspend fun <T> alone(
        id: OnlineGameId,
        operation: suspend () -> T,
    ): T = table.withLock { locks.getOrPut(id) { Mutex() } }.withLock { operation() }

    /** Does [operation] to its end even if whoever waits for it is cancelled. */
    private suspend fun <T> inApp(operation: suspend () -> OnlineResult<T>): OnlineResult<T> {
        val reply = CompletableDeferred<OnlineResult<T>>()
        scope
            .launch(dispatcher) { reply.complete(operation()) }
            .invokeOnCompletion { reply.complete(OnlineResult.Failure(APP_ENDED)) }
        return reply.await()
    }

    private val OnlineResult<OnlineGame>.isFromCache: Boolean
        get() = this is OnlineResult.Success && value.fromCache

    private companion object {
        /** Without connection there may be no answer at all, and the room is not kept waiting. */
        const val CHECK_MILLIS = 15_000L
        val NOT_FOUND = OnlineResult.Failure(OnlineError.RoomNotFound)
        val APP_ENDED = OnlineError.Unexpected("the app has ended")
        val UNREADABLE = OnlineError.Unexpected("the device could not read the half of the seed")
    }
}

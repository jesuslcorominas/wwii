package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.PlayerId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** The open games of [me] while somebody looks at them, starting the rooms that are ready. */
internal class OpenList(
    private val me: PlayerId,
    private val repository: OnlineGameRepository,
    private val rooms: RoomKeeper,
    private val clock: () -> Long,
    private val appCompat: Int,
) {
    private sealed interface Event {
        class Listed(
            val result: OnlineResult<List<OnlineGame>>,
        ) : Event

        class Started(
            val id: OnlineGameId,
            val result: RoomStart,
        ) : Event
    }

    private val events = Channel<Event>(Channel.UNLIMITED)
    private var games = emptyList<OnlineGame>()
    private val tries = mutableMapOf<OnlineGameId, RoomTry>()
    private var offline = false

    private fun tryOf(id: OnlineGameId) = tries.getOrPut(id) { RoomTry() }

    private suspend fun CoroutineScope.look(result: OnlineResult<List<OnlineGame>>): OnlineResult<List<GameEntry>> {
        if (result is OnlineResult.Failure) {
            offline = true
            return result
        }
        games = (result as OnlineResult.Success).value
        val wasOffline = offline
        offline = games.any { it.fromCache }
        for (game in games) startIfReady(game, backOnline = wasOffline && !offline)
        return OnlineResult.Success(entries())
    }

    private suspend fun CoroutineScope.startIfReady(
        game: OnlineGame,
        backOnline: Boolean,
    ) {
        if (game.fromCache || game.seats.first() != me) return
        if (!game.state.isRoom) return rooms.hasStarted(game.id)
        val room = tryOf(game.id)
        if (!game.isStartableBy(me, appCompat, clock()) || rooms.half(game) == RoomHalf.MISSING) return room.clear()
        // Leaving the list does not stop it: only whoever waits for it is gone. The list may have ended by then.
        if (room.begins(game, backOnline)) launch { events.trySend(Event.Started(game.id, rooms.start(game))) }
    }

    private suspend fun CoroutineScope.started(event: Event.Started): OnlineResult<List<GameEntry>> {
        val room = tryOf(event.id)
        val back =
            when (val result = event.result) {
                RoomStart.Done -> false.also { room.done() }
                RoomStart.NoHalf -> false.also { room.failed(OnlineError.OutOfDate) }
                is RoomStart.Failed -> room.failed(result.error)
            }
        games.firstOrNull { it.id == event.id }?.let { startIfReady(it, back) }
        return OnlineResult.Success(entries())
    }

    private suspend fun entries(): List<GameEntry> = games.map { GameEntry(it, statusOfOpen(it)) }

    private suspend fun statusOfOpen(game: OnlineGame): OnlineStatus {
        if (!game.state.isRoom) return statusInList(game, me, appCompat)
        val half = if (game.needsHalfOf(me)) rooms.half(game) else RoomHalf.UNKNOWN
        return roomStatusOf(game, me, half, appCompat, clock(), tries[game.id])
    }

    fun follow(): Flow<OnlineResult<List<GameEntry>>> =
        channelFlow {
            launch {
                repository.observeOpenGames().collect { events.send(Event.Listed(it)) }
                events.close()
            }
            for (event in events) {
                when (event) {
                    is Event.Listed -> send(look(event.result))
                    // Without the last list, what is shown is why there is none.
                    is Event.Started -> started(event).let { if (!offline) send(it) }
                }
            }
        }.distinctUntilChanged()
}

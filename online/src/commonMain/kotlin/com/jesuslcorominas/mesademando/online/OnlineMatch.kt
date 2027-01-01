package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.PlayerId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Something asked of a match. They are done one after another, in the order asked ([MatchLoop]). */
internal sealed interface Order {
    /** Answers that it was not done, because the match has ended. */
    fun refuse() = Unit

    /** What the listening number [listening] gives. */
    class Received(
        val listening: Int,
        val result: OnlineResult<OnlineGame>,
    ) : Order

    data object Retry : Order

    /** The deadline of the turn, or the one of the room, has gone by. */
    data object DeadlinePassed : Order

    /** The app has tried to start the room. */
    class Started(
        val result: RoomStart,
    ) : Order

    /** The app has tried to leave a room that has expired. */
    class LeftExpired(
        val result: OnlineResult<Unit>,
    ) : Order

    /** The player has left the room, or closed it. */
    data object LeftRoom : Order

    class Play(
        val actions: List<GameAction>,
        val reply: CompletableDeferred<PlayOutcome>,
    ) : Order {
        override fun refuse() {
            reply.complete(PlayOutcome.Refused(PlayRefusal.NotNow))
        }
    }

    class Claim(
        val reply: CompletableDeferred<PlayOutcome>,
    ) : Order {
        override fun refuse() {
            reply.complete(PlayOutcome.Refused(PlayRefusal.NotNow))
        }
    }

    /** Closes the game with [operation], which leaves it as [closed] says. */
    class Close(
        val reply: CompletableDeferred<OnlineResult<Unit>>,
        val closed: (OnlineGame) -> OnlineGame,
        val operation: suspend (OnlineGameRepository) -> OnlineResult<Unit>,
    ) : Order {
        override fun refuse() {
            reply.complete(MATCH_ENDED)
        }
    }
}

private val MATCH_ENDED: OnlineResult<Unit> = OnlineResult.Failure(OnlineError.Unexpected("the match is closed"))

/**
 * An online game open in this device. What is asked of it goes on even if whoever asked is cancelled, and its
 * functions can be called from the main thread. It is taken from [OnlineGames.match].
 */
class OnlineMatch internal constructor(
    private val id: OnlineGameId,
    private val player: PlayerId,
    scope: CoroutineScope,
    dispatcher: CoroutineDispatcher,
    /** The one of the same game that was open before: its sending ends first, so there are never two. */
    previous: OnlineMatch?,
    private val rooms: RoomKeeper,
    loop: (MutableStateFlow<OnlineMatchState>, CoroutineScope, (Order) -> Unit) -> MatchLoop,
) {
    private val orders = Channel<Order>(Channel.UNLIMITED)
    private val shown = MutableStateFlow(OnlineMatchState())
    private val current = MutableStateFlow<Order?>(null)
    private val retryAsked = MutableStateFlow(false)
    private val job: Job
    private var closed = false
    private var left = false

    val state: StateFlow<OnlineMatchState> = shown.asStateFlow()

    init {
        job =
            scope.launch(dispatcher) {
                previous?.job?.join()
                val match = loop(shown, this) { orders.trySend(it) }
                match.open()
                for (order in orders) {
                    current.value = order
                    if (order == Order.Retry) retryAsked.value = false
                    match.handle(order)
                }
                match.end()
            }
        // Also when the scope is cancelled, before it starts or halfway: nobody is left waiting.
        job.invokeOnCompletion {
            orders.close()
            current.value?.refuse()
            while (true) (orders.tryReceive().getOrNull() ?: break).refuse()
            shown.update { it.copy(notices = it.notices.afterSending()) }
        }
    }

    internal val isOpen: Boolean get() = job.isActive && !closed

    /** Whether this player has no seat in the room, as far as it is known here. */
    internal val isOut: Boolean
        get() = left || state.value.status.let { it == OnlineStatus.RoomClosed || it == OnlineStatus.RoomExpired }

    /**
     * Plays [actions], the whole game since its first action: what follows `board.fixed` is what is new, and
     * undoing is a shorter list. Sends what has to be sent and keeps the rest. It answers once it is saved: the
     * dice are shown only after [PlayOutcome.Committed].
     */
    suspend fun play(actions: List<GameAction>): PlayOutcome = askToPlay { Order.Play(actions.toList(), it) }

    /** Claims the turn of the rival, whose deadline is over. */
    suspend fun claim(): PlayOutcome = askToPlay { Order.Claim(it) }

    /** Leaves the game: the rival wins. It can be done whatever is still to be sent, which is lost. */
    suspend fun abandon(): OnlineResult<Unit> =
        close({ it.copy(state = OnlineGameState.ABANDONED, left = player, closedBy = player) }) { it.abandon(id) }

    /** Gives the game up for [absent], who has lost too many turns running. */
    suspend fun dismiss(absent: PlayerId): OnlineResult<Unit> =
        close({ it.copy(state = OnlineGameState.ABANDONED, left = absent, closedBy = player) }) {
            it.dismiss(id, absent)
        }

    /** Closes without a winner a game of an older version. */
    suspend fun voidOutdated(): OnlineResult<Unit> =
        close({ it.copy(state = OnlineGameState.VOIDED, closedBy = player) }) { it.voidOutdated(id) }

    /** Gives up the seat of a guest in a room that has not started. */
    suspend fun leave(): OnlineResult<Unit> = leaveRoom { rooms.leave(id) }

    /** Deletes a room that has not started. Only for who created it. */
    suspend fun closeRoom(): OnlineResult<Unit> = leaveRoom { rooms.close(id) }

    /**
     * Tries again what failed. Also when the app comes back to the foreground. Asking again while it is being tried
     * does nothing: each attempt may take seconds, and whatever is asked next would wait for all of them.
     */
    fun retry() {
        if (OnlineNotice.Sending in state.value.notices) return
        if (retryAsked.compareAndSet(expect = false, update = true)) orders.trySend(Order.Retry)
    }

    /** When the screen goes: nothing more is taken, but what is being sent is finished. */
    fun close() {
        closed = true
        orders.close()
    }

    /** It does not go through the queue: it may have to wait for the room to finish starting. */
    private suspend fun leaveRoom(operation: suspend () -> OnlineResult<Unit>): OnlineResult<Unit> {
        if (!isOpen) return MATCH_ENDED
        return operation().also {
            if (it is OnlineResult.Success) {
                left = true
                orders.trySend(Order.LeftRoom)
            }
        }
    }

    private suspend fun askToPlay(order: (CompletableDeferred<PlayOutcome>) -> Order): PlayOutcome {
        // A quick answer while the queue waits for the network; the order is checked again when its turn comes.
        val busy = state.value.notices.any { it == OnlineNotice.Sending || it == OnlineNotice.PendingSubmission }
        if (busy) return PlayOutcome.Refused(PlayRefusal.NotNow)
        return ask(PlayOutcome.Refused(PlayRefusal.NotNow), order)
    }

    private suspend fun close(
        closed: (OnlineGame) -> OnlineGame,
        operation: suspend (OnlineGameRepository) -> OnlineResult<Unit>,
    ): OnlineResult<Unit> = ask(MATCH_ENDED) { Order.Close(it, closed, operation) }

    private suspend fun <T> ask(
        ended: T,
        order: (CompletableDeferred<T>) -> Order,
    ): T {
        val reply = CompletableDeferred<T>()
        return if (orders.trySend(order(reply)).isSuccess) reply.await() else ended
    }
}

/** Nothing is being sent any more: if it was, it is still to be sent. */
private fun Set<OnlineNotice>.afterSending(): Set<OnlineNotice> =
    if (OnlineNotice.Sending in this) this - OnlineNotice.Sending + OnlineNotice.PendingSubmission else this

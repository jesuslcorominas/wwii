package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.PlayerId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/**
 * The online games of [player] in this device. There is one for each session, and it is used from the main
 * thread.
 *
 * @param engineFor gives the engine of a scenario and a ruleset, or null if the app does not have them. It does
 * not throw.
 * @param scope has to outlive the screens: turning the device or leaving the game does not stop what is being sent.
 * @param clock the time of the device, in epoch milliseconds. It only warns: the server decides.
 * @param randomHex gives 32 hexadecimal digits that cannot be guessed.
 */
class OnlineGames(
    private val repository: OnlineGameRepository,
    private val player: PlayerId,
    private val store: OnlineStore,
    private val engineFor: suspend (OnlineGameSetup) -> GameEngine?,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val clock: () -> Long,
    private val randomHex: () -> String = ::secureHex,
) {
    private val seeds = RoomSeeds(store, player, randomHex)
    private val rooms = RoomKeeper(repository, player, seeds, scope, dispatcher, clock) { appCompat }
    private val ends = JudgedEndStore(store, player)
    private var pendingChecked = false
    private val matches = mutableMapOf<OnlineGameId, OnlineMatch>()

    /** Changed only by the tests, to have games of other versions. */
    internal var appCompat = ONLINE_COMPAT

    /** Changed only by the tests, to get there without a thousand submissions. */
    internal var maxSubmissions = MAX_SUBMISSIONS

    /**
     * The open games, newest first. It is followed only while the list is seen, because it spends readings: the
     * rooms of this player that are ready start by themselves meanwhile.
     */
    val open: Flow<OnlineResult<List<GameEntry>>> =
        flow { emitAll(OpenList(player, repository, rooms, clock, appCompat).follow()) }.flowOn(dispatcher)

    /** Games that are over, newest first, in pages of 20. [after] is the last one of the page before. */
    suspend fun closed(after: OnlineGame? = null): OnlineResult<List<GameEntry>> =
        when (val page = repository.closedGames(after)) {
            is OnlineResult.Failure -> page
            is OnlineResult.Success ->
                OnlineResult.Success(
                    page.value.map { game ->
                        val status =
                            if (game.state == OnlineGameState.VOIDED) {
                                OnlineStatus.Voided
                            } else {
                                ends.load(game.id)?.statusIn(game)
                            }
                        GameEntry(game, status)
                    },
                )
        }

    /** The identifier of a room still to be created. It is kept by the caller until [create] goes well. */
    fun newId(): OnlineGameId = OnlineGameId(randomHex().take(ID_LENGTH))

    /**
     * Creates a room. The half of the seed is saved before, and if it cannot be, nothing is created. Repeating it
     * with the same [id] never makes two.
     */
    suspend fun create(
        id: OnlineGameId,
        setup: OnlineGameSetup,
        name: String,
    ): OnlineResult<OnlineGame> {
        if (refusalOf(setup) != null) return OnlineResult.Failure(OnlineError.Rejected)
        closeIfOut(id)
        return rooms.create(id, setup, name)
    }

    /** What the code leads to. It changes nothing. */
    suspend fun preview(code: GameCode): RoomPreview =
        when (val found = repository.find(code)) {
            is OnlineResult.Failure -> RoomPreview.NotJoinable(JoinRefusal.Refused(found.error))
            is OnlineResult.Success -> {
                val game = found.value
                val refusal = if (player in game.seats) null else refusalOf(game.setup)
                when {
                    player in game.seats -> RoomPreview.AlreadyIn(game)
                    refusal != null -> RoomPreview.NotJoinable(refusal)
                    else -> RoomPreview.Joinable(game)
                }
            }
        }

    /** Takes a seat in a room that [preview] says can be joined. Repeating it is safe. */
    suspend fun join(
        id: OnlineGameId,
        name: String,
    ): OnlineResult<Unit> {
        closeIfOut(id)
        return rooms.join(id, name, randomHex())
    }

    /** A match that was out of its room does not follow it any more: coming back needs another one. */
    private fun closeIfOut(id: OnlineGameId) {
        matches[id]?.takeIf { it.isOut }?.close()
    }

    /**
     * To be called when the app opens with a session. If this device has the half of the seed of some room, it looks
     * at it once and starts it if it is ready; otherwise it does not use the network. Calling it again does nothing.
     */
    fun startPendingRooms() {
        if (pendingChecked) return
        pendingChecked = true
        scope.launch(dispatcher) { rooms.checkPending() }
    }

    /** Why this app cannot play a game like [setup], or null if it can. */
    private suspend fun refusalOf(setup: OnlineGameSetup): JoinRefusal? =
        when {
            setup.compat > appCompat -> JoinRefusal.UpdateApp
            setup.compat < appCompat -> JoinRefusal.CreatorMustUpdate
            setup.dice != DiceModel.SEED || engineFor(setup)?.let(setup::fits) != true -> JoinRefusal.UnknownData
            else -> null
        }

    /**
     * The game [id], followed from now on. It is the same one until [OnlineMatch.close], or until
     * the player joins again a room they were out of.
     */
    fun match(id: OnlineGameId): OnlineMatch {
        val previous = matches[id]
        if (previous != null && previous.isOpen) return previous
        val compat = appCompat
        val most = maxSubmissions
        return OnlineMatch(id, player, scope, dispatcher, previous, rooms) { shown, children, post ->
            MatchLoop(
                id = id,
                me = player,
                repository = repository,
                saved = LocalPlayStore(store, player, id),
                rooms = rooms,
                ends = ends,
                engineFor = engineFor,
                clock = clock,
                randomHex = randomHex,
                appCompat = compat,
                maxSubmissions = most,
                children = children,
                shown = shown,
                post = post,
            )
        }.also { matches[id] = it }
    }

    private companion object {
        /** Of the 32 digits; the contract asks for 20 letters or digits. */
        const val ID_LENGTH = 20
    }
}

package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * What an [OnlineMatch] does with each order. Everything here runs in one coroutine, one order at a time, so
 * nothing else touches its data and a submission never competes with another one of this device.
 *
 * @param children where the listening and the clock live; they end with the match.
 */
internal class MatchLoop(
    private val id: OnlineGameId,
    private val me: PlayerId,
    private val repository: OnlineGameRepository,
    private val saved: LocalPlayStore,
    private val rooms: RoomKeeper,
    private val ends: JudgedEndStore,
    private val engineFor: suspend (OnlineGameSetup) -> GameEngine?,
    private val clock: () -> Long,
    private val randomHex: () -> String,
    private val appCompat: Int,
    private val maxSubmissions: Int,
    private val children: CoroutineScope,
    private val shown: MutableStateFlow<OnlineMatchState>,
    private val post: (Order) -> Unit,
) {
    private enum class Doubt {
        NONE,

        /** A submission looks illegal: the game is being read again, and nobody is blamed yet. */
        READING_GAME,

        /** The game has been read again; the whole list is still to be. */
        READING_LIST,

        /** It is illegal also after reading everything again. */
        CONFIRMED,
    }

    /** As the server had it, plus what this device has done since. */
    private var game: OnlineGame? = null

    /** Whether what the server has now is not known. */
    private var unconfirmed = true
    private var gone = false

    private var judged: JudgedGame? = null
    private var unverifiable = false
    private var canVoid: Boolean? = null
    private var doubt = Doubt.NONE

    private var local = LocalPlay()
    private var localActions = emptyList<GameAction>()

    /** The state after [localActions], or null if they have not been checked on the current one. */
    private var localState: GameState? = null
    private var discarded: DiscardReason? = null
    private var sending = false

    private val room = RoomTry()
    private var half = RoomHalf.UNKNOWN

    /** Set once this player is out of the room: nothing else is followed. */
    private var out: OnlineStatus? = null

    /** What this device has saved of a closed game. */
    private var end: JudgedEnd? = null
    private var endRead = false
    private var halfSettled = false

    private val gate = RetryGate()
    private var listening: Job? = null
    private var listeningNumber = 0
    private var listeningError: OnlineError? = null
    private var roomWork: Job? = null
    private var deadline: Job? = null
    private var deadlineOf: Long? = null

    suspend fun open() {
        when (val play = saved.load()) {
            is SavedPlay.Found -> local = play.play
            SavedPlay.Nothing -> Unit
            // It is not erased: it may be read the next time.
            SavedPlay.Failed -> discarded = DiscardReason.Unreadable
            SavedPlay.Unreadable -> {
                saved.save(LocalPlay())
                discarded = DiscardReason.Unreadable
            }
        }
        listen()
    }

    suspend fun handle(order: Order) {
        when (order) {
            is Order.Received -> if (order.listening == listeningNumber) receive(order.result)
            is Order.Play -> play(order)
            is Order.Claim -> claim(order)
            is Order.Close -> close(order)
            Order.Retry -> retry()
            Order.DeadlinePassed -> advanceRoom(backOnline = false)
            is Order.Started -> started(order.result)
            is Order.LeftExpired -> leftExpired(order.result)
            Order.LeftRoom -> if (out == null) goOut(OnlineStatus.RoomClosed)
        }
        publish()
        keepEnd()
    }

    fun end() {
        listening?.cancel()
        // The room goes on starting: this only stops waiting for it.
        roomWork?.cancel()
        deadline?.cancel()
    }

    // What arrives

    /** Starts to follow the game, after ending the listening there was: there is never more than one. */
    private suspend fun listen() {
        listening?.cancelAndJoin()
        val number = ++listeningNumber
        unconfirmed = true
        listeningError = null
        listening = children.launch { repository.observeGame(id).collect { post(Order.Received(number, it)) } }
    }

    private suspend fun receive(result: OnlineResult<OnlineGame>) {
        when (result) {
            is OnlineResult.Failure -> {
                unconfirmed = true
                when (result.error) {
                    OnlineError.RoomNotFound, OnlineError.RoomFull -> gone = true
                    else -> listeningError = result.error
                }
            }
            is OnlineResult.Success -> {
                listeningError = null
                gone = false
                val new = result.value
                when {
                    new.fromCache -> {
                        unconfirmed = true
                        if (game == null) {
                            game = new
                            readDevice(new)
                        }
                    }
                    !isBehind(new) -> {
                        val backOnline = unconfirmed
                        unconfirmed = false
                        game = new
                        readDevice(new)
                        if (new.state.isRoom) return advanceRoom(backOnline)
                        if (doubt == Doubt.READING_GAME) doubt = Doubt.READING_LIST
                        if (gate.opens(new, backOnline)) advance()
                    }
                }
            }
        }
    }

    /** Whether [new] was read before something this device already knows to be in the server. */
    private fun isBehind(new: OnlineGame): Boolean {
        val current = game?.takeIf { !it.fromCache } ?: return false
        return new.last < current.last ||
            (current.state.isOver && !new.state.isOver) ||
            (!current.state.isRoom && new.state.isRoom)
    }

    private suspend fun retry() {
        if (out != null) return
        gate.clear()
        room.clear()
        if (listening?.isActive != true || listeningError != null || gone) listen()
        game?.takeIf { it.state.isRoom }?.let { readDevice(it) }
        advanceRoom(backOnline = false)
        advance()
    }

    // The room

    /** Reads what the device has about [game] and the document does not say. */
    private suspend fun readDevice(game: OnlineGame) {
        if (game.needsHalfOf(me)) half = rooms.half(game)
        if (game.state.isOver && !endRead) {
            endRead = true
            end = ends.load(id)
        }
        if (!game.state.isRoom && !game.fromCache && !halfSettled && game.seats.first() == me) {
            halfSettled = true
            rooms.hasStarted(id)
        }
    }

    /** Starts the room or leaves it, if it is time to. It does not wait: the order comes when it is done. */
    private fun advanceRoom(backOnline: Boolean) {
        val game = game ?: return
        if (!game.state.isRoom || unconfirmed || gone || out != null || me !in game.seats) return
        val starts = game.isStartableBy(me, appCompat, clock()) && half != RoomHalf.MISSING
        val leaves = game.seats.first() != me && game.isExpired(clock())
        when {
            !starts && !leaves -> room.clear()
            !room.begins(game, backOnline) -> Unit
            starts -> roomWork = children.launch { post(Order.Started(rooms.start(game))) }
            else -> roomWork = children.launch { post(Order.LeftExpired(rooms.leave(id))) }
        }
    }

    private fun started(result: RoomStart) {
        when (result) {
            RoomStart.Done -> room.done()
            RoomStart.NoHalf -> {
                half = RoomHalf.MISSING
                room.failed(OnlineError.OutOfDate)
                advanceRoom(backOnline = false)
            }
            is RoomStart.Failed -> {
                if (result.error == OnlineError.RoomNotFound) gone = true
                advanceRoom(room.failed(result.error))
            }
        }
    }

    private fun leftExpired(result: OnlineResult<Unit>) {
        when (result) {
            is OnlineResult.Success -> goOut(OnlineStatus.RoomExpired)
            is OnlineResult.Failure -> advanceRoom(room.failed(result.error))
        }
    }

    private fun goOut(status: OnlineStatus) {
        out = status
        room.clear()
        listening?.cancel()
        listeningNumber++
        listeningError = null
    }

    /** Does all that is left, in order, until something fails: read, judge, close what is illegal and send. */
    private suspend fun advance() {
        val game = game ?: return
        if (unconfirmed || game.state.isRoom) return
        val done =
            when {
                game.state == OnlineGameState.VOIDED -> true.also { forget() }
                game.setup.compat == appCompat -> judge(game) && sendSaved()
                game.state.isOver -> true.also { forget() }
                else -> askIfVoidable(game)
            }
        if (done) gate.clear()
    }

    private fun failed(error: OnlineError): Boolean {
        // With what this device has just sent: its own submission arriving is not a change to try again for.
        game?.let { gate.failed(error, it) }
        return false
    }

    private suspend fun askIfVoidable(game: OnlineGame): Boolean {
        if (canVoid != null || game.setup.compat > appCompat) return true
        return when (val required = repository.requiredCompat()) {
            is OnlineResult.Failure -> failed(required.error)
            is OnlineResult.Success -> {
                canVoid = required.value > game.setup.compat
                true
            }
        }
    }

    // Judging

    /** Whether every submission is read and legal. */
    private suspend fun judge(game: OnlineGame): Boolean {
        val judged = judged ?: start(game) ?: return true
        if (doubt == Doubt.CONFIRMED) return invalidate(game, judged)
        val again = doubt == Doubt.READING_LIST
        val from = if (again) 0 else judged.known
        if (from < game.last) {
            val new =
                when (val read = repository.submissionsAfter(id, from, game.last)) {
                    is OnlineResult.Failure -> return failed(read.error)
                    is OnlineResult.Success -> read.value
                }
            if (new.map { it.number } != (from + 1..game.last).toList()) return failed(OnlineError.NoConnection)
            if (again) judged.restart()
            judged.add(new)
            localState = null
        }
        return when {
            judged.illegal == null -> {
                doubt = Doubt.NONE
                true
            }
            again -> {
                doubt = Doubt.CONFIRMED
                forget()
                invalidate(game, judged)
            }
            else -> {
                doubt = Doubt.READING_GAME
                // This reading went well: what failed before does not hold back the next one.
                gate.clear()
                listen()
                false
            }
        }
    }

    private suspend fun start(game: OnlineGame): JudgedGame? {
        if (unverifiable) return null
        val engine = engineFor(game.setup)
        val initial = engine?.let { initialState(game, it) }
        if (engine == null || initial == null) {
            unverifiable = true
            return null
        }
        return JudgedGame(game, engine, initial).also { judged = it }
    }

    private suspend fun invalidate(
        game: OnlineGame,
        judged: JudgedGame,
    ): Boolean {
        val number = checkNotNull(judged.illegal).number
        if (game.state != OnlineGameState.INVALID) {
            when (val result = repository.invalidate(id, number)) {
                is OnlineResult.Failure -> return failed(result.error)
                is OnlineResult.Success ->
                    this.game = game.copy(state = OnlineGameState.INVALID, closedBy = me, about = number)
            }
        }
        return true
    }

    // What is played here

    private suspend fun play(order: Order.Play) {
        val judged = judged
        if (judged == null || !canPlay(judged, ownTurn = true)) return order.refuse()
        val fixed = judged.actions
        if (order.actions.size < fixed.size || order.actions.subList(0, fixed.size) != fixed) {
            order.reply.complete(PlayOutcome.Refused(PlayRefusal.Outdated))
            return
        }
        val new = order.actions.subList(fixed.size, order.actions.size)
        val outcome =
            when (val cut = cutSubmissions(checkNotNull(game), me, judged.engine, judged.state, new)) {
                is Cut.Illegal ->
                    PlayOutcome.Refused(PlayRefusal.Illegal(fixed.size + cut.index, cut.reason))
                is Cut.Pieces -> keep(judged, SubmissionKind.PLAY, cut)
            }
        answer(order.reply::complete, outcome)
    }

    private suspend fun claim(order: Order.Claim) {
        val judged = judged
        if (judged == null || !canPlay(judged, ownTurn = false)) return order.refuse()
        val lose = GameAction.LoseTurn(judged.state.activeSide)
        val result =
            try {
                judged.engine.apply(judged.state, lose)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        val outcome =
            if (result is ActionResult.Applied) {
                val next = nextAfter(checkNotNull(game), judged.state, result.state)
                val piece = Piece(listOf(lose), next, result.state)
                keep(judged, SubmissionKind.LOST_TURN, Cut.Pieces(listOf(piece), emptyList(), result.state))
            } else {
                val reason = (result as? ActionResult.Rejected)?.reason
                PlayOutcome.Refused(PlayRefusal.Illegal(judged.actions.size, reason))
            }
        answer(order.reply::complete, outcome)
    }

    /** Whether a play ([ownTurn]) or a claim can be taken now. */
    private fun canPlay(
        judged: JudgedGame,
        ownTurn: Boolean,
    ): Boolean {
        val game = game ?: return false
        return !unconfirmed &&
            !gone &&
            game.state == OnlineGameState.PLAYING &&
            doubt == Doubt.NONE &&
            judged.known == game.last &&
            !judged.state.isOver &&
            local.pending.isEmpty() &&
            (game.playerOf(judged.state.activeSide) == me) == ownTurn
    }

    /** Saves what was played before anything else is done with it. */
    private suspend fun keep(
        judged: JudgedGame,
        kind: SubmissionKind,
        cut: Cut.Pieces,
    ): PlayOutcome {
        if (judged.known + maxOf(1, cut.pieces.size) > maxSubmissions) {
            return PlayOutcome.Refused(PlayRefusal.TooManySubmissions)
        }
        val pending =
            cut.pieces.mapIndexed { index, piece ->
                Submission(
                    number = judged.known + 1 + index,
                    author = me,
                    kind = kind,
                    actions = GameJson.encodeActions(piece.actions),
                    next = piece.next,
                    key = randomHex(),
                )
            }
        val play = LocalPlay(after = judged.known + pending.size, pending = pending, draft = cut.draft)
        val same = play == local || (play.isEmpty && local.isEmpty)
        if (!same && !saved.save(play)) return PlayOutcome.Refused(PlayRefusal.NotStored)
        local = play
        localActions = cut.pieces.flatMap { it.actions } + cut.draft
        localState = cut.state
        discarded = null
        return if (pending.isEmpty()) PlayOutcome.Kept else PlayOutcome.Committed
    }

    /** Answers with what was played already in the state, and then sends it. */
    private suspend fun answer(
        reply: (PlayOutcome) -> Boolean,
        outcome: PlayOutcome,
    ) {
        sending = outcome == PlayOutcome.Committed
        publish()
        reply(outcome)
        if (sending && send()) gate.clear()
    }

    /** Sends what was left from before. Whether nothing is left to send. */
    private suspend fun sendSaved(): Boolean {
        dropOldDraft()
        if (!send()) return false
        // The draft that followed what has just been solved is checked only now.
        dropOldDraft()
        return true
    }

    /** Sends what is pending, in order. Whether nothing is left to send. */
    private suspend fun send(): Boolean {
        val judged = judged ?: return true
        while (true) {
            val first = local.pending.firstOrNull() ?: return true
            val game = checkNotNull(game)
            // One that is already in is asked for all the same: the server says if it is this one.
            val isNew = first.number > judged.known
            if (isNew && game.state.isOver) {
                discard(DiscardReason.Refused(OnlineError.GameClosed(game.state)))
                return true
            }
            if (isNew && localState == null && !checkLocal(judged)) {
                discard(DiscardReason.Unreadable)
                return true
            }
            sending = true
            publish()
            val result = repository.submit(id, first)
            sending = false
            when (result) {
                is OnlineResult.Failure -> {
                    if (result.error.mayPass) return failed(result.error)
                    discard(DiscardReason.Refused(result.error))
                    if (isNew) listen()
                    return true
                }
                is OnlineResult.Success -> {
                    if (isNew) {
                        judged.add(listOf(first))
                        this.game = game.after(first, at = null)
                        localActions = localActions.drop(GameJson.decodeActions(first.actions).size)
                    }
                    local = local.copy(pending = local.pending.drop(1))
                    // If it cannot be saved, it is sent again with the same key, which changes nothing.
                    saved.save(local)
                }
            }
        }
    }

    /** Drops a draft that does not follow what has been read. */
    private suspend fun dropOldDraft() {
        val judged = judged ?: return
        if (local.pending.isNotEmpty() || local.draft.isEmpty() || localState != null) return
        when {
            judged.claimedAfter(local.after, me) -> discard(DiscardReason.Refused(OnlineError.TurnClaimed))
            checkNotNull(game).state.isOver -> forget()
            local.after != judged.known -> discard(DiscardReason.Refused(OnlineError.OutOfDate))
            !checkLocal(judged) -> discard(DiscardReason.Unreadable)
        }
    }

    /** Whether the engine takes what is kept here after what has been read. */
    private fun checkLocal(judged: JudgedGame): Boolean {
        val game = checkNotNull(game)
        val numbers = (judged.known + 1..judged.known + local.pending.size).toList()
        if (local.pending.map { it.number } != numbers || local.after != judged.known + local.pending.size) return false
        val sent = replay(game, local.pending, judged.engine, judged.state) as? GameReplay.Legal ?: return false
        val cut = cutSubmissions(game, me, judged.engine, sent.state, local.draft) as? Cut.Pieces ?: return false
        if (cut.pieces.isNotEmpty()) return false
        localActions = local.pending.flatMap { GameJson.decodeActions(it.actions) } + local.draft
        localState = cut.state
        return true
    }

    private suspend fun discard(reason: DiscardReason) {
        forget()
        discarded = reason
    }

    /** Drops what was not sent. */
    private suspend fun forget() {
        if (!local.isEmpty) saved.save(LocalPlay())
        local = LocalPlay()
        localActions = emptyList()
        localState = null
    }

    private suspend fun close(order: Order.Close) {
        val result = order.operation(repository)
        if (result is OnlineResult.Success) {
            game = game?.let(order.closed)
            forget()
            gate.clear()
        }
        publish()
        order.reply.complete(result)
    }

    // What is shown

    private fun publish() {
        val verdict = verdict()
        val status = status(verdict)
        val playing = verdict is Verdict.InPlay && game?.state == OnlineGameState.PLAYING
        val deadlineAt = if (playing) game?.deadlineAt else null
        shown.value =
            OnlineMatchState(
                status = status,
                notices = notices(status, playing),
                game = game,
                board = judged?.let(::board),
                deadlineAt = deadlineAt,
            )
        val inRoom = out == null && !gone && game?.state?.isRoom == true
        warnAt(if (inRoom) game?.roomExpiresAt else deadlineAt)
    }

    private fun status(verdict: Verdict?): OnlineStatus {
        out?.let { return it }
        val game = game
        return when {
            gone -> OnlineStatus.RoomClosed
            game != null && game.state.isRoom -> roomStatusOf(game, me, half, appCompat, clock(), room)
            else -> {
                val status = statusOf(game, me, verdict, appCompat, canVoid)
                // What this app cannot repeat now may have been judged here before.
                if (status == OnlineStatus.Unverifiable && game != null) end?.statusIn(game) ?: status else status
            }
        }
    }

    /** Saves what came out of a closed game, for the list and for the versions to come. */
    private suspend fun keepEnd() {
        val game = game ?: return
        val judged = judged ?: return
        if (!game.state.isOver || game.setup.compat != appCompat) return
        val illegal = judged.illegal
        val new =
            when {
                doubt == Doubt.CONFIRMED && illegal != null ->
                    JudgedEnd(game.last, illegal = JudgedEnd.IllegalMark(illegal.author, illegal.number))
                doubt == Doubt.NONE && illegal == null && judged.known == game.last ->
                    JudgedEnd(game.last, result = judged.state.result)
                else -> return
            }
        if (new != end && ends.save(id, new)) end = new
    }

    private fun verdict(): Verdict? {
        if (unverifiable) return Verdict.Unverifiable
        val game = game ?: return null
        val judged = judged ?: return null
        val illegal = judged.illegal
        return when {
            doubt == Doubt.CONFIRMED && illegal != null -> Verdict.Invalid(illegal)
            doubt != Doubt.NONE || judged.known < game.last -> null
            else -> verdictOfLegal(game, judged.state)
        }
    }

    private fun board(judged: JudgedGame): OnlineBoard {
        val own = localState
        val actions = if (own == null) judged.actions else judged.actions + localActions
        return OnlineBoard(
            initial = judged.initial,
            submissions = judged.submissions,
            actions = actions,
            fixed = if (own == null) actions.size else actions.size - local.draft.size,
            state = own ?: judged.state,
        )
    }

    private fun notices(
        status: OnlineStatus,
        playing: Boolean,
    ): Set<OnlineNotice> =
        buildSet {
            val game = game ?: return@buildSet addErrors()
            if (playing && game.isTurnOver(clock())) {
                when (status) {
                    OnlineStatus.YourTurn -> add(OnlineNotice.PastDeadline)
                    is OnlineStatus.RivalTurn -> add(OnlineNotice.RivalPastDeadline(status.player))
                    else -> Unit
                }
            }
            if (playing) {
                game.missed
                    .filter { (player, turns) -> player != me && turns >= game.setup.maxMissed }
                    .keys
                    .mapTo(this) { OnlineNotice.RivalAbsent(it) }
            }
            when {
                sending -> add(OnlineNotice.Sending)
                local.pending.isNotEmpty() -> add(OnlineNotice.PendingSubmission)
            }
            if (unconfirmed && !gone && out == null) add(OnlineNotice.Unconfirmed)
            discarded?.let { add(OnlineNotice.PlayDiscarded(it)) }
            judged?.lostTurn()?.let(::add)
            addErrors()
        }

    private fun MutableSet<OnlineNotice>.addErrors() {
        listOfNotNull(listeningError, gate.error, room.error).mapTo(this) { error ->
            when (error) {
                OnlineError.NoConnection -> OnlineNotice.NoConnection
                OnlineError.QuotaExceeded -> OnlineNotice.QuotaExceeded
                else -> OnlineNotice.Failed(error)
            }
        }
    }

    /** Shows the game again when [at] has gone by, without waiting for anything to arrive. */
    private fun warnAt(at: Long?) {
        if (at == deadlineOf && deadline?.isActive == true) return
        deadline?.cancel()
        deadlineOf = at
        val left = (at ?: return) - clock()
        if (left < 0) return
        deadline =
            children.launch {
                delay(left + 1)
                post(Order.DeadlinePassed)
            }
    }
}

/** Whether repeating a submission that failed like this can go well, or may already have. */
private val OnlineError.mayPass: Boolean
    get() =
        when (this) {
            OnlineError.NoConnection,
            OnlineError.QuotaExceeded,
            OnlineError.NotSignedIn,
            is OnlineError.Unexpected,
            -> true
            else -> false
        }

package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.online.memory.DAY
import com.jesuslcorominas.mesademando.online.memory.InMemoryClient
import com.jesuslcorominas.mesademando.online.memory.MINUTE
import com.jesuslcorominas.mesademando.online.memory.Table
import com.jesuslcorominas.mesademando.online.memory.me
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** The repository of a device that counts what it is asked and fails when told. */
class Probe(
    private val real: OnlineGameRepository,
) : OnlineGameRepository by real {
    /** Submissions tried, also those that fail. */
    val submitted = mutableListOf<Submission>()

    /** Numbers of the submissions somebody tried to close the game for. */
    val invalidated = mutableListOf<Int>()

    /** Where each reading of the submissions starts. */
    val readFrom = mutableListOf<Int>()
    var listened = 0
    var listening = 0
    var mostListening = 0

    /** Rooms somebody tried to create, start, leave and close, also when it fails. */
    val created = mutableListOf<OnlineGameId>()
    val started = mutableListOf<OnlineGameId>()
    val left = mutableListOf<OnlineGameId>()
    val closed = mutableListOf<OnlineGameId>()
    val startErrors = ArrayDeque<OnlineError>()
    val leaveErrors = ArrayDeque<OnlineError>()

    /** While there is one, creating or starting a room waits for it. */
    var createHeld: CompletableDeferred<Unit>? = null
    var startHeld: CompletableDeferred<Unit>? = null

    /** Once it is done, the list of open games fails with this error and ends. */
    var listEnds: Pair<CompletableDeferred<Unit>, OnlineError>? = null

    /** If true, creating answers `NoConnection` and gets in only when [late] is called. */
    var createsLate = false
    var late: suspend () -> Unit = {}

    /** Errors of the next operations, without reaching the server. */
    val submitErrors = ArrayDeque<OnlineError>()
    val invalidateErrors = ArrayDeque<OnlineError>()
    val readErrors = ArrayDeque<OnlineError>()

    /** What the next listenings give, each one instead of the real one; they end after it. */
    val listenErrors = ArrayDeque<OnlineError>()

    /** Changes what the readings of the submissions give. */
    var tamper: (List<Submission>) -> List<Submission> = { it }

    /** How long a submission takes to answer. */
    var submitMillis = 0L

    /** Gives a game as if it came from the server, late or from the cache. */
    val injected = MutableSharedFlow<OnlineResult<OnlineGame>>(extraBufferCapacity = 16)

    override fun observeGame(id: OnlineGameId): Flow<OnlineResult<OnlineGame>> {
        val source =
            flow {
                val error = listenErrors.removeFirstOrNull()
                if (error != null) {
                    emit(OnlineResult.Failure(error))
                } else {
                    emitAll(merge(real.observeGame(id), injected))
                }
            }
        return source
            .onStart {
                listened++
                mostListening = maxOf(mostListening, ++listening)
            }.onCompletion { listening-- }
    }

    override suspend fun submissionsAfter(
        id: OnlineGameId,
        number: Int,
        last: Int,
    ): OnlineResult<List<Submission>> {
        readFrom += number
        readErrors.removeFirstOrNull()?.let { return OnlineResult.Failure(it) }
        return when (val read = real.submissionsAfter(id, number, last)) {
            is OnlineResult.Failure -> read
            is OnlineResult.Success -> OnlineResult.Success(tamper(read.value))
        }
    }

    override fun observeOpenGames(): Flow<OnlineResult<List<OnlineGame>>> {
        val (ends, error) = listEnds ?: return real.observeOpenGames()
        return flow {
            emit(real.observeOpenGames().first())
            ends.await()
            emit(OnlineResult.Failure(error))
        }
    }

    override suspend fun create(
        id: OnlineGameId,
        setup: OnlineGameSetup,
        name: String,
        seedHash: String,
    ): OnlineResult<OnlineGame> {
        created += id
        createHeld?.await()
        if (createsLate) {
            late = { real.create(id, setup, name, seedHash) }
            return OnlineResult.Failure(OnlineError.NoConnection)
        }
        return real.create(id, setup, name, seedHash)
    }

    override suspend fun start(
        id: OnlineGameId,
        seedHalf: String,
    ): OnlineResult<Unit> {
        started += id
        startHeld?.await()
        startErrors.removeFirstOrNull()?.let { return OnlineResult.Failure(it) }
        return real.start(id, seedHalf)
    }

    override suspend fun leave(id: OnlineGameId): OnlineResult<Unit> {
        left += id
        leaveErrors.removeFirstOrNull()?.let { return OnlineResult.Failure(it) }
        return real.leave(id)
    }

    override suspend fun closeRoom(id: OnlineGameId): OnlineResult<Unit> {
        closed += id
        return real.closeRoom(id)
    }

    override suspend fun submit(
        id: OnlineGameId,
        submission: Submission,
    ): OnlineResult<Unit> {
        submitted += submission
        delay(submitMillis)
        submitErrors.removeFirstOrNull()?.let { return OnlineResult.Failure(it) }
        return real.submit(id, submission)
    }

    override suspend fun invalidate(
        id: OnlineGameId,
        submission: Int,
    ): OnlineResult<Unit> {
        invalidated += submission
        invalidateErrors.removeFirstOrNull()?.let { return OnlineResult.Failure(it) }
        return real.invalidate(id, submission)
    }
}

/** What a list gives while it is looked at. */
class Listed(
    private val job: Job,
    private val seen: List<OnlineResult<List<GameEntry>>>,
) {
    val entries: List<GameEntry> get() = assertIs<OnlineResult.Success<List<GameEntry>>>(seen.last()).value

    fun leave() = job.cancel()
}

/** An [OnlineStore] that can stop working. */
class TestStore(
    private val real: OnlineStore = InMemoryOnlineStore(),
) : OnlineStore by real {
    var broken = false
    var unreadable = false

    /** The next reading, only that one, waits for it. */
    var readHeld: CompletableDeferred<Unit>? = null

    /** While true, writing never ends, as if the app died halfway. */
    var stuck = false

    override suspend fun read(
        player: PlayerId,
        key: String,
    ): StoredText {
        readHeld?.also { readHeld = null }?.await()
        return if (unreadable) StoredText.Failed else real.read(player, key)
    }

    override suspend fun write(
        player: PlayerId,
        key: String,
        text: String,
    ): Boolean {
        if (stuck) awaitCancellation()
        return !broken && real.write(player, key, text)
    }
}

/** A device with the app, which can be closed and opened again: it keeps its store. */
class Device(
    val client: InMemoryClient,
    private val desk: Desk,
) {
    val me: PlayerId = client.me
    val probe = Probe(client.repository)
    val store = TestStore()

    fun app(
        scope: CoroutineScope = desk.scope.backgroundScope,
        appCompat: Int = ONLINE_COMPAT,
        maxSubmissions: Int = MAX_SUBMISSIONS,
        /** How far the clock of this device is ahead. */
        ahead: Long = 0,
    ): OnlineGames =
        OnlineGames(
            repository = probe,
            player = me,
            store = store,
            engineFor = { desk.engineFor(it) },
            scope = scope,
            dispatcher = StandardTestDispatcher(desk.scope.testScheduler),
            clock = { desk.now() + ahead },
        ).also {
            it.appCompat = appCompat
            it.maxSubmissions = maxSubmissions
        }

    fun open(
        scope: CoroutineScope = desk.scope.backgroundScope,
        appCompat: Int = ONLINE_COMPAT,
        maxSubmissions: Int = MAX_SUBMISSIONS,
    ): OnlineMatch = app(scope, appCompat, maxSubmissions).match(desk.table.id).also { desk.settle() }
}

/** A game just started between [ana], who begins, and [bea], with the time of the coroutines as the only clock. */
@OptIn(ExperimentalCoroutinesApi::class)
class Desk(
    val scope: TestScope,
) {
    val table = Table(clock = ::now)
    lateinit var ana: Device
    lateinit var bea: Device
    lateinit var start: OnlineGame

    /** Only for a game of [TestWorld]. */
    val script by lazy { Script(start) }

    /** Everybody, by seat. */
    var devices = emptyList<Device>()
    var engineFor: (OnlineGameSetup) -> GameEngine? = { TestWorld.engine }

    fun now(): Long = TestWorld.START + scope.testScheduler.currentTime

    /** Looks at the open games of [app]. */
    fun look(app: OnlineGames): Listed {
        val seen = mutableListOf<OnlineResult<List<GameEntry>>>()
        val job = scope.backgroundScope.launch { app.open.collect { seen += it } }
        settle()
        return Listed(job, seen)
    }

    /** [ana] creates the room in her app. */
    suspend fun createRoom(
        app: OnlineGames,
        setup: OnlineGameSetup = TestWorld.TWO,
    ): OnlineGame =
        assertIs<OnlineResult.Success<OnlineGame>>(app.create(table.id, setup, "Ana")).value.also { settle() }

    /** [guest] takes a seat without the app. */
    suspend fun joinElsewhere(
        guest: Device = bea,
        seat: Int = 1,
    ) {
        val joined = guest.client.repository.join(table.id, "Guest", TestWorld.HALVES[seat])
        assertEquals(OnlineResult.Success(Unit), joined)
        settle()
    }

    fun passRoom() = pass(table.game.setup.roomDays * DAY + 1)

    /** Lets everything that can be done now be done. */
    fun settle() = scope.runCurrent()

    fun pass(millis: Long) {
        scope.advanceTimeBy(millis)
        settle()
    }

    fun passDeadline() = pass(table.game.setup.deadlineMinutes * MINUTE + 1)

    /** Writes [submission] of its author straight into the server, whatever it says. */
    suspend fun send(submission: Submission) {
        val author = devices.first { it.me == submission.author }
        assertEquals(OnlineResult.Success(Unit), author.client.repository.submit(table.id, submission))
        settle()
    }

    /** The active player plays the rest of their turn without this app. */
    suspend fun turnElsewhere() = send(script.playTurn())

    /** Until the axis, which is of [ana], plays the first phase of turn 1: closing it does not end her turn. */
    suspend fun deployed() {
        repeat(3) { turnElsewhere() }
        assertEquals(ana.me, script.active)
    }

    /** Plays [actions] in [match] after what it already has. */
    suspend fun play(
        match: OnlineMatch,
        actions: List<GameAction>,
    ): PlayOutcome = match.play(match.board.actions + actions).also { settle() }
}

fun desk(
    setup: OnlineGameSetup = TestWorld.TWO,
    test: suspend Desk.() -> Unit,
) = runTest { newDesk(setup).test() }

suspend fun TestScope.newDesk(setup: OnlineGameSetup = TestWorld.TWO): Desk {
    val desk = emptyDesk(setup)
    val guests = desk.devices.drop(1).map { it.client }
    desk.start = desk.table.started(desk.ana.client, *guests.toTypedArray(), setup = setup)
    return desk
}

/** The devices, and no game yet. */
fun roomDesk(
    setup: OnlineGameSetup = TestWorld.TWO,
    test: suspend Desk.() -> Unit,
) = runTest { emptyDesk(setup).test() }

suspend fun TestScope.emptyDesk(setup: OnlineGameSetup = TestWorld.TWO): Desk {
    val desk = Desk(this)
    desk.ana = Device(desk.table.device("Ana"), desk)
    desk.bea = Device(desk.table.device("Bea"), desk)
    desk.devices =
        listOfNotNull(
            desk.ana,
            desk.bea,
            if (setup.players == 3) Device(desk.table.device("Carlos"), desk) else null,
        )
    return desk
}

val OnlineMatch.status: OnlineStatus get() = state.value.status
val OnlineMatch.notices: Set<OnlineNotice> get() = state.value.notices
val OnlineMatch.board: OnlineBoard get() = checkNotNull(state.value.board)

fun refused(reason: PlayRefusal): PlayOutcome = PlayOutcome.Refused(reason)

package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.Sha256
import com.jesuslcorominas.mesademando.online.memory.DAY
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** From creating a room to starting it, leaving it or closing it (docs/online.md, section 3). */
class OnlineRoomTest {
    private val done = OnlineResult.Success(Unit)

    private suspend fun Device.hasHalves() = store.read(me, "rooms") is StoredText.Found

    @Test
    fun `a room starts by itself while it is open`() =
        roomDesk {
            val app = ana.app()
            createRoom(app)
            val mine = app.match(table.id)
            settle()
            assertEquals(OnlineStatus.WaitingForRival, mine.status)

            joinElsewhere()

            assertEquals(OnlineGameState.PLAYING, table.game.state)
            assertEquals(OnlineStatus.YourTurn, mine.status)
            assertEquals(1, ana.probe.started.size)
            assertTrue(!ana.hasHalves())
        }

    @Test
    fun `a room starts by itself while the list is open`() =
        roomDesk {
            val app = ana.app()
            createRoom(app)
            val list = look(app)
            assertEquals(OnlineStatus.WaitingForRival, list.entries.single().status)

            joinElsewhere()

            assertEquals(OnlineGameState.PLAYING, table.game.state)
            assertEquals(OnlineStatus.YourTurn, list.entries.single().status)
            assertEquals(1, ana.probe.started.size)
            assertTrue(!ana.hasHalves())
        }

    @Test
    fun `with three players it waits for all of them`() =
        roomDesk(TestWorld.THREE) {
            val app = ana.app()
            createRoom(app, TestWorld.THREE)
            val mine = app.match(table.id)
            joinElsewhere()
            val theirs = bea.open()

            assertEquals(OnlineStatus.WaitingForRival, mine.status)
            assertEquals(OnlineStatus.WaitingForStart, theirs.status)
            assertEquals(0, ana.probe.started.size)

            joinElsewhere(devices[2], seat = 2)

            assertEquals(OnlineStatus.YourTurn, theirs.status)
        }

    @Test
    fun `without the right half it can only be closed`() =
        roomDesk {
            val app = ana.app()
            createRoom(app)
            joinElsewhere()
            val other = """{"formatVersion":1,"halves":{"${table.id.value}":"${TestWorld.HALVES[2]}"}}"""
            val newer = other.replace(":1,", ":2,")
            for (text in listOf(null, "not a text of this module", other, newer)) {
                if (text == null) ana.store.remove(ana.me, "rooms") else ana.store.write(ana.me, "rooms", text)
                val again = ana.app()
                val match = again.match(table.id)
                val list = look(again)

                assertEquals(OnlineStatus.CannotStartHere, match.status, "$text")
                assertEquals(OnlineStatus.CannotStartHere, list.entries.single().status, "$text")
                match.close()
                list.leave()
            }
            assertEquals(0, ana.probe.started.size)
            assertEquals(done, ana.open().closeRoom())
            assertTrue(table.id !in table.server.data.value.games)
        }

    @Test
    fun `if the device cannot read the half it says so and tries again`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            ana.store.unreadable = true
            val match = ana.open()

            assertEquals(OnlineStatus.Starting, match.status)
            assertTrue(match.notices.any { it is OnlineNotice.Failed }, "${match.notices}")
            assertEquals(0, ana.probe.started.size)

            ana.store.unreadable = false
            match.retry()
            settle()
            assertEquals(OnlineStatus.YourTurn, match.status)
        }

    @Test
    fun `the list and the room and the opening of the app share one attempt`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            for (error in listOf(OnlineError.NoConnection, null)) {
                ana.probe.started.clear()
                val held = CompletableDeferred<Unit>()
                ana.probe.startHeld = held
                error?.let(ana.probe.startErrors::add)
                val app = ana.app()
                val list = look(app)
                val match = app.match(table.id)
                app.startPendingRooms()
                settle()
                assertEquals(OnlineStatus.Starting, match.status)

                held.complete(Unit)
                settle()

                assertEquals(1, ana.probe.started.size, "$error")
                val expected = if (error == null) OnlineStatus.YourTurn else OnlineStatus.Starting
                assertEquals(expected, match.status)
                assertEquals(expected, list.entries.single().status)
                list.leave()
                match.close()
                settle()
            }
        }

    @Test
    fun `leaving the room while it starts does not stop it`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            val held = CompletableDeferred<Unit>()
            ana.probe.startHeld = held
            val match = ana.open()
            match.close()
            settle()
            assertTrue(!match.isOpen)

            held.complete(Unit)
            settle()

            assertEquals(OnlineGameState.PLAYING, table.game.state)
            assertTrue(!ana.hasHalves())
        }

    @Test
    fun `while it starts everything else goes on`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            ana.probe.startHeld = CompletableDeferred()
            val match = ana.open()
            val before = assertNotNull(match.state.value.game)

            bea.client.repository.forgetName(table.id)
            settle()
            assertEquals(
                mapOf(ana.me to "Ana", bea.me to null),
                match.state.value.game
                    ?.names,
            )
            assertEquals("Guest", before.names[bea.me])

            passRoom()
            assertEquals(OnlineStatus.RoomExpired, match.status)

            match.close()
            settle()
            assertTrue(!match.isOpen)
        }

    @Test
    fun `the list can end while a room starts`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            val ends = CompletableDeferred<Unit>()
            val held = CompletableDeferred<Unit>()
            ana.probe.listEnds = ends to OnlineError.QuotaExceeded
            ana.probe.startHeld = held
            val watching = scope.async { runCatching { ana.app().open.toList() } }
            settle()
            ends.complete(Unit)
            settle()

            held.complete(Unit)
            settle()

            assertEquals(OnlineResult.Failure(OnlineError.QuotaExceeded), watching.await().getOrThrow().last())
            assertEquals(OnlineGameState.PLAYING, table.game.state)
        }

    @Test
    fun `a half is not missed because the room has just started`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            val seeds = RoomSeeds(ana.store, ana.me) { error("there is one already") }
            val dispatcher = StandardTestDispatcher(scope.testScheduler)
            val rooms =
                RoomKeeper(ana.probe, ana.me, seeds, scope.backgroundScope, dispatcher, ::now) { ONLINE_COMPAT }
            val game = table.game
            val held = CompletableDeferred<Unit>()
            ana.store.readHeld = held
            val half = scope.async { rooms.half(game) }
            settle()
            assertEquals(RoomStart.Done, rooms.start(game))

            held.complete(Unit)

            assertEquals(RoomHalf.GOOD, half.await())
        }

    @Test
    fun `closing waits for a start that is being done`() =
        roomDesk {
            val app = ana.app()
            createRoom(app)
            joinElsewhere()
            val held = CompletableDeferred<Unit>()
            ana.probe.startHeld = held
            val match = app.match(table.id)
            settle()
            val closing = scope.async { match.closeRoom() }
            settle()
            assertEquals(0, ana.probe.closed.size)

            held.complete(Unit)
            settle()

            assertEquals(OnlineResult.Failure(OnlineError.OutOfDate), closing.await())
            assertEquals(OnlineStatus.YourTurn, match.status)
        }

    @Test
    fun `a room closed here does not start and its half is gone`() =
        roomDesk {
            val app = ana.app()
            createRoom(app)
            val match = app.match(table.id)
            val list = look(app)

            assertEquals(done, match.closeRoom())
            settle()

            assertEquals(OnlineStatus.RoomClosed, match.status)
            assertEquals(emptySet(), match.notices)
            assertEquals(emptyList(), list.entries)
            assertTrue(!ana.hasHalves())
        }

    @Test
    fun `if the answer of starting is lost the half stays until the game is seen started`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            val half = ana.store.read(ana.me, "rooms")
            ana.client.loseNextResponse()
            // The app dies with the answer on its way.
            ana.probe.listenErrors += OnlineError.NoConnection
            ana.app().startPendingRooms()
            settle()
            assertEquals(half, ana.store.read(ana.me, "rooms"))

            val match = ana.open()

            assertEquals(OnlineGameState.PLAYING, table.game.state)
            assertEquals(OnlineStatus.YourTurn, match.status)
            assertEquals(1, ana.probe.started.size)
            assertTrue(!ana.hasHalves())
        }

    @Test
    fun `if the answer of closing is lost the half stays until it is repeated`() =
        roomDesk {
            createRoom(ana.app())
            val match = ana.open()
            ana.client.loseNextResponse()

            val lost = match.closeRoom()

            assertEquals(OnlineResult.Failure(OnlineError.NoConnection), lost)
            assertTrue(ana.hasHalves())
            val again = ana.app().match(table.id)
            assertEquals(done, again.closeRoom())
            assertTrue(!ana.hasHalves())
        }

    @Test
    fun `an old copy of the room does not start it again`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            val old = table.game
            val match = ana.open()
            assertEquals(OnlineStatus.YourTurn, match.status)

            ana.probe.injected.emit(OnlineResult.Success(old))
            settle()

            assertEquals(OnlineStatus.YourTurn, match.status)
            assertEquals(1, ana.probe.started.size)
        }

    @Test
    fun `between starting and seeing it started it goes on starting`() =
        roomDesk {
            val app = ana.app()
            createRoom(app)
            joinElsewhere()
            val old = table.game
            look(app)
            assertEquals(OnlineGameState.PLAYING, table.game.state)
            // The first thing the room gets is a copy from before.
            ana.client.connected = false
            val match = app.match(table.id)
            settle()
            ana.probe.injected.emit(OnlineResult.Success(old))
            settle()

            assertEquals(1, ana.probe.started.size)
            assertTrue(match.status != OnlineStatus.CannotStartHere)
        }

    @Test
    fun `nothing is decided without connection`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            bea.open().close()
            val seen = ana.client.repository
            seen.find(table.game.code)
            look(ana.app().also { ana.probe.startErrors += OnlineError.Rejected }).leave()
            ana.probe.started.clear()
            ana.client.connected = false
            bea.client.connected = false
            passRoom()

            val guest = bea.open()
            val app = ana.app()
            val creator = app.match(table.id)
            look(app)

            assertEquals(OnlineStatus.RoomExpired, guest.status)
            assertEquals(OnlineStatus.RoomExpired, creator.status)
            assertEquals(0, ana.probe.started.size)
            assertEquals(0, bea.probe.left.size)
            assertTrue(ana.hasHalves())
        }

    @Test
    fun `without connection a half that is not here is not missed`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            ana.probe.startErrors += OnlineError.Rejected
            ana.open().close()
            settle()
            ana.store.remove(ana.me, "rooms")
            ana.client.connected = false

            assertEquals(OnlineStatus.Loading, ana.open().status)
        }

    @Test
    fun `a failure to start is not repeated until something changes`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            repeat(20) { ana.probe.startErrors += OnlineError.NoConnection }
            val match = ana.open()
            assertEquals(1, ana.probe.started.size)
            assertEquals(OnlineStatus.Starting, match.status)
            assertEquals(setOf<OnlineNotice>(OnlineNotice.NoConnection), match.notices)

            // The same room again: only the name changes.
            bea.client.repository.forgetName(table.id)
            settle()
            assertEquals(1, ana.probe.started.size)

            repeat(5) {
                ana.client.connected = false
                settle()
                ana.client.connected = true
                settle()
            }
            assertEquals(4, ana.probe.started.size)

            match.retry()
            settle()
            assertEquals(5, ana.probe.started.size)
        }

    @Test
    fun `another guest in the same seat is a change`() =
        roomDesk {
            val carlos = Device(table.device("Carlos"), this)
            createRoom(ana.app())
            joinElsewhere()
            ana.probe.startErrors += OnlineError.Rejected
            val match = ana.open()
            assertEquals(1, ana.probe.started.size)

            // One goes and another comes before this device looks.
            bea.client.repository.leave(table.id)
            carlos.client.repository.join(table.id, "Carlos", TestWorld.HALVES[2])
            settle()

            assertEquals(2, ana.probe.started.size)
            assertEquals(OnlineStatus.YourTurn, match.status)
        }

    @Test
    fun `a change while it was being started counts although it arrived before the answer`() =
        roomDesk {
            val carlos = Device(table.device("Carlos"), this)
            createRoom(ana.app())
            joinElsewhere()
            val held = CompletableDeferred<Unit>()
            ana.probe.startHeld = held
            ana.probe.startErrors += OnlineError.OutOfDate
            val match = ana.open()
            bea.client.repository.leave(table.id)
            carlos.client.repository.join(table.id, "Carlos", TestWorld.HALVES[2])
            settle()

            held.complete(Unit)
            settle()

            assertEquals(2, ana.probe.started.size)
            assertEquals(OnlineStatus.YourTurn, match.status)
        }

    @Test
    fun `what the server says about starting is shown and not repeated`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            val answers =
                mapOf(
                    OnlineError.RoomExpired to OnlineStatus.RoomExpired,
                    OnlineError.UpdateRequired(2) to OnlineStatus.UpdateApp,
                    OnlineError.RoomNotFound to OnlineStatus.RoomClosed,
                )
            for ((error, status) in answers) {
                ana.probe.started.clear()
                ana.probe.startErrors += error
                val match = ana.open()

                assertEquals(status, match.status)
                assertEquals(emptySet(), match.notices)
                bea.client.repository.forgetName(table.id)
                settle()
                assertEquals(1, ana.probe.started.size, "$error")
                match.close()
                settle()
            }
        }

    @Test
    fun `a room of another version is only closed or left`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            for ((appCompat, status) in listOf(0 to OnlineStatus.UpdateApp, 2 to OnlineStatus.OlderVersion(false))) {
                val app = ana.app(appCompat = appCompat)
                app.startPendingRooms()
                val match = app.match(table.id)
                val list = look(app)
                assertEquals(status, match.status)
                assertEquals(status, list.entries.single().status)
                assertEquals(status, bea.open(appCompat = appCompat).status)
            }
            assertEquals(0, ana.probe.started.size)
            assertEquals(done, bea.open(appCompat = 2).leave())
            assertEquals(done, ana.open(appCompat = 2).closeRoom())
        }

    @Test
    fun `a guest leaves`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            val match = bea.open()
            assertEquals(OnlineStatus.WaitingForStart, match.status)

            assertEquals(done, match.leave())
            settle()

            assertEquals(OnlineStatus.RoomClosed, match.status)
            assertEquals(emptySet(), match.notices)
            assertEquals(listOf(ana.me), table.game.seats)
            assertEquals(0, bea.probe.listening)
        }

    @Test
    fun `a guest who comes back sees the room again without closing it before`() =
        roomDesk(TestWorld.THREE) {
            createRoom(ana.app(), TestWorld.THREE)
            val app = bea.app()
            assertEquals(done, app.join(table.id, "Bea"))
            val first = app.match(table.id)
            settle()
            // Joining again while it is inside changes nothing.
            assertEquals(done, app.join(table.id, "Bea"))
            assertTrue(app.match(table.id) === first)
            first.leave()
            settle()
            assertTrue(app.match(table.id) === first)

            assertEquals(done, app.join(table.id, "Bea"))
            val again = app.match(table.id)
            settle()

            assertEquals(OnlineStatus.WaitingForStart, again.status)
            assertEquals(OnlineStatus.RoomClosed, first.status)
            assertEquals(1, bea.probe.listening)
        }

    @Test
    fun `a room opened before it got in is seen after creating it again`() =
        roomDesk {
            val app = ana.app()
            ana.probe.createsLate = true
            app.create(table.id, TestWorld.TWO, "Ana")
            ana.probe.createsLate = false
            assertEquals(OnlineStatus.RoomClosed, app.match(table.id).also { settle() }.status)

            createRoom(app)

            assertEquals(OnlineStatus.WaitingForRival, app.match(table.id).also { settle() }.status)
        }

    @Test
    fun `with the clock days ahead a guest is out each time`() =
        roomDesk(TestWorld.THREE) {
            createRoom(ana.app(), TestWorld.THREE)
            val app = bea.app(ahead = 8 * DAY)
            repeat(2) {
                assertEquals(done, app.join(table.id, "Bea"))
                assertEquals(OnlineStatus.RoomExpired, app.match(table.id).also { settle() }.status)
                assertEquals(listOf(ana.me), table.game.seats)
            }
            // Only putting the clock right helps.
            val right = bea.app()
            assertEquals(done, right.join(table.id, "Bea"))
            assertEquals(OnlineStatus.WaitingForStart, right.match(table.id).also { settle() }.status)
        }

    @Test
    fun `a guest goes by itself when the room expires and the creator does not`() =
        roomDesk {
            ana.probe.startErrors += OnlineError.Rejected
            val app = ana.app()
            createRoom(app)
            val creator = app.match(table.id)
            joinElsewhere()
            val guest = bea.open()

            pass(TestWorld.TWO.roomDays * 24 * 60 * MILLIS_PER_MINUTE)
            assertEquals(OnlineStatus.WaitingForStart, guest.status)
            pass(1)

            assertEquals(OnlineStatus.RoomExpired, guest.status)
            assertEquals(1, bea.probe.left.size)
            assertEquals(listOf(ana.me), table.game.seats)
            assertEquals(OnlineStatus.RoomExpired, creator.status)
            assertEquals(0, ana.probe.left.size + ana.probe.closed.size)
            assertEquals(done, creator.closeRoom())
        }

    @Test
    fun `a guest who opens an expired room goes when there is connection`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            passRoom()
            bea.probe.leaveErrors += OnlineError.NoConnection
            val match = bea.open()
            assertEquals(OnlineStatus.RoomExpired, match.status)
            assertEquals(listOf(ana.me, bea.me), table.game.seats)

            match.retry()
            settle()

            assertEquals(OnlineStatus.RoomExpired, match.status)
            assertEquals(emptySet(), match.notices)
            assertEquals(listOf(ana.me), table.game.seats)
        }

    @Test
    fun `a guest without connection when the room expires waits for it to go`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            val match = bea.open()
            bea.client.connected = false
            passRoom()
            match.retry()
            settle()
            assertEquals(OnlineStatus.RoomExpired, match.status)
            assertEquals(0, bea.probe.left.size)

            bea.client.connected = true
            settle()
            assertEquals(1, bea.probe.left.size)
            assertEquals(listOf(ana.me), table.game.seats)
        }

    @Test
    fun `a guest whose seat is of another is out`() =
        roomDesk {
            val carlos = Device(table.device("Carlos"), this)
            createRoom(ana.app())
            joinElsewhere()
            bea.client.loseNextResponse()
            bea.client.repository.leave(table.id)
            carlos.client.repository.join(table.id, "Carlos", TestWorld.HALVES[2])

            val match = bea.open()
            assertEquals(OnlineStatus.RoomClosed, match.status)
            assertEquals(done, match.leave())
            assertEquals(
                OnlineResult.Failure(OnlineError.Unexpected("the match is closed")),
                match.run {
                    close()
                    leave()
                },
            )
        }

    @Test
    fun `the guest sees the room closed`() =
        roomDesk {
            val app = ana.app()
            createRoom(app)
            joinElsewhere(bea)
            val guest = bea.open()
            ana.client.repository.closeRoom(table.id)
            settle()
            assertEquals(OnlineStatus.RoomClosed, guest.status)
        }

    @Test
    fun `whoever asks to close can go away`() =
        roomDesk {
            createRoom(ana.app())
            val match = ana.open()
            val asking = scope.launch { match.closeRoom() }
            settle()
            asking.cancel()
            settle()
            assertTrue(table.id !in table.server.data.value.games)
            assertTrue(!ana.hasHalves())
        }

    @Test
    fun `the half that starts it is the one of the hash`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            ana.open()
            assertEquals(table.game.seedHash, Sha256.hex(table.game.seeds.getValue(ana.me)))
        }
}

package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.DrawReason
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.online.memory.Table
import kotlinx.coroutines.async
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The list of games, and creating and joining a room. */
class OnlineGamesTest {
    private val done = OnlineResult.Success(Unit)

    private suspend fun OnlineGames.closedGames(): List<GameEntry> =
        assertIs<OnlineResult.Success<List<GameEntry>>>(closed()).value

    // Creating

    @Test
    fun `repeating the creation of a room does not make two`() =
        roomDesk {
            val app = ana.app()
            val id = app.newId()
            ana.client.loseNextResponse()
            assertEquals(OnlineResult.Failure(OnlineError.NoConnection), app.create(id, TestWorld.TWO, "Ana"))

            // Also after opening the app again.
            val room = assertIs<OnlineResult.Success<OnlineGame>>(ana.app().create(id, TestWorld.TWO, "Ana")).value

            assertEquals(
                listOf(room),
                table.server.data.value.games.values
                    .toList(),
            )
            assertEquals(id, room.id)
            assertTrue(app.newId() != id)
        }

    @Test
    fun `if the half cannot be saved the room is not created`() =
        roomDesk {
            val app = ana.app()
            createRoom(app)
            val saved = ana.store.read(ana.me, "rooms")
            ana.probe.created.clear()

            ana.store.broken = true
            val broken = app.create(Table.gameId(2), TestWorld.TWO, "Ana")
            ana.store.broken = false
            ana.store.unreadable = true
            val unreadable = app.create(Table.gameId(2), TestWorld.TWO, "Ana")
            ana.store.unreadable = false

            for (result in listOf(broken, unreadable)) {
                assertIs<OnlineError.Unexpected>(assertIs<OnlineResult.Failure>(result).error)
            }
            assertEquals(0, ana.probe.created.size)
            assertEquals(saved, ana.store.read(ana.me, "rooms"))
        }

    @Test
    fun `two rooms created at once keep their halves`() =
        roomDesk {
            val app = ana.app()
            val ids = (1..5).map { Table.gameId(it) }
            ids.map { id -> scope.async { app.create(id, TestWorld.TWO, "Ana") } }.forEach { it.await() }
            for (id in ids) assertEquals(done, bea.client.repository.join(id, "Bea", TestWorld.HALVES[1]))

            look(app)

            val games = table.server.data.value.games.values
            assertEquals(5, games.size)
            assertTrue(games.all { it.state == OnlineGameState.PLAYING })
        }

    @Test
    fun `what this app cannot play is not created`() =
        roomDesk {
            val app = ana.app()
            val wrong =
                listOf(
                    TestWorld.TWO.copy(compat = 2),
                    TestWorld.TWO.copy(firstSeat = 1),
                    TestWorld.TWO.copy(dice = DiceModel.RIVAL_VALUES),
                )
            for (setup in wrong) {
                assertEquals(OnlineResult.Failure(OnlineError.Rejected), app.create(app.newId(), setup, "Ana"))
            }
            assertEquals(0, ana.probe.created.size)
        }

    // Joining

    @Test
    fun `a code is looked at and then joined`() =
        roomDesk {
            val room = createRoom(ana.app())
            val app = bea.app()

            assertEquals(RoomPreview.Joinable(room), app.preview(room.code))
            bea.client.loseNextResponse()
            assertEquals(OnlineResult.Failure(OnlineError.NoConnection), app.join(room.id, "Bea"))
            val half = table.game.seeds.getValue(bea.me)
            assertEquals(done, app.join(room.id, "Bea"))

            assertEquals(half, table.game.seeds.getValue(bea.me))
            assertEquals(RoomPreview.AlreadyIn(table.game), app.preview(room.code))
        }

    @Test
    fun `it says why a room cannot be joined`() =
        roomDesk {
            val room = createRoom(ana.app())
            val carlos = Device(table.device("Carlos"), this)

            suspend fun reason(
                device: Device = carlos,
                code: GameCode = room.code,
                appCompat: Int = ONLINE_COMPAT,
            ) = assertIs<RoomPreview.NotJoinable>(device.app(appCompat = appCompat).preview(code)).reason

            fun because(error: OnlineError) = JoinRefusal.Refused(error)

            assertEquals(because(OnlineError.RoomNotFound), reason(code = GameCode("ZZZZZZZZ")))
            assertEquals(because(OnlineError.OwnRoom), reason(device = ana))
            assertEquals(JoinRefusal.UpdateApp, reason(appCompat = 0))
            assertEquals(JoinRefusal.CreatorMustUpdate, reason(appCompat = 2))
            engineFor = { null }
            assertEquals(JoinRefusal.UnknownData, reason())
            engineFor = { TestWorld.engine }
            carlos.client.connected = false
            assertEquals(because(OnlineError.NoConnection), reason())
            carlos.client.connected = true
            table.server.quotaExceeded = true
            assertEquals(because(OnlineError.QuotaExceeded), reason())
            table.server.quotaExceeded = false

            passRoom()
            assertEquals(because(OnlineError.RoomExpired), reason())
        }

    @Test
    fun `a full room or one with sides of its own cannot be joined`() =
        roomDesk {
            val carlos = Device(table.device("Carlos"), this)
            // Written by an app that does not check it.
            table.room(ana.client, setup = TestWorld.TWO.copy(firstSeat = 1))
            val app = carlos.app()
            assertEquals(RoomPreview.NotJoinable(JoinRefusal.UnknownData), app.preview(table.game.code))
            joinElsewhere()
            val full = RoomPreview.NotJoinable(JoinRefusal.Refused(OnlineError.RoomFull))
            assertEquals(full, app.preview(table.game.code))
        }

    // The list

    @Test
    fun `the list says how each open game stands`() =
        desk {
            val mine = look(ana.app())
            val theirs = look(bea.app())
            assertEquals(OnlineStatus.YourTurn, mine.entries.single().status)
            assertEquals(OnlineStatus.RivalTurn(ana.me), theirs.entries.single().status)
            assertEquals(OnlineStatus.UpdateApp, look(ana.app(appCompat = 0)).entries.single().status)
            assertEquals(OnlineStatus.OlderVersion(false), look(ana.app(appCompat = 2)).entries.single().status)

            bea.client.repository.abandon(table.id)
            settle()
            assertEquals(emptyList(), mine.entries)
        }

    @Test
    fun `a closed game has no result until it is opened`() =
        desk {
            while (!script.state.isOver) turnElsewhere()
            val app = ana.app()
            assertNull(app.closedGames().single().status)

            val status = app.match(table.id).also { settle() }.status

            assertIs<OnlineStatus.Finished>(status)
            assertEquals(status, app.closedGames().single().status)
            assertEquals(
                status,
                ana
                    .app(appCompat = 2)
                    .closedGames()
                    .single()
                    .status,
            )
            val other = ana.open(appCompat = 2)
            assertEquals(status, other.status)
            assertNull(
                bea
                    .app()
                    .closedGames()
                    .single()
                    .status,
            )
        }

    @Test
    fun `nothing is saved while it is being played`() =
        desk {
            val match = ana.open()
            turnElsewhere()
            assertIs<OnlineStatus.RivalTurn>(match.status)
            assertEquals(StoredText.Nothing, ana.store.read(ana.me, "verdict.${table.id.value}"))
        }

    @Test
    fun `what was saved goes with what the document says now`() =
        desk {
            val app = ana.app()
            app.match(table.id)
            turnElsewhere()
            bea.client.repository.abandon(table.id)
            settle()
            assertEquals(OnlineStatus.Left(bea.me, false), app.closedGames().single().status)

            // Everything was legal: marking it changes nothing.
            bea.client.repository.invalidate(table.id, 1)
            settle()

            assertSameAsFresh(OnlineStatus.Left(bea.me, false))
        }

    @Test
    fun `a finished game marked afterwards keeps its result`() =
        desk {
            val match = ana.open()
            while (!script.state.isOver) turnElsewhere()
            val status = assertIs<OnlineStatus.Finished>(match.status)
            bea.client.repository.invalidate(table.id, 1)
            settle()

            assertSameAsFresh(status)
        }

    @Test
    fun `an illegal game is told apart before and after it is marked`() =
        desk {
            val match = ana.open()
            turnElsewhere()
            ana.probe.invalidateErrors += OnlineError.NoConnection
            val illegal = script.write(*script.restOfTurn().toTypedArray()).copy(next = Next.Over)
            send(illegal)
            assertEquals(OnlineGameState.FINISHED, table.game.state)
            assertEquals(OnlineStatus.IllegalSubmission(bea.me, illegal.number), match.status)
            assertEquals(
                match.status,
                ana
                    .app()
                    .closedGames()
                    .single()
                    .status,
            )

            bea.client.repository.invalidate(table.id, illegal.number)
            settle()

            assertSameAsFresh(OnlineStatus.Invalid(bea.me, illegal.number))
        }

    /** The list, the game open in an app that cannot repeat it, and one that has nothing saved. */
    private suspend fun Desk.assertSameAsFresh(status: OnlineStatus) {
        assertEquals(OnlineGameState.INVALID, table.game.state)
        assertEquals(
            status,
            ana
                .app()
                .closedGames()
                .single()
                .status,
        )
        assertEquals(status, ana.open(appCompat = 2).status)
        assertEquals(status, ana.open().status)
        assertEquals(status, bea.open().status)
    }

    @Test
    fun `a game voided needs nothing saved`() =
        desk {
            table.server.requiredCompat = 2
            assertEquals(done, ana.client.repository.voidOutdated(table.id))
            assertEquals(
                OnlineStatus.Voided,
                ana
                    .app()
                    .closedGames()
                    .single()
                    .status,
            )
        }

    @Test
    fun `every kind of end is read as it was saved and what is not understood is ignored`() =
        roomDesk {
            val ends = JudgedEndStore(ana.store, ana.me)
            val saved =
                listOf(
                    JudgedEnd(3),
                    JudgedEnd(4, GameResult.Won(listOf(Side.WESTERN_ALLIES, Side.USSR), VictoryReason.SURRENDER, 2)),
                    JudgedEnd(5, GameResult.Drawn(3, DrawReason.CAMPAIGN_OVER)),
                    JudgedEnd(6, illegal = JudgedEnd.IllegalMark(PlayerId("x"), 6)),
                )
            for (end in saved) {
                assertTrue(ends.save(table.id, end))
                assertEquals(end, ends.load(table.id))
            }
            for (text in listOf("", "{}", """{"formatVersion":2,"last":1,"won":null,"drawn":null,"illegal":null}""")) {
                ana.store.write(ana.me, "verdict.${table.id.value}", text)
                assertNull(ends.load(table.id), text)
            }
            // It is of the game as it was with other submissions.
            val closed = TestWorld.started().copy(last = 2, state = OnlineGameState.ABANDONED, left = TestWorld.ANA)
            assertNull(JudgedEnd(3).statusIn(closed))
            assertEquals(OnlineStatus.Left(TestWorld.ANA, false), JudgedEnd(2).statusIn(closed))
        }
}

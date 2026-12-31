package com.jesuslcorominas.mesademando.online.memory

import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.online.DiceModel
import com.jesuslcorominas.mesademando.online.GameCode
import com.jesuslcorominas.mesademando.online.Next
import com.jesuslcorominas.mesademando.online.OnlineError
import com.jesuslcorominas.mesademando.online.OnlineGame
import com.jesuslcorominas.mesademando.online.OnlineGameId
import com.jesuslcorominas.mesademando.online.OnlineGameState
import com.jesuslcorominas.mesademando.online.OnlineResult
import com.jesuslcorominas.mesademando.online.TestWorld.HALVES
import com.jesuslcorominas.mesademando.online.TestWorld.THREE
import com.jesuslcorominas.mesademando.online.TestWorld.TWO
import com.jesuslcorominas.mesademando.online.memory.Table.Companion.HASH
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Creating, finding, joining, leaving, closing and starting a room: what each writes and what is refused. */
class InMemoryRoomTest {
    private val table = Table()

    @Test
    fun createWritesTheWholeGame() =
        runTest {
            val ana = table.device("Ana")

            val created = ana.repository.create(table.id, TWO, "Ana", HASH)

            val expected =
                OnlineGame(
                    id = table.id,
                    setup = TWO,
                    code = table.game.code,
                    createdAt = table.now,
                    seats = listOf(ana.me),
                    names = mapOf(ana.me to "Ana"),
                    seedHash = HASH,
                    seeds = emptyMap(),
                    state = OnlineGameState.WAITING,
                    last = 0,
                    turn = null,
                    turnStartedAt = null,
                    missed = emptyMap(),
                    left = null,
                    closedBy = null,
                    about = null,
                    updatedAt = table.now,
                    fromCache = false,
                )
            assertEquals(OnlineResult.Success(expected), created)
            assertEquals(expected, table.game)
            assertTrue(Regex("[A-HJ-NP-Z2-9]{8}").matches(expected.code.value))
        }

    @Test
    fun createTriesAnotherCodeWhenItIsTaken() =
        runTest {
            val codes = listOf("AAAAAAAA", "AAAAAAAA", "BBBBBBBB").map(::GameCode).iterator()
            val server = InMemoryOnline(clock = { 0 }, newCode = codes::next)
            val ana = server.client().also { it.account.playWithoutAccount("Ana") }

            val made = (1..2).map { ana.repository.create(Table.gameId(it), TWO, "Ana", HASH) }

            assertEquals(
                listOf("AAAAAAAA", "BBBBBBBB"),
                made.map { assertIs<OnlineResult.Success<OnlineGame>>(it).value.code.value },
            )
        }

    @Test
    fun createRefusesWhatTheRulesDoNotAccept() =
        runTest {
            val ana = table.device("Ana")
            val wrong =
                listOf(
                    TWO.copy(scenario = ""),
                    TWO.copy(scenario = "Strip"),
                    TWO.copy(ruleset = "a".repeat(41)),
                    TWO.copy(players = 1, sides = TWO.sides.mapValues { 0 }),
                    TWO.copy(players = 3),
                    TWO.copy(sides = mapOf(Side.AXIS to 0)),
                    TWO.copy(sides = TWO.sides + (Side.NEUTRAL to 1)),
                    TWO.copy(sides = TWO.sides + (Side.AXIS to 2)),
                    TWO.copy(firstSeat = 2),
                    TWO.copy(firstSeat = -1),
                    TWO.copy(deadlineMinutes = 60),
                    TWO.copy(maxMissed = 0),
                    TWO.copy(maxMissed = 10),
                    TWO.copy(roomDays = 0),
                    TWO.copy(roomDays = 31),
                    TWO.copy(dice = DiceModel.RIVAL_VALUES),
                )

            for (setup in wrong) {
                table.assertRefused(OnlineError.Rejected) { ana.repository.create(table.id, setup, "Ana", HASH) }
            }
            for (name in listOf("", "a".repeat(21), "a\nb")) {
                table.assertRefused(OnlineError.Rejected) { ana.repository.create(table.id, TWO, name, HASH) }
            }
            for (hash in listOf("", HASH.uppercase(), HASH.drop(1))) {
                table.assertRefused(OnlineError.Rejected) { ana.repository.create(table.id, TWO, "Ana", hash) }
            }
            table.assertRefused(OnlineError.Rejected) { ana.repository.create(OnlineGameId("short"), TWO, "Ana", HASH) }
        }

    @Test
    fun createIsRefusedWhenTheIdIsTaken() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.room(ana)

            table.assertRefused(OnlineError.Rejected) { bea.repository.create(table.id, TWO, "Bea", HASH) }
            table.assertRefused(OnlineError.Rejected) {
                ana.repository.create(table.id, TWO, "Ana", HASH.reversed())
            }
        }

    @Test
    fun anOldVersionNeitherCreatesNorJoinsNorStarts() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val carlos = table.device("Carlos")
            table.room(ana, bea, setup = THREE)
            table.server.requiredCompat = 2
            val update = OnlineError.UpdateRequired(2)

            table.assertRefused(update) { ana.repository.create(Table.gameId(2), TWO, "Ana", HASH) }
            table.assertRefused(update) { carlos.repository.join(table.id, "Carlos", HALVES[2]) }

            table.server.requiredCompat = 1
            assertEquals(DONE, carlos.repository.join(table.id, "Carlos", HALVES[2]))
            table.server.requiredCompat = 2
            table.assertRefused(update) { ana.repository.start(table.id, HALVES[0]) }
            assertEquals(OnlineResult.Success(2), ana.repository.requiredCompat())
        }

    @Test
    fun withoutTheConfigurationNobodyCreatesNorJoins() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.room(ana)
            table.server.requiredCompat = null

            table.assertRefused(OnlineError.Rejected) { ana.repository.create(Table.gameId(2), TWO, "Ana", HASH) }
            table.assertRefused(OnlineError.Rejected) { bea.repository.join(table.id, "Bea", HALVES[1]) }
            assertIs<OnlineError.Unexpected>(assertIs<OnlineResult.Failure>(ana.repository.requiredCompat()).error)
        }

    @Test
    fun joinTakesTheNextSeatAndIsReadyWhenFull() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val carlos = table.device("Carlos")
            val empty = table.room(ana, setup = THREE)
            table.now += 5

            assertEquals(DONE, bea.repository.join(table.id, "Bea", HALVES[1]))

            val one =
                empty.copy(
                    seats = listOf(ana.me, bea.me),
                    names = mapOf(ana.me to "Ana", bea.me to "Bea"),
                    seeds = mapOf(bea.me to HALVES[1]),
                    updatedAt = table.now,
                )
            assertEquals(one, table.game)

            assertEquals(DONE, carlos.repository.join(table.id, "Carlos", HALVES[2]))

            val full =
                one.copy(
                    seats = one.seats + carlos.me,
                    names = one.names + (carlos.me to "Carlos"),
                    seeds = one.seeds + (carlos.me to HALVES[2]),
                    state = OnlineGameState.READY,
                )
            assertEquals(full, table.game)
        }

    @Test
    fun findAndJoinSayWhyThereIsNoSeat() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val carlos = table.device("Carlos")
            val code = table.room(ana).code

            table.assertRefused(OnlineError.RoomNotFound) { bea.repository.find(GameCode("ZZZZZZZZ")) }
            table.assertRefused(OnlineError.RoomNotFound) { bea.repository.join(Table.gameId(9), "Bea", HALVES[1]) }
            table.assertRefused(OnlineError.OwnRoom) { ana.repository.find(code) }
            table.assertRefused(OnlineError.OwnRoom) { ana.repository.join(table.id, "Ana", HALVES[1]) }
            for (half in listOf("", HALVES[2].uppercase())) {
                table.assertRefused(OnlineError.Rejected) { bea.repository.join(table.id, "Bea", half) }
            }
            table.assertRefused(OnlineError.Rejected) { bea.repository.join(table.id, "", HALVES[1]) }

            assertEquals(OnlineResult.Success(table.game), bea.repository.find(code))
            bea.repository.join(table.id, "Bea", HALVES[1])

            assertEquals(OnlineResult.Success(table.game), bea.repository.find(code))
            table.assertRefused(OnlineError.RoomFull) { carlos.repository.find(code) }
            table.assertRefused(OnlineError.RoomFull) { carlos.repository.join(table.id, "Carlos", HALVES[2]) }

            ana.repository.start(table.id, HALVES[0])
            table.assertRefused(OnlineError.RoomNotFound) { carlos.repository.find(code) }
        }

    @Test
    fun aRoomExpiresOnceItsDaysArePassed() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val carlos = table.device("Carlos")
            val room = table.room(ana, setup = THREE)
            table.now = room.createdAt + room.setup.roomDays * DAY

            assertEquals(DONE, bea.repository.join(table.id, "Bea", HALVES[1]))
            table.now++

            table.assertRefused(OnlineError.RoomExpired) { carlos.repository.join(table.id, "Carlos", HALVES[2]) }
            table.assertRefused(OnlineError.RoomExpired) { carlos.repository.find(room.code) }
            table.assertRefused(OnlineError.RoomExpired) { ana.repository.start(table.id, HALVES[0]) }
            // The creator is taken to the room, where it can be closed.
            table.assertRefused(OnlineError.OwnRoom) { ana.repository.find(room.code) }
            assertEquals(DONE, bea.repository.leave(table.id))
            assertEquals(DONE, ana.repository.closeRoom(table.id))
        }

    @Test
    fun leaveTakesAwayOnlyWhatIsOnesOwn() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val empty = table.room(ana)
            bea.repository.join(table.id, "Bea", HALVES[1])
            table.now += 5

            assertEquals(DONE, bea.repository.leave(table.id))

            assertEquals(empty.copy(updatedAt = table.now), table.game)
        }

    @Test
    fun whoCannotLeaveNorClose() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.room(ana, bea)

            table.assertRefused(OnlineError.Rejected) { ana.repository.leave(table.id) }
            table.assertRefused(OnlineError.Rejected) { bea.repository.closeRoom(table.id) }

            ana.repository.start(table.id, HALVES[0])
            table.assertRefused(OnlineError.OutOfDate) { bea.repository.leave(table.id) }
            table.assertRefused(OnlineError.OutOfDate) { ana.repository.closeRoom(table.id) }
        }

    @Test
    fun closingTheRoomDeletesItAndItsCode() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val code = table.room(ana, bea).code

            assertEquals(DONE, ana.repository.closeRoom(table.id))

            assertTrue(
                table.server.data.value.games
                    .isEmpty(),
            )
            table.assertRefused(OnlineError.RoomNotFound) { bea.repository.find(code) }
        }

    @Test
    fun startShowsTheHalfAndGivesTheTurnToTheFirstSeat() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val carlos = table.device("Carlos")
            val room = table.room(ana, bea, carlos, setup = THREE)
            table.now += 5

            assertEquals(DONE, ana.repository.start(table.id, HALVES[0]))

            val expected =
                room.copy(
                    seeds = room.seeds + (ana.me to HALVES[0]),
                    state = OnlineGameState.PLAYING,
                    turn = bea.me,
                    turnStartedAt = table.now,
                    missed = mapOf(ana.me to 0, bea.me to 0, carlos.me to 0),
                    updatedAt = table.now,
                )
            assertEquals(expected, table.game)
            assertTrue(
                table.server.data.value.codes
                    .isEmpty(),
            )
        }

    @Test
    fun startIsRefusedWithoutEverybodyOrWithAnotherHalf() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.room(ana)

            table.assertRefused(OnlineError.OutOfDate) { ana.repository.start(table.id, HALVES[0]) }
            bea.repository.join(table.id, "Bea", HALVES[1])
            table.assertRefused(OnlineError.Rejected) { ana.repository.start(table.id, HALVES[2]) }
            table.assertRefused(OnlineError.Rejected) { bea.repository.start(table.id, HALVES[0]) }
            table.assertRefused(OnlineError.RoomNotFound) { ana.repository.start(Table.gameId(9), HALVES[0]) }
        }

    @Test
    fun aRoomIsNotPlayedNorEnded() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.room(ana, bea)
            val play = ana.submission(1, Next.Same)

            table.assertRefused(OnlineError.Rejected) { ana.repository.submit(table.id, play) }
            table.assertRefused(OnlineError.Rejected) { ana.repository.abandon(table.id) }
            table.assertRefused(OnlineError.Rejected) { ana.repository.dismiss(table.id, bea.me) }
            table.assertRefused(OnlineError.Rejected) { ana.repository.voidOutdated(table.id) }
            table.assertRefused(OnlineError.Rejected) { ana.repository.invalidate(table.id, 1) }
        }
}

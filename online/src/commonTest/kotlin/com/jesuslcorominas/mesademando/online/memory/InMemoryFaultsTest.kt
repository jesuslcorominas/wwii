package com.jesuslcorominas.mesademando.online.memory

import com.jesuslcorominas.mesademando.online.Next
import com.jesuslcorominas.mesademando.online.OnlineError
import com.jesuslcorominas.mesademando.online.OnlineGame
import com.jesuslcorominas.mesademando.online.OnlineResult
import com.jesuslcorominas.mesademando.online.TestWorld.HALVES
import com.jesuslcorominas.mesademando.online.TestWorld.TWO
import com.jesuslcorominas.mesademando.online.memory.Table.Companion.HASH
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Without connection, without quota, without a session, and what is observed meanwhile. */
@OptIn(ExperimentalCoroutinesApi::class)
class InMemoryFaultsTest {
    private val table = Table()

    /** What a flow has given so far. */
    private class Seen<T>(
        val values: MutableList<T>,
        val job: Job,
    )

    private fun <T> TestScope.watch(flow: Flow<T>): Seen<T> {
        val values = mutableListOf<T>()
        return Seen(values, launch(UnconfinedTestDispatcher(testScheduler)) { flow.toList(values) })
    }

    private fun operations(client: InMemoryClient): List<suspend () -> OnlineResult<*>> {
        val repository = client.repository
        return listOf(
            { repository.create(Table.gameId(2), TWO, "Ana", HASH) },
            { repository.find(table.game.code) },
            { repository.join(table.id, "Ana", HALVES[1]) },
            { repository.leave(table.id) },
            { repository.closeRoom(table.id) },
            { repository.start(table.id, HALVES[0]) },
            { repository.submit(table.id, client.submission(1, Next.Same)) },
            { repository.abandon(table.id) },
            { repository.dismiss(table.id, client.me) },
            { repository.voidOutdated(table.id) },
            { repository.invalidate(table.id, 1) },
            { repository.forgetName(table.id) },
            { repository.requiredCompat() },
            { repository.closedGames() },
            { repository.submissionsAfter(table.id, 0, 0) },
        )
    }

    @Test
    fun withoutConnectionNothingGetsIn() =
        runTest {
            val ana = table.device("Ana")
            table.started(ana, table.device("Bea"))
            ana.connected = false

            for (operation in operations(ana)) table.assertRefused(OnlineError.NoConnection, operation)

            ana.connected = true
            assertEquals(DONE, ana.repository.submit(table.id, ana.submission(1, Next.Same)))
        }

    @Test
    fun withoutQuotaNothingGetsIn() =
        runTest {
            val ana = table.device("Ana")
            table.started(ana, table.device("Bea"))
            table.server.quotaExceeded = true

            for (operation in operations(ana)) table.assertRefused(OnlineError.QuotaExceeded, operation)
        }

    @Test
    fun withoutASessionNothingGetsIn() =
        runTest {
            val ana = table.device("Ana")
            table.started(ana, table.device("Bea"))
            val nobody = table.server.client().repository

            table.assertRefused(OnlineError.NotSignedIn) { nobody.create(Table.gameId(2), TWO, "Ana", HASH) }
            table.assertRefused(OnlineError.NotSignedIn) { nobody.closedGames() }
            assertEquals(refused(OnlineError.NotSignedIn), nobody.observeGame(table.id).first())
            assertEquals(refused(OnlineError.NotSignedIn), nobody.observeOpenGames().first())
        }

    @Test
    fun aGameIsFollowedAndGoesOnFromTheCacheWithoutConnection() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val first = table.started(ana, bea)
            val seen = watch(bea.repository.observeGame(table.id))

            bea.connected = false
            ana.repository.submit(table.id, ana.submission(1, Next.Same))
            bea.connected = true

            assertEquals<List<OnlineResult<OnlineGame>>>(
                listOf(first, first.copy(fromCache = true), table.game).map { OnlineResult.Success(it) },
                seen.values,
            )
            seen.job.cancel()
        }

    @Test
    fun whatWasNeverSeenIsNotInTheCache() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.started(ana, bea)
            bea.connected = false

            assertEquals(refused(OnlineError.NoConnection), bea.repository.observeGame(table.id).first())
            assertEquals(OnlineResult.Success(emptyList()), bea.repository.observeOpenGames().first())
        }

    @Test
    fun theListGoesOnFromTheCacheToo() =
        runTest {
            val ana = table.device("Ana")
            val game = table.started(ana, table.device("Bea"))
            val seen = watch(ana.repository.observeOpenGames())

            ana.connected = false
            ana.connected = true
            ana.repository.abandon(table.id)

            assertEquals<List<OnlineResult<List<OnlineGame>>>>(
                listOf(listOf(game), listOf(game.copy(fromCache = true)), listOf(game), emptyList())
                    .map { OnlineResult.Success(it) },
                seen.values,
            )
            seen.job.cancel()
        }

    @Test
    fun followingGoesOnWhenThereIsQuotaAgain() =
        runTest {
            val ana = table.device("Ana")
            val game = table.room(ana)
            val seen = watch(ana.repository.observeGame(table.id))

            table.server.quotaExceeded = true
            table.server.quotaExceeded = false

            assertEquals(
                listOf(OnlineResult.Success(game), refused(OnlineError.QuotaExceeded), OnlineResult.Success(game)),
                seen.values,
            )
            seen.job.cancel()
        }

    @Test
    fun followingARoomEndsWhenItIsDeleted() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.room(ana, bea)
            val seen = watch(bea.repository.observeGame(table.id))

            ana.repository.closeRoom(table.id)

            assertEquals(refused(OnlineError.RoomNotFound), seen.values.last())
            assertEquals(2, seen.values.size)
            assertTrue(seen.job.isCompleted)
        }

    /** Somebody looks at the room before joining, and another player takes the last seat. */
    @Test
    fun followingARoomEndsWhenAnotherOneFillsIt() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val carlos = table.device("Carlos")
            val room = table.room(ana)
            val seen = watch(carlos.repository.observeGame(table.id))
            assertFalse(seen.job.isCompleted)

            bea.repository.join(table.id, "Bea", HALVES[1])

            assertEquals(listOf(OnlineResult.Success(room), refused(OnlineError.RoomFull)), seen.values)
            assertTrue(seen.job.isCompleted)
        }
}

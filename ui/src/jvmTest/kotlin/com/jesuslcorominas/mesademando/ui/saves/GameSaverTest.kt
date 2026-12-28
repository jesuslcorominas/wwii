package com.jesuslcorominas.mesademando.ui.saves

import com.jesuslcorominas.mesademando.core.game.DrawReason
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class GameSaverTest {
    private val library = GameLibrary.of(TestData.documents())
    private val session = NewGameModel.initial(library).start(seed = 44)
    private val storage = InMemorySaveStorage()
    private val saves = SavedGames(storage)
    private val scope = CoroutineScope(Dispatchers.Default + Job())
    private val id = saves.newId()

    /** The game deployed: the movement phase of the first side is next to come. */
    private val deployed =
        PlayLog.of(session.context, session.initialState, AutoDeployment.actions(session.context, session.initialState))

    private fun endPhase(log: PlayLog): PlayLog =
        assertIs<PlayLog.Step.Applied>(log.apply(GameAction.EndPhase(log.state.activeSide))).log

    @AfterTest
    fun stop() = scope.cancel()

    @Test
    fun aPhaseEndSavesAStepInsideItDoesNotAndTheEndDeletes() {
        val next = endPhase(deployed)

        assertEquals(AutoSaveAction.SAVE, AutoSaveAction.of(deployed.state, next.state))
        assertEquals(AutoSaveAction.NOTHING, AutoSaveAction.of(next.state, next.state.copy(rng = next.state.rng)))
        val over = next.state.copy(result = GameResult.Drawn(next.state.turn, DrawReason.CAMPAIGN_OVER))
        assertEquals(AutoSaveAction.DELETE, AutoSaveAction.of(next.state, over))
    }

    @Test
    fun theEntryFollowsTheGamePhaseByPhase() =
        runBlocking<Unit> {
            val saver = GameSaver(saves, id, session, scope)
            saver.save(deployed.saved, deployed.state).await()
            var log = deployed
            repeat(3) {
                val next = endPhase(log)
                saver.onStep(log.state, next.state, next.saved)
                log = next
            }
            saver.save(log.saved, log.state).await()

            val summary = assertIs<SaveEntry.Loadable>(saves.list(library).single()).summary
            assertEquals(log.state.turn, summary.turn)
            val resumed = assertIs<LoadOutcome.Loaded>(saves.load(id, library)).game
            assertEquals(log.actions, resumed.log.actions)
            assertEquals(log.state, resumed.log.state)
            assertIs<SaveStatus.Saved>(saver.status.value)
        }

    @Test
    fun writesLandInTheOrderAsked() =
        runBlocking<Unit> {
            val saver = GameSaver(saves, id, session, scope)
            val later = endPhase(deployed)
            saver.save(deployed.saved, deployed.state)
            saver.save(later.saved, later.state)
            saver.save(deployed.saved, deployed.state)
            saver.save(later.saved, later.state).await()

            val resumed = assertIs<LoadOutcome.Loaded>(saves.load(id, library)).game
            assertEquals(later.actions, resumed.log.actions)
        }

    @Test
    fun theEndOfTheGameDeletesItsEntry() =
        runBlocking<Unit> {
            val saver = GameSaver(saves, id, session, scope)
            saver.save(deployed.saved, deployed.state).await()
            val over = deployed.state.copy(result = GameResult.Drawn(1, DrawReason.CAMPAIGN_OVER))

            saver.onStep(deployed.state, over, deployed.saved)
            saver.delete().await()

            assertTrue(saves.list(library).isEmpty())
        }

    @Test
    fun aFailedWriteShowsInTheStatusAndTheGameGoesOn() =
        runBlocking<Unit> {
            val full =
                object : SaveStorage by storage {
                    override fun write(
                        name: String,
                        text: String,
                    ): StorageResult<Unit> = StorageResult.Failed("quota exceeded")
                }
            val saver = GameSaver(SavedGames(full), id, session, scope)

            saver.save(deployed.saved, deployed.state).await()
            assertEquals(SaveStatus.Failed(SaveProblem.StorageFailed), saver.status.value)

            // The next save still runs: a failure does not stop the queue.
            saver.save(deployed.saved, deployed.state).await()
            assertEquals(SaveStatus.Failed(SaveProblem.StorageFailed), saver.status.value)
        }

    @Test
    fun aCancellationStopsTheQueueInsteadOfBecomingAFailure() =
        runBlocking<Unit> {
            val cancelled =
                object : SaveStorage by storage {
                    override fun write(
                        name: String,
                        text: String,
                    ): StorageResult<Unit> = throw CancellationException("saving stopped")
                }
            val saver = GameSaver(SavedGames(cancelled), id, session, scope)
            // The coroutine of the queue: the only child of the scope.
            val queue =
                scope.coroutineContext.job.children
                    .single()

            saver.save(deployed.saved, deployed.state).await()

            // Not a failed save: the queue let the cancellation through (checked first, as a queue that kept
            // going would never end) and stopped, so nothing is left to run a later save.
            assertEquals(SaveStatus.NotYet, saver.status.value)
            assertTrue(storage.names().let { it is StorageResult.Ok && it.value.isEmpty() })
            queue.join()
            val later = saver.save(deployed.saved, deployed.state)
            assertFalse(later.isCompleted)
        }

    @Test
    fun closingWritesWhatWasAskedAndTakesNothingMore() =
        runBlocking<Unit> {
            val closed = CountDownLatch(1)
            val held =
                object : SaveStorage by storage {
                    override fun write(
                        name: String,
                        text: String,
                    ): StorageResult<Unit> {
                        closed.await()
                        return storage.write(name, text)
                    }
                }
            val later = endPhase(deployed)
            val saver = GameSaver(SavedGames(held), id, session)

            // The first write is held, so the second one is still waiting its turn when the queue closes.
            saver.save(deployed.saved, deployed.state)
            val last = saver.save(later.saved, later.state)
            saver.close()
            closed.countDown()
            // Asked too late: it completes, so nobody waits for it for ever, and writes nothing.
            saver.save(deployed.saved, deployed.state).await()
            last.await()

            val resumed = assertIs<LoadOutcome.Loaded>(saves.load(id, library)).game
            assertEquals(later.actions, resumed.log.actions)
        }

    @Test
    fun aGameOpenedAgainWaitsForTheLastWriteOfItsOldScreen() =
        runBlocking<Unit> {
            val writing = AtomicInteger()
            val together = AtomicInteger()
            val slow =
                object : SaveStorage by storage {
                    override fun write(
                        name: String,
                        text: String,
                    ): StorageResult<Unit> {
                        together.accumulateAndGet(writing.incrementAndGet(), ::maxOf)
                        Thread.sleep(SLOW_WRITE_MILLIS)
                        return storage.write(name, text).also { writing.decrementAndGet() }
                    }
                }
            val later = endPhase(deployed)
            val newest = endPhase(later)
            // Each activity has its own repository over the same files.
            val old = GameSaver(SavedGames(slow), id, session)
            old.save(deployed.saved, deployed.state)
            old.save(later.saved, later.state)
            old.close()

            val reopened = withContext(SavesDispatcher) { saves.load(id, library) }
            val new = GameSaver(SavedGames(slow), id, session)
            new.save(newest.saved, newest.state).await()

            assertEquals(later.actions, assertIs<LoadOutcome.Loaded>(reopened).game.log.actions)
            assertEquals(newest.actions, assertIs<LoadOutcome.Loaded>(saves.load(id, library)).game.log.actions)
            assertEquals(1, together.get())
        }

    @Test
    fun aGameDeletedAfterLeavingItsScreenDoesNotComeBack() =
        runBlocking<Unit> {
            val old = GameSaver(saves, id, session)
            repeat(3) { old.save(deployed.saved, deployed.state) }
            old.close()

            withContext(SavesDispatcher) { saves.delete(id) }
            withContext(SavesDispatcher) {}

            assertTrue(saves.list(library).isEmpty())
        }

    @Test
    fun aBadIdFailsWithoutStoppingTheQueue() =
        runBlocking<Unit> {
            val saver = GameSaver(saves, "not an id", session, scope)

            saver.save(deployed.saved, deployed.state).await()

            assertEquals(SaveStatus.Failed(SaveProblem.StorageFailed), saver.status.value)
        }

    @Test
    fun aFullStorageSaysSo() =
        runBlocking<Unit> {
            val full =
                object : SaveStorage by storage {
                    override fun write(
                        name: String,
                        text: String,
                    ): StorageResult<Unit> = StorageResult.failed(java.io.IOException("No space left on device"))
                }
            val saver = GameSaver(SavedGames(full), id, session, scope)

            saver.save(deployed.saved, deployed.state).await()

            assertEquals(SaveStatus.Failed(SaveProblem.StorageFull), saver.status.value)
        }

    @Test
    fun anythingThrownWhileSavingLeavesTheQueueAlive() =
        runBlocking<Unit> {
            var calls = 0
            val flaky =
                object : SaveStorage by storage {
                    override fun write(
                        name: String,
                        text: String,
                    ): StorageResult<Unit> {
                        calls++
                        if (calls == 1) throw IllegalStateException("unexpected")
                        return storage.write(name, text)
                    }
                }
            val saver = GameSaver(SavedGames(flaky), id, session, scope)

            saver.save(deployed.saved, deployed.state).await()
            assertEquals(SaveStatus.Failed(SaveProblem.StorageFailed), saver.status.value)

            saver.save(deployed.saved, deployed.state).await()
            assertIs<SaveStatus.Saved>(saver.status.value)
        }

    @Test
    fun aFailureIsFullWhenThePlatformSaysThereIsNoRoom() {
        assertTrue(StorageResult.failed(java.io.IOException("No space left on device")).full)
        assertTrue(StorageResult.failed(java.io.IOException("There is not enough space on the disk")).full)
        assertTrue(StorageResult.failed(IllegalStateException("QuotaExceededError: the quota has been exceeded")).full)
        assertTrue(!StorageResult.failed(java.io.IOException("Permission denied")).full)
        assertTrue(!StorageResult.failed(IllegalStateException()).full)
    }

    @Test
    fun savedAgoUsesTheUnitShown() {
        val minute = 60_000L
        assertEquals(SavedAgo.JustNow, SavedAgo.of(now = 59_000, at = 0))
        assertEquals(SavedAgo.JustNow, SavedAgo.of(now = 0, at = 10 * minute))
        assertEquals(SavedAgo.Minutes(1), SavedAgo.of(now = minute, at = 0))
        assertEquals(SavedAgo.Minutes(59), SavedAgo.of(now = 60 * minute - 1, at = 0))
        assertEquals(SavedAgo.Hours(2), SavedAgo.of(now = 125 * minute, at = 0))
        assertEquals(SavedAgo.Days(3), SavedAgo.of(now = 3 * 24 * 60 * minute + 5, at = 0))
    }

    private companion object {
        const val SLOW_WRITE_MILLIS = 50L
    }
}

package com.jesuslcorominas.mesademando.online

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** What is done once when the app opens (docs/online.md, section 3). */
class OnlinePendingRoomsTest {
    private suspend fun Device.hasHalves() = store.read(me, "rooms") is StoredText.Found

    private fun Desk.openApp() = ana.app().also { it.startPendingRooms() }.also { settle() }

    @Test
    fun `without a half the network is not used`() =
        desk {
            openApp()
            assertEquals(0, ana.probe.listened + ana.probe.started.size)
        }

    @Test
    fun `with a half a room that is ready starts and is looked at only once`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()

            val app = openApp()
            app.startPendingRooms()
            settle()

            assertEquals(OnlineGameState.PLAYING, table.game.state)
            assertEquals(1, ana.probe.listened)
            assertEquals(0, ana.probe.listening)
            assertEquals(1, ana.probe.started.size)
            assertTrue(!ana.hasHalves())
        }

    @Test
    fun `a room that still waits is looked at once and left as it is`() =
        roomDesk {
            createRoom(ana.app())

            val app = openApp()
            joinElsewhere()
            app.startPendingRooms()
            settle()

            assertEquals(1, ana.probe.listened)
            assertEquals(0, ana.probe.listening)
            assertEquals(0, ana.probe.started.size)
            assertTrue(ana.hasHalves())
        }

    @Test
    fun `an expired room is not started`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            passRoom()
            openApp()
            assertEquals(0, ana.probe.started.size)
            assertTrue(ana.hasHalves())
        }

    @Test
    fun `the half of a room that is not there any more is removed`() =
        roomDesk {
            createRoom(ana.app())
            ana.client.repository.closeRoom(table.id)
            openApp()
            assertTrue(!ana.hasHalves())
        }

    @Test
    fun `the half of a game already started is removed without writing`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            ana.client.loseNextResponse()
            openApp()
            assertEquals(OnlineGameState.PLAYING, table.game.state)
            assertTrue(ana.hasHalves())

            openApp()
            assertEquals(1, ana.probe.started.size)
            assertTrue(!ana.hasHalves())
        }

    @Test
    fun `without connection it ends and removes nothing`() =
        roomDesk {
            createRoom(ana.app())
            joinElsewhere()
            ana.client.repository.find(table.game.code)
            look(ana.app().also { ana.probe.startErrors += OnlineError.NoConnection }).leave()
            ana.probe.listened = 0
            ana.client.connected = false

            openApp()
            assertEquals(1, ana.probe.listening)
            pass(15_000)

            assertEquals(0, ana.probe.listening)
            assertEquals(1, ana.probe.listened)
            assertTrue(ana.hasHalves())
            ana.client.connected = true
            settle()
            assertEquals(1, ana.probe.listened)
        }

    @Test
    fun `opening while the room is being created does not lose its half`() =
        roomDesk {
            // From another time: the same room is created again.
            ana.probe.createsLate = true
            ana.app().create(table.id, TestWorld.TWO, "Ana")
            ana.probe.createsLate = false
            val held = CompletableDeferred<Unit>()
            ana.probe.createHeld = held
            val app = ana.app()
            val creating = scope.async { app.create(table.id, TestWorld.TWO, "Ana") }
            settle()

            app.startPendingRooms()
            settle()
            assertTrue(ana.hasHalves())
            held.complete(Unit)
            settle()

            assertIs<OnlineResult.Success<OnlineGame>>(creating.await())
            assertTrue(ana.hasHalves())
            joinElsewhere()
            assertEquals(OnlineStatus.YourTurn, app.match(table.id).also { settle() }.status)
        }

    @Test
    fun `a room that gets in late can still start`() =
        roomDesk {
            val app = ana.app()
            ana.probe.createsLate = true
            val lost = app.create(table.id, TestWorld.TWO, "Ana")
            assertEquals(OnlineResult.Failure(OnlineError.NoConnection), lost)

            app.startPendingRooms()
            settle()
            val match = app.match(table.id)
            settle()
            assertEquals(OnlineStatus.RoomClosed, match.status)
            ana.probe.late()

            match.retry()
            joinElsewhere()
            assertEquals(OnlineStatus.YourTurn, match.status)
        }
}

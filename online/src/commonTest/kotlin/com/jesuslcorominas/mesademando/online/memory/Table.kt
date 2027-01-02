package com.jesuslcorominas.mesademando.online.memory

import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.game.Sha256
import com.jesuslcorominas.mesademando.online.AccountResult
import com.jesuslcorominas.mesademando.online.Next
import com.jesuslcorominas.mesademando.online.OnlineError
import com.jesuslcorominas.mesademando.online.OnlineGame
import com.jesuslcorominas.mesademando.online.OnlineGameId
import com.jesuslcorominas.mesademando.online.OnlineGameSetup
import com.jesuslcorominas.mesademando.online.OnlineResult
import com.jesuslcorominas.mesademando.online.Submission
import com.jesuslcorominas.mesademando.online.SubmissionKind
import com.jesuslcorominas.mesademando.online.TestWorld
import com.jesuslcorominas.mesademando.online.TestWorld.HALVES
import com.jesuslcorominas.mesademando.online.TestWorld.TWO
import kotlin.test.assertEquals
import kotlin.test.assertIs

const val MINUTE = 60_000L
const val DAY = 24 * 60 * MINUTE

val DONE = OnlineResult.Success(Unit)

fun refused(error: OnlineError) = OnlineResult.Failure(error)

/** A server with its clock, [now] unless another one is given, and the devices of the people of a test. */
class Table(
    clock: (() -> Long)? = null,
) {
    var now = TestWorld.START
    val server = InMemoryOnline(clock = clock ?: { now })
    val id = gameId(1)

    /** The game as the server has it. */
    val game: OnlineGame get() =
        server.data.value.games
            .getValue(id)

    suspend fun device(name: String): InMemoryClient =
        server.client().also { assertEquals(AccountResult.Done, it.account.playWithoutAccount(name)) }

    /** A room of [creator] with [guests] inside. */
    suspend fun room(
        creator: InMemoryClient,
        vararg guests: InMemoryClient,
        setup: OnlineGameSetup = TWO,
    ): OnlineGame {
        assertIs<OnlineResult.Success<OnlineGame>>(creator.repository.create(id, setup, "Ana", HASH))
        guests.forEachIndexed { i, guest -> assertEquals(DONE, guest.repository.join(id, "Guest", HALVES[i + 1])) }
        return game
    }

    /** A game just started. */
    suspend fun started(
        creator: InMemoryClient,
        vararg guests: InMemoryClient,
        setup: OnlineGameSetup = TWO,
    ): OnlineGame {
        room(creator, *guests, setup = setup)
        assertEquals(DONE, creator.repository.start(id, HALVES[0]))
        return game
    }

    /** Lets the deadline of the turn go by. */
    fun passDeadline() {
        now += game.setup.deadlineMinutes * MINUTE + 1
    }

    /** Checks that [operation] is refused with [error] and that the server stays as it was. */
    suspend fun assertRefused(
        error: OnlineError,
        operation: suspend () -> OnlineResult<*>,
    ) {
        val before = server.data.value
        assertEquals<OnlineResult<*>>(refused(error), operation())
        assertEquals(before, server.data.value)
    }

    companion object {
        val HASH = Sha256.hex(HALVES[0])

        fun gameId(n: Int) = OnlineGameId("game" + n.toString().padStart(16, '0'))
    }
}

val InMemoryClient.me: PlayerId get() = checkNotNull(account.player.value).id

/** A submission of this device. The server does not judge the text, so any does. */
fun InMemoryClient.submission(
    number: Int,
    next: Next,
    kind: SubmissionKind = SubmissionKind.PLAY,
    key: String = TestWorld.key(number),
    actions: String = "[{}]",
) = Submission(number, me, kind, actions, next, key)

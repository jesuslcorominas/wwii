package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.jvm.JvmInline

@JvmInline
value class OnlineGameId(
    val value: String,
)

@JvmInline
value class GameCode(
    val value: String,
)

enum class OnlineGameState { WAITING, READY, PLAYING, FINISHED, ABANDONED, VOIDED, INVALID }

enum class DiceModel { SEED, RIVAL_VALUES }

/** Mirrors `games/{id}`. Times are epoch milliseconds. */
data class OnlineGame(
    val id: OnlineGameId,
    val setup: OnlineGameSetup,
    val code: GameCode,
    val createdAt: Long,
    val seats: List<PlayerId>,
    val names: Map<PlayerId, String?>,
    val seedHash: String,
    val seeds: Map<PlayerId, String>,
    val state: OnlineGameState,
    val last: Int,
    val turn: PlayerId?,
    val turnStartedAt: Long?,
    val missed: Map<PlayerId, Int>,
    val left: PlayerId?,
    val closedBy: PlayerId?,
    val about: Int?,
    val updatedAt: Long,
    /** Read from the local cache: it may be out of date, so nothing is judged nor sent from it. */
    val fromCache: Boolean,
)

/** What is agreed on creation and never changes. */
data class OnlineGameSetup(
    val scenario: String,
    val ruleset: String,
    val players: Int,
    val sides: Map<Side, Int>,
    val firstSeat: Int,
    val deadlineMinutes: Int,
    val maxMissed: Int,
    val roomDays: Int,
    val compat: Int,
    val dice: DiceModel,
)

/** Most submissions of a game and most characters of the actions of each one (docs/online.md, section 2). */
internal const val MAX_SUBMISSIONS = 1000
internal const val MAX_ACTIONS_LENGTH = 50_000
internal const val MILLIS_PER_MINUTE = 60_000L
private const val MILLIS_PER_DAY = 24 * 60 * MILLIS_PER_MINUTE

internal val OnlineGameState.isOver: Boolean
    get() =
        when (this) {
            OnlineGameState.WAITING, OnlineGameState.READY, OnlineGameState.PLAYING -> false
            OnlineGameState.FINISHED, OnlineGameState.ABANDONED, OnlineGameState.VOIDED, OnlineGameState.INVALID -> true
        }

internal val OnlineGameState.isRoom: Boolean
    get() = this == OnlineGameState.WAITING || this == OnlineGameState.READY

/** When the room expires, in epoch milliseconds: from then on it cannot start. */
val OnlineGame.roomExpiresAt: Long
    get() = createdAt + setup.roomDays * MILLIS_PER_DAY

/** A limit is over once it is passed, not when it is reached. */
internal fun OnlineGame.isExpired(now: Long): Boolean = now > roomExpiresAt

/** Whether it is a room that only the half of the seed of [player] is missing from. */
internal fun OnlineGame.needsHalfOf(player: PlayerId): Boolean =
    state == OnlineGameState.READY && seats.first() == player

/** Whether the app of [player] may start it, if it has the half of the seed. */
internal fun OnlineGame.isStartableBy(
    player: PlayerId,
    appCompat: Int,
    now: Long,
): Boolean = needsHalfOf(player) && !fromCache && setup.compat == appCompat && !isExpired(now)

/** When the turn runs out, or null while that is not known. It is over once it is passed, not when it is reached. */
internal val OnlineGame.deadlineAt: Long?
    get() = turnStartedAt?.let { it + setup.deadlineMinutes * MILLIS_PER_MINUTE }

internal fun OnlineGame.isTurnOver(now: Long): Boolean = deadlineAt?.let { now > it } ?: false

/** The game once [submission] is in, written [at], or null if that is not known (docs/online.md, section 4). */
internal fun OnlineGame.after(
    submission: Submission,
    at: Long?,
): OnlineGame {
    val counted = copy(last = submission.number)
    if (submission.next == Next.Same) return counted
    val missed =
        when (submission.kind) {
            SubmissionKind.PLAY -> missed + (submission.author to 0)
            SubmissionKind.LOST_TURN -> turn?.let { missed + (it to missed.getValue(it) + 1) } ?: missed
        }
    return when (val next = submission.next) {
        is Next.Turn -> counted.copy(missed = missed, turn = next.player, turnStartedAt = at)
        else -> counted.copy(missed = missed, turn = null, state = OnlineGameState.FINISHED)
    }
}

package com.jesuslcorominas.mesademando.online.memory

import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.game.SeedMix
import com.jesuslcorominas.mesademando.core.game.Sha256
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.online.DiceModel
import com.jesuslcorominas.mesademando.online.GameCode
import com.jesuslcorominas.mesademando.online.Next
import com.jesuslcorominas.mesademando.online.OnlineError
import com.jesuslcorominas.mesademando.online.OnlineGame
import com.jesuslcorominas.mesademando.online.OnlineGameId
import com.jesuslcorominas.mesademando.online.OnlineGameSetup
import com.jesuslcorominas.mesademando.online.OnlineGameState
import com.jesuslcorominas.mesademando.online.Submission
import com.jesuslcorominas.mesademando.online.SubmissionKind

/** Everything the server keeps. */
internal data class ServerData(
    val games: Map<OnlineGameId, OnlineGame> = emptyMap(),
    val codes: Map<GameCode, OnlineGameId> = emptyMap(),
    val submissions: Map<OnlineGameId, List<Submission>> = emptyMap(),
    /** Name of each player with a profile. */
    val profiles: Map<PlayerId, String> = emptyMap(),
    /** Player of each Google account that has one. */
    val google: Map<String, PlayerId> = emptyMap(),
    /** Players created so far, to give each one an identifier. */
    val created: Int = 0,
)

/** What comes out of an operation. */
internal sealed interface Step {
    data class Write(
        val data: ServerData,
    ) : Step

    /** It was done before: success without writing. */
    data object AlreadyDone : Step

    data class Refused(
        val error: OnlineError,
    ) : Step
}

internal val OnlineGameState.isOver: Boolean
    get() =
        when (this) {
            OnlineGameState.WAITING, OnlineGameState.READY, OnlineGameState.PLAYING -> false
            OnlineGameState.FINISHED, OnlineGameState.ABANDONED, OnlineGameState.VOIDED, OnlineGameState.INVALID -> true
        }

internal val OnlineGameState.isRoom: Boolean
    get() = this == OnlineGameState.WAITING || this == OnlineGameState.READY

internal fun isName(name: String): Boolean = name.length in 1..MAX_NAME && name.none { it == '\n' || it == '\r' }

/** A limit is over once it is passed, not when it is reached. */
internal fun OnlineGame.isExpired(now: Long): Boolean = now > createdAt + setup.roomDays * MILLIS_PER_DAY

internal fun OnlineGame.isTurnOver(now: Long): Boolean =
    turnStartedAt != null && now > turnStartedAt + setup.deadlineMinutes * MILLIS_PER_MINUTE

/** Whoever plays it reads it; the rest, only while it waits for somebody. */
internal fun OnlineGame.isReadableBy(player: PlayerId): Boolean = player in seats || state == OnlineGameState.WAITING

/**
 * The operations of docs/online.md, sections 3 to 5, on [data], done by [me] at [now]: whether each is already
 * done, whether it is allowed and what it writes. Pure. [required] is `config/online`, null if it is missing.
 */
internal class GameRules(
    private val data: ServerData,
    private val me: PlayerId,
    private val now: Long,
    private val required: Int?,
) {
    fun create(
        id: OnlineGameId,
        setup: OnlineGameSetup,
        name: String,
        seedHash: String,
        newCode: () -> GameCode,
    ): Step {
        data.games[id]?.let { game ->
            return if (game.seats.first() == me && game.seedHash == seedHash) Step.AlreadyDone else rejected()
        }
        compatIssue(setup.compat)?.let { return Step.Refused(it) }
        if (!GAME_ID.matches(id.value) || !setup.isValid() || !isName(name) || !HASH.matches(seedHash)) {
            return rejected()
        }
        var code = newCode()
        while (code in data.codes) code = newCode()
        if (!CODE.matches(code.value)) return rejected()
        val game =
            OnlineGame(
                id = id,
                setup = setup,
                code = code,
                createdAt = now,
                seats = listOf(me),
                names = mapOf(me to name),
                seedHash = seedHash,
                seeds = emptyMap(),
                state = OnlineGameState.WAITING,
                last = 0,
                turn = null,
                turnStartedAt = null,
                missed = emptyMap(),
                left = null,
                closedBy = null,
                about = null,
                updatedAt = now,
                fromCache = false,
            )
        return Step.Write(data.copy(games = data.games + (id to game), codes = data.codes + (code to id)))
    }

    fun join(
        id: OnlineGameId,
        name: String,
        seedHalf: String,
    ): Step {
        val game = data.games[id] ?: return Step.Refused(OnlineError.RoomNotFound)
        roomIssue(game)?.let { return Step.Refused(it) }
        if (me in game.seats) return Step.AlreadyDone
        compatIssue(game.setup.compat)?.let { return Step.Refused(it) }
        if (!isName(name) || !SeedMix.isHalf(seedHalf)) return rejected()
        val seats = game.seats + me
        return write(
            game.copy(
                seats = seats,
                names = game.names + (me to name),
                seeds = game.seeds + (me to seedHalf),
                state = if (seats.size == game.setup.players) OnlineGameState.READY else OnlineGameState.WAITING,
            ),
        )
    }

    fun leave(id: OnlineGameId): Step {
        val game = data.games[id]
        // Not being able to read it, because another player took the seat, also says that this one is out.
        if (game == null || me !in game.seats) return Step.AlreadyDone
        if (!game.state.isRoom) return Step.Refused(OnlineError.OutOfDate)
        if (game.seats.first() == me) return rejected()
        return write(
            game.copy(
                seats = game.seats - me,
                names = game.names - me,
                seeds = game.seeds - me,
                state = OnlineGameState.WAITING,
            ),
        )
    }

    fun closeRoom(id: OnlineGameId): Step {
        val game = data.games[id] ?: return Step.AlreadyDone
        if (game.seats.first() != me) return rejected()
        if (!game.state.isRoom) return Step.Refused(OnlineError.OutOfDate)
        return Step.Write(data.copy(games = data.games - id, codes = data.codes - game.code))
    }

    fun start(
        id: OnlineGameId,
        seedHalf: String,
    ): Step {
        val game = data.games[id] ?: return Step.Refused(OnlineError.RoomNotFound)
        if (game.seats.first() != me) return rejected()
        if (me in game.seeds) return Step.AlreadyDone
        if (game.isExpired(now)) return Step.Refused(OnlineError.RoomExpired)
        if (game.state != OnlineGameState.READY) return Step.Refused(OnlineError.OutOfDate)
        compatIssue(game.setup.compat)?.let { return Step.Refused(it) }
        if (!SeedMix.isHalf(seedHalf) || Sha256.hex(seedHalf) != game.seedHash) return rejected()
        val started =
            game.copy(
                seeds = game.seeds + (me to seedHalf),
                state = OnlineGameState.PLAYING,
                turn = game.seats[game.setup.firstSeat],
                turnStartedAt = now,
                missed = game.seats.associateWith { 0 },
            )
        return write(started, data.copy(codes = data.codes - game.code))
    }

    fun submit(
        id: OnlineGameId,
        submission: Submission,
    ): Step {
        val game = data.games[id] ?: return Step.Refused(OnlineError.RoomNotFound)
        if (me !in game.seats || submission.author != me) return rejected()
        val sent = data.submissions[id].orEmpty()
        sent.firstOrNull { it.number == submission.number }?.let { existing ->
            if (existing.key == submission.key) return Step.AlreadyDone
            val claimed =
                submission.kind == SubmissionKind.PLAY &&
                    existing.kind == SubmissionKind.LOST_TURN &&
                    existing.author != me
            return Step.Refused(if (claimed) OnlineError.TurnClaimed else OnlineError.OutOfDate)
        }
        notPlaying(game)?.let { return Step.Refused(it) }
        if (submission.number != game.last + 1) return Step.Refused(OnlineError.OutOfDate)
        when (submission.kind) {
            SubmissionKind.PLAY -> if (game.turn != me) return Step.Refused(OnlineError.NotYourTurn)
            SubmissionKind.LOST_TURN -> {
                if (game.turn == me || submission.next == Next.Same) return rejected()
                if (!game.isTurnOver(now)) return Step.Refused(OnlineError.DeadlineNotOver)
            }
        }
        if (!submission.isValid(game)) return rejected()
        val written = data.copy(submissions = data.submissions + (id to sent + submission.copy(at = now)))
        return write(game.after(submission), written)
    }

    fun abandon(id: OnlineGameId): Step {
        val game = data.games[id] ?: return Step.Refused(OnlineError.RoomNotFound)
        if (me !in game.seats) return rejected()
        if (game.left == me) return Step.AlreadyDone
        notPlaying(game)?.let { return Step.Refused(it) }
        return write(game.copy(state = OnlineGameState.ABANDONED, left = me, closedBy = me))
    }

    fun dismiss(
        id: OnlineGameId,
        absent: PlayerId,
    ): Step {
        val game = data.games[id] ?: return Step.Refused(OnlineError.RoomNotFound)
        if (me !in game.seats || absent == me || absent !in game.seats) return rejected()
        if (game.left == absent) return Step.AlreadyDone
        notPlaying(game)?.let { return Step.Refused(it) }
        // The absent player closed a turn since the game was read.
        if (game.missed.getValue(absent) < game.setup.maxMissed) return Step.Refused(OnlineError.OutOfDate)
        return write(game.copy(state = OnlineGameState.ABANDONED, left = absent, closedBy = me))
    }

    fun voidOutdated(id: OnlineGameId): Step {
        val game = data.games[id] ?: return Step.Refused(OnlineError.RoomNotFound)
        if (me !in game.seats) return rejected()
        if (game.state == OnlineGameState.VOIDED) return Step.AlreadyDone
        notPlaying(game)?.let { return Step.Refused(it) }
        if (required == null || game.setup.compat >= required) return rejected()
        return write(game.copy(state = OnlineGameState.VOIDED, closedBy = me))
    }

    fun invalidate(
        id: OnlineGameId,
        submission: Int,
    ): Step {
        val game = data.games[id] ?: return Step.Refused(OnlineError.RoomNotFound)
        if (me !in game.seats) return rejected()
        return when (game.state) {
            OnlineGameState.INVALID -> Step.AlreadyDone
            OnlineGameState.VOIDED -> Step.Refused(OnlineError.GameClosed(game.state))
            OnlineGameState.WAITING, OnlineGameState.READY -> rejected()
            OnlineGameState.PLAYING, OnlineGameState.FINISHED, OnlineGameState.ABANDONED ->
                if (submission in 1..game.last) {
                    write(game.copy(state = OnlineGameState.INVALID, closedBy = me, about = submission))
                } else {
                    rejected()
                }
        }
    }

    fun forgetName(id: OnlineGameId): Step {
        val game = data.games[id] ?: return Step.Refused(OnlineError.RoomNotFound)
        if (me !in game.seats) return rejected()
        if (game.names[me] == null) return Step.AlreadyDone
        // The only one that leaves `updatedAt` alone: the list keeps its order.
        return Step.Write(data.copy(games = data.games + (id to game.copy(names = game.names + (me to null)))))
    }

    /** Why [me] cannot take a seat of [game], or null if they can or already have it. */
    fun roomIssue(game: OnlineGame): OnlineError? =
        when {
            game.seats.first() == me -> OnlineError.OwnRoom
            me in game.seats -> null
            game.state != OnlineGameState.WAITING -> OnlineError.RoomFull
            game.isExpired(now) -> OnlineError.RoomExpired
            else -> null
        }

    private fun compatIssue(compat: Int): OnlineError? =
        when {
            required == null -> OnlineError.Rejected
            compat < required -> OnlineError.UpdateRequired(required)
            else -> null
        }

    private fun notPlaying(game: OnlineGame): OnlineError? =
        when {
            game.state == OnlineGameState.PLAYING -> null
            game.state.isOver -> OnlineError.GameClosed(game.state)
            else -> OnlineError.Rejected
        }

    private fun OnlineGame.after(submission: Submission): OnlineGame {
        val counted = copy(last = submission.number)
        if (submission.next == Next.Same) return counted
        val missed =
            when (submission.kind) {
                SubmissionKind.PLAY -> missed + (me to 0)
                SubmissionKind.LOST_TURN -> turn?.let { missed + (it to missed.getValue(it) + 1) } ?: missed
            }
        return when (val next = submission.next) {
            is Next.Turn -> counted.copy(missed = missed, turn = next.player, turnStartedAt = now)
            else -> counted.copy(missed = missed, turn = null, state = OnlineGameState.FINISHED)
        }
    }

    private fun Submission.isValid(game: OnlineGame): Boolean {
        val next = next
        return number <= MAX_SUBMISSIONS &&
            actions.length in ACTIONS_LENGTH &&
            HEX_32.matches(key) &&
            (next !is Next.Turn || next.player in game.seats)
    }

    private fun OnlineGameSetup.isValid(): Boolean =
        DATA_ID.matches(scenario) &&
            DATA_ID.matches(ruleset) &&
            sides.size >= 2 &&
            Side.NEUTRAL !in sides &&
            players >= 2 &&
            sides.values.toSet() == (0 until players).toSet() &&
            firstSeat in 0 until players &&
            deadlineMinutes in DEADLINES &&
            maxMissed in 1..9 &&
            roomDays in 1..30 &&
            compat >= 1 &&
            dice == DiceModel.SEED

    private fun write(
        game: OnlineGame,
        data: ServerData = this.data,
    ): Step = Step.Write(data.copy(games = data.games + (game.id to game.copy(updatedAt = now))))

    private fun rejected() = Step.Refused(OnlineError.Rejected)
}

private const val MAX_NAME = 20
private const val MAX_SUBMISSIONS = 1000
private const val MILLIS_PER_MINUTE = 60_000L
private const val MILLIS_PER_DAY = 24 * 60 * MILLIS_PER_MINUTE
private val ACTIONS_LENGTH = 3..50_000
private val DEADLINES = setOf(1440, 2880)
private val GAME_ID = Regex("[A-Za-z0-9]{20}")
private val CODE = Regex("[A-HJ-NP-Z2-9]{8}")
private val DATA_ID = Regex("[a-z0-9_-]{1,40}")
private val HASH = Regex("[0-9a-f]{64}")
private val HEX_32 = Regex("[0-9a-f]{32}")

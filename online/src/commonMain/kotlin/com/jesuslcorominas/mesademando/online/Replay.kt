package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.game.SeedMix
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.game.json.InvalidGameDocumentException
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.coroutines.cancellation.CancellationException

/** The first thing wrong in a submission, in the order it is checked (docs/online.md, section 7). */
enum class SubmissionIssue {
    /** The text is not a list of at least one action. */
    UNREADABLE,

    /** An action is of another side than the active one. */
    WRONG_SIDE,

    /** Played by who does not have that side, or claimed by who has it. */
    WRONG_AUTHOR,

    /** A lost turn inside a play, or a claim that is not a single lost turn. */
    WRONG_KIND,

    /** The engine does not accept an action. */
    REJECTED,

    /** An action that is not the last one throws dice. */
    EARLY_DICE,

    /** What it declares to come next is not what comes. */
    WRONG_NEXT,
}

/** What comes out of repeating a game with the engine. */
sealed interface GameReplay {
    /** Every submission is legal and the game stands at [state]. */
    data class Legal(
        val state: GameState,
    ) : GameReplay

    /** Submission [number], of [author], is the first illegal one; [state] is the one before it. */
    data class Illegal(
        val number: Int,
        val author: PlayerId,
        val issue: SubmissionIssue,
        /** For logs and tests, not for the screen. */
        val detail: String,
        val state: GameState,
    ) : GameReplay
}

/** The player who has [side], or null while nobody does. */
fun OnlineGame.playerOf(side: Side): PlayerId? = setup.sides[side]?.let(seats::getOrNull)

/**
 * Whether what was agreed is what [engine] plays: the sides are exactly those of the scenario, every seat has at
 * least one, and the seat that starts has the first side of the sequence. Checked before joining, and before
 * judging a game.
 */
fun OnlineGameSetup.fits(engine: GameEngine): Boolean {
    val first =
        engine.context.turnSequence
            .first()
            .position.side
    return sides.keys == engine.context.playingSides.toSet() &&
        sides.values.toSet() == (0 until players).toSet() &&
        sides[first] == firstSeat
}

/**
 * The state [game] starts from, with the seed made of the halves of every seat, or null if it cannot be known:
 * a half is missing, or the game is not one [engine] plays.
 */
fun initialState(
    game: OnlineGame,
    engine: GameEngine,
): GameState? {
    if (game.setup.dice != DiceModel.SEED || !game.setup.fits(engine)) return null
    if (game.seats.distinct().size != game.setup.players) return null
    val halves = game.seats.map { game.seeds[it]?.takeIf(SeedMix::isHalf) ?: return null }
    return engine.start(SeedMix.seedOf(halves))
}

/**
 * Repeats [submissions] of [game], in the order given, from [from]. Pure, and it never throws: the rival writes
 * the submissions, so one that makes the engine fail is as illegal as one it rejects.
 */
fun replay(
    game: OnlineGame,
    submissions: List<Submission>,
    engine: GameEngine,
    from: GameState,
): GameReplay {
    var state = from
    for (submission in submissions) {
        when (val judged = judge(game, submission, engine, state)) {
            is GameReplay.Legal -> state = judged.state
            is GameReplay.Illegal -> return judged
        }
    }
    return GameReplay.Legal(state)
}

/**
 * What a submission that takes the game from [before] to [after] has to declare. It compares the two ends, so one
 * that closes a turn and goes on in the next one of the same side declares one new turn.
 */
fun nextAfter(
    game: OnlineGame,
    before: GameState,
    after: GameState,
): Next =
    when {
        after.isOver -> Next.Over
        after.turn == before.turn && after.activeSide == before.activeSide -> Next.Same
        else -> Next.Turn(checkNotNull(game.playerOf(after.activeSide)) { "Nobody plays ${after.activeSide}" })
    }

private fun judge(
    game: OnlineGame,
    submission: Submission,
    engine: GameEngine,
    state: GameState,
): GameReplay {
    fun illegal(
        issue: SubmissionIssue,
        detail: String,
    ) = GameReplay.Illegal(submission.number, submission.author, issue, detail, state)

    val actions =
        try {
            GameJson.decodeActions(submission.actions)
        } catch (e: InvalidGameDocumentException) {
            return illegal(SubmissionIssue.UNREADABLE, e.message.orEmpty())
        }
    if (actions.isEmpty()) return illegal(SubmissionIssue.UNREADABLE, "no actions")
    val other = actions.firstOrNull { it.side != state.activeSide }
    if (other != null) return illegal(SubmissionIssue.WRONG_SIDE, "${other.side} acts, ${state.activeSide} is active")

    val owns = submission.author == game.playerOf(state.activeSide)
    val claim = submission.kind == SubmissionKind.LOST_TURN
    if (owns == claim) return illegal(SubmissionIssue.WRONG_AUTHOR, "${submission.kind} on ${state.activeSide}")
    val lost = actions.count { it is GameAction.LoseTurn }
    if (if (claim) actions.size != 1 || lost != 1 else lost != 0) {
        return illegal(SubmissionIssue.WRONG_KIND, "$lost lost turns in ${actions.size} actions of ${submission.kind}")
    }

    var current = state
    actions.forEachIndexed { index, action ->
        val result =
            try {
                engine.apply(current, action)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return illegal(SubmissionIssue.REJECTED, "action $index: the engine failed with $e")
            }
        when (result) {
            is ActionResult.Rejected ->
                return illegal(SubmissionIssue.REJECTED, "action $index: ${result.reason.message}")
            is ActionResult.Applied -> {
                // The generator, not the event: whatever uses it lets its owner know what comes.
                if (index < actions.lastIndex && result.state.rng != current.rng) {
                    return illegal(SubmissionIssue.EARLY_DICE, "action $index of ${actions.size}")
                }
                current = result.state
            }
        }
    }

    val next = nextAfter(game, state, current)
    if (submission.next != next) return illegal(SubmissionIssue.WRONG_NEXT, "${submission.next} instead of $next")
    return GameReplay.Legal(current)
}

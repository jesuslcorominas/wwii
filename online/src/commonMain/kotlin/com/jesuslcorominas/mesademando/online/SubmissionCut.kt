package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.game.Rejection
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import kotlin.coroutines.cancellation.CancellationException

/** Actions that go in one submission, what it declares to come next and the state it leaves. */
internal data class Piece(
    val actions: List<GameAction>,
    val next: Next,
    val after: GameState,
)

/** What comes out of [cutSubmissions]. */
internal sealed interface Cut {
    /** [pieces] are to be sent, in order; [draft] can still be undone. [state] is the one after everything. */
    data class Pieces(
        val pieces: List<Piece>,
        val draft: List<GameAction>,
        val state: GameState,
    ) : Cut

    /** The action [index] cannot be played. [reason] is null if it is not the engine who refuses it. */
    data class Illegal(
        val index: Int,
        val reason: Rejection?,
    ) : Cut
}

/**
 * Splits what [me] has played since [from] in submissions (docs/online.md, section 4). One ends after each action
 * that uses the generator, after each one that changes the side or the turn, and after the last phase closed. If
 * the text of one is longer than [maxLength], it goes in several.
 */
internal fun cutSubmissions(
    game: OnlineGame,
    me: PlayerId,
    engine: GameEngine,
    from: GameState,
    actions: List<GameAction>,
    maxLength: Int = MAX_ACTIONS_LENGTH,
): Cut {
    val pieces = mutableListOf<Piece>()
    // The state before each action since the last cut, and the current one at the end.
    var states = mutableListOf(from)
    var start = 0

    fun cutAfter(last: Int) {
        pieces += split(game, actions.subList(start, last + 1), states, maxLength)
        states = states.drop(last + 1 - start).toMutableList()
        start = last + 1
    }

    actions.forEachIndexed { index, action ->
        val before = states.last()
        if (game.playerOf(before.activeSide) != me || action is GameAction.LoseTurn) return Cut.Illegal(index, null)
        val result =
            try {
                engine.apply(before, action)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return Cut.Illegal(index, null)
            }
        val after =
            when (result) {
                is ActionResult.Rejected -> return Cut.Illegal(index, result.reason)
                is ActionResult.Applied -> result.state
            }
        states += after
        if (after.rng != before.rng || nextAfter(game, before, after) != Next.Same) cutAfter(index)
    }
    val closed = actions.indexOfLast { it is GameAction.EndPhase }
    if (closed >= start) cutAfter(closed)
    return Cut.Pieces(pieces, actions.subList(start, actions.size).toList(), states.last())
}

/** [actions] in as few pieces as their length allows; [states] has the one before each action and the last one. */
private fun split(
    game: OnlineGame,
    actions: List<GameAction>,
    states: List<GameState>,
    maxLength: Int,
): List<Piece> {
    val pieces = mutableListOf<Piece>()
    var start = 0

    fun add(end: Int) {
        pieces += Piece(actions.subList(start, end).toList(), nextAfter(game, states[start], states[end]), states[end])
        start = end
    }

    var length = BRACKETS
    actions.forEachIndexed { index, action ->
        val own = GameJson.encodeActions(listOf(action)).length - BRACKETS
        val separator = if (index > start) 1 else 0
        if (index > start && length + separator + own > maxLength) {
            add(index)
            length = BRACKETS + own
        } else {
            length += separator + own
        }
    }
    add(actions.size)
    return pieces
}

/** Characters of an empty list. */
private const val BRACKETS = 2

package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.game.json.GameJson

/** A game repeated as its submissions arrive, each one on the state the one before left. */
internal class JudgedGame(
    private val game: OnlineGame,
    val engine: GameEngine,
    val initial: GameState,
) {
    /** The legal ones, in order. */
    var submissions = emptyList<Submission>()
        private set
    var actions = emptyList<GameAction>()
        private set
    var state = initial
        private set

    /** The first one that is not legal; nothing is taken after it. */
    var illegal: GameReplay.Illegal? = null
        private set

    val known: Int get() = submissions.size

    fun add(new: List<Submission>) {
        for (submission in new) {
            when (val judged = replay(game, listOf(submission), engine, state)) {
                is GameReplay.Illegal -> {
                    illegal = judged
                    return
                }
                is GameReplay.Legal -> {
                    submissions += submission
                    actions += GameJson.decodeActions(submission.actions)
                    state = judged.state
                }
            }
        }
    }

    /** Forgets everything, to repeat the game from the start. */
    fun restart() {
        submissions = emptyList()
        actions = emptyList()
        state = initial
        illegal = null
    }

    /** The last turn that ended, if it was lost. */
    fun lostTurn(): OnlineNotice.LostTurn? {
        val closing = submissions.lastOrNull { it.next != Next.Same } ?: return null
        if (closing.kind != SubmissionKind.LOST_TURN) return null
        return ownerOf(closing)?.let { OnlineNotice.LostTurn(it, closing.number, closing.at) }
    }

    /** Whether a turn of [player] was claimed after the submission [number]. */
    fun claimedAfter(
        number: Int,
        player: PlayerId,
    ): Boolean = submissions.any { it.number > number && it.kind == SubmissionKind.LOST_TURN && ownerOf(it) == player }

    /** Who had the turn of a submission: the one of the side that acts, not always its author. */
    private fun ownerOf(submission: Submission): PlayerId? =
        game.playerOf(GameJson.decodeActions(submission.actions).first().side)
}

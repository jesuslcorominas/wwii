package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.game.PhaseId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side

/**
 * The turn of the others played again on the map: the game as it was before it ([start]), the log after each of
 * its actions ([steps]) and, for each one, the lines of the history it told ([lines]), the same as the history and
 * the card of the turn of the others count. It is worked out from the actions of the game, never from who played
 * them: the AI, another person on this device or a player online give the same replay.
 *
 * It is a copy: nothing of it reaches the game, which stays as it is.
 */
data class TurnReplay(
    val start: PlayLog,
    val steps: List<PlayLog>,
    /** One list per step: what its action told. The first also holds what came just before the turn. */
    val lines: List<List<HistoryLine>>,
) {
    /** The side that played step [index]. */
    fun sideOf(index: Int): Side = steps[index].actions.last().side

    /** The phase step [index] was played in. */
    fun phaseOf(index: Int): PhaseId = (if (index == 0) start else steps[index - 1]).state.phase

    /** Where the map goes for step [index]: where its first line happened, if it says. */
    fun focusOf(index: Int): HexCoord? {
        val action = steps[index].actions.last()
        return lines[index].firstNotNullOfOrNull { HistoryMarks.focus(it, action) }
    }

    companion object {
        /**
         * The replay of [turn] in [log], seen by the sides of [local] (the ones [turn] was worked out for), with the
         * [history] of the same log. The game before the turn is played again from its start and then each of its
         * actions, once and in order: this takes as long as the game is, so call it off the main thread. Null when
         * the actions no longer make that turn (the log is not the one of [turn]).
         */
        fun of(
            log: PlayLog,
            history: List<HistoryTurn>,
            turn: OtherTurn,
            local: Set<Side>,
        ): TurnReplay? {
            val range = turn.range
            if (range.isEmpty() || range.last >= log.actions.size) return null
            val start = PlayLog.of(log.context, log.initial, log.actions.take(range.first))
            val steps = ArrayList<PlayLog>(range.count())
            var current = start
            for (index in range) {
                current = (current.apply(log.actions[index]) as? PlayLog.Step.Applied)?.log ?: return null
                steps += current
            }
            // As the card of the turn of the others: what the others told from the last action of a local side on.
            val from = (range.first - 1).coerceAtLeast(0)
            val told =
                history
                    .flatMap { it.blocks }
                    .filter { it.side !in local }
                    .flatMap { it.lines }
                    .filter { it.action in from..range.last }
            val lines = range.map { index -> told.filter { it.action == index } }.toMutableList()
            lines[0] = told.filter { it.action < range.first } + lines[0]
            return TurnReplay(start, steps, lines)
        }
    }
}

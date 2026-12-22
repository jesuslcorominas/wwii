package com.jesuslcorominas.mesademando.ui.game.ai

import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.PhaseId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.game.hud.EventLog
import com.jesuslcorominas.mesademando.ui.game.hud.LogEntry

/** A line of the plays of the AI in its turn, in the phase it was played in. */
sealed interface AiPlay {
    val phase: PhaseId

    /** [counters] counters placed on the map. */
    data class Placed(
        override val phase: PhaseId,
        val counters: Int,
    ) : AiPlay

    /** [counters] different counters moved (by land, sea or air, getting on or off a carrier). */
    data class Moved(
        override val phase: PhaseId,
        val counters: Int,
    ) : AiPlay

    /** Something the game log tells: a combat, a city taken, a counter lost… */
    data class Told(
        override val phase: PhaseId,
        val entry: LogEntry,
    ) : AiPlay
}

/** The plays of the AI in a turn, for the «AI turn» layer: what it did, phase by phase. */
object AiTurnSummary {
    /**
     * The plays of [side] in [log] for the phases of [marks] that are its, oldest first: in each phase, the
     * counters placed, the counters moved and the lines of the game log, in that order.
     */
    fun of(
        log: PlayLog,
        marks: List<AiPhaseMark>,
        side: Side,
    ): List<AiPlay> =
        marks.withIndex().filter { it.value.side == side }.flatMap { (index, mark) ->
            val end = (marks.getOrNull(index + 1)?.from ?: log.actions.size).coerceAtMost(log.actions.size)
            if (mark.from >= end) return@flatMap emptyList()
            val range = mark.from until end
            val actions = log.actions.subList(mark.from, end)
            val placed = actions.count { it is GameAction.PlaceCounter }
            val moved =
                actions
                    .mapNotNull {
                        when (it) {
                            is GameAction.MoveCounter -> it.counter
                            is GameAction.Embark -> it.counter
                            is GameAction.Disembark -> it.counter
                            else -> null
                        }
                    }.distinct()
                    .size
            buildList {
                if (placed > 0) add(AiPlay.Placed(mark.phase, placed))
                if (moved > 0) add(AiPlay.Moved(mark.phase, moved))
                EventLog.entries(log, range).forEach { add(AiPlay.Told(mark.phase, it)) }
            }
        }
}

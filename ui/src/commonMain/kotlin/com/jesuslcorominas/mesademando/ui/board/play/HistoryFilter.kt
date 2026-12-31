package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.nation.Side

/** What a history may be narrowed to: every line, or the lines of one sort. */
enum class HistoryTopic(
    val kinds: Set<HistoryKind>,
) {
    ALL(HistoryKind.entries.toSet()),

    /** The counters that moved, landed or were placed. */
    MOVES(setOf(HistoryKind.MOVE, HistoryKind.PLACE)),
    COMBATS(setOf(HistoryKind.COMBAT)),

    /** The places that changed hands and the nations that entered the war. */
    OWNERS(setOf(HistoryKind.OWNER, HistoryKind.WAR)),
}

/**
 * The lines of a history shown: those of the blocks played by [side] (every side when null) whose sort is one of
 * [topic]. A block or a turn left with no line goes away, so what is shown has always something to tell.
 */
data class HistoryFilter(
    val side: Side? = null,
    val topic: HistoryTopic = HistoryTopic.ALL,
) {
    fun of(turns: List<HistoryTurn>): List<HistoryTurn> =
        turns.mapNotNull { turn ->
            val blocks =
                turn.blocks.mapNotNull { block ->
                    if (side != null && block.side != side) return@mapNotNull null
                    val lines = block.lines.filter { it.kind in topic.kinds }
                    if (lines.isEmpty()) null else block.copy(lines = lines)
                }
            if (blocks.isEmpty()) null else turn.copy(blocks = blocks)
        }
}

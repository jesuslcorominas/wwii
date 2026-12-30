package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** [HistoryFilter] narrows a history to a side or a sort of line, and drops what is left empty. */
class HistoryFilterTest {
    private val history by lazy { GameHistory.of(AiGames.played(TURNS)) }

    private fun lines(turns: List<HistoryTurn>) = turns.flatMap { turn -> turn.blocks.flatMap { it.lines } }

    @Test
    fun `with no filter every line stays`() {
        assertEquals(history, HistoryFilter().of(history))
    }

    @Test
    fun `a side leaves only the blocks it played`() {
        val sides = history.flatMap { turn -> turn.blocks.map { it.side } }.toSet()
        assertTrue(sides.size > 1, "more than one side played")
        for (side in sides) {
            val shown = HistoryFilter(side = side).of(history)
            assertTrue(shown.all { turn -> turn.blocks.all { it.side == side } }, "$side")
            assertEquals(
                lines(history.map { turn -> turn.copy(blocks = turn.blocks.filter { it.side == side }) }),
                lines(shown),
                "$side",
            )
        }
    }

    @Test
    fun `a topic leaves only its lines and no empty block or turn`() {
        for (topic in HistoryTopic.entries) {
            val shown = HistoryFilter(topic = topic).of(history)
            assertEquals(lines(history).filter { it.kind in topic.kinds }, lines(shown), "$topic")
            assertTrue(shown.all { turn -> turn.blocks.isNotEmpty() && turn.blocks.all { it.lines.isNotEmpty() } })
        }
    }

    @Test
    fun `the topics but all split the sorts of line between them`() {
        val split = HistoryTopic.entries.filter { it != HistoryTopic.ALL }.map { it.kinds }
        assertEquals(HistoryKind.entries.size, split.sumOf { it.size })
        assertEquals(HistoryKind.entries.toSet(), split.flatten().toSet())
    }

    @Test
    fun `a side that never plays leaves nothing`() {
        assertEquals(emptyList(), HistoryFilter(side = Side.NEUTRAL).of(history))
    }

    private companion object {
        const val TURNS = 3
    }
}

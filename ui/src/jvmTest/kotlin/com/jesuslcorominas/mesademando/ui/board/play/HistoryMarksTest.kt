package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.ReplayResult
import com.jesuslcorominas.mesademando.ui.board.BoardHighlights
import com.jesuslcorominas.mesademando.ui.game.hud.LogEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The marks of a line of the history, worked out from the state just before its action. */
class HistoryMarksTest {
    private val log by lazy { AiGames.played(TURNS) }
    private val lines by lazy { GameHistory.of(log).flatMap { turn -> turn.blocks.flatMap { it.lines } } }

    @Test
    fun `a move marks where it left and ended and the path between, and centres where it ended`() {
        val line = lines.filterIsInstance<HistoryLine.Moved>().first { it.path.size > 1 }
        val mark = HistoryMarks.of(log, line)
        assertEquals(setOf(line.from, line.to), mark.highlights.selected)
        assertEquals(line.path.toSet() - line.from - line.to, mark.highlights.reach)
        assertEquals(line.to, mark.focus)
    }

    @Test
    fun `the origin of a move comes from the state before it, not from the end of the game`() {
        val line = lines.filterIsInstance<HistoryLine.Moved>().first()
        val before =
            (GameEngine(log.context).replay(log.initial, log.actions.take(line.action)) as ReplayResult.Completed).state
        assertEquals(CounterLocation.OnMap(line.from), before.locationOf(line.counter))
        assertTrue(line.from in HistoryMarks.of(log, line).highlights.selected)
    }

    @Test
    fun `a combat marks the hexes attacked and centres on the first`() {
        val line = lines.filterIsInstance<HistoryLine.Combat>().first()
        val mark = HistoryMarks.of(log, line)
        assertEquals(line.targets.toSet(), mark.highlights.attacked.keys)
        assertEquals(line.targets.first(), mark.focus)
    }

    @Test
    fun `a city taken marks its hex`() {
        val line = lines.filterIsInstance<HistoryLine.Told>().first { it.entry is LogEntry.CityTaken }
        val hex = assertNotNull(log.context.map.cityHex((line.entry as LogEntry.CityTaken).city))
        assertEquals(HistoryMark(BoardHighlights(selected = setOf(hex)), hex), HistoryMarks.of(log, line))
    }

    @Test
    fun `a placement marks its hex`() {
        val line = lines.filterIsInstance<HistoryLine.Placed>().first()
        val mark = HistoryMarks.of(log, line)
        assertEquals(setOf(line.hex), mark.highlights.deployment)
        assertEquals(line.hex, mark.focus)
    }

    private companion object {
        const val TURNS = 18
    }
}

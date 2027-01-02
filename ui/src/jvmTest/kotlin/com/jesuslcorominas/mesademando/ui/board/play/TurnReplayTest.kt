package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.ai.AiProfiles
import com.jesuslcorominas.mesademando.core.ai.AiTurn
import com.jesuslcorominas.mesademando.core.ai.HeuristicAi
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The turn of the others played again: its actions, once and in order, with the lines the history tells. */
class TurnReplayTest {
    private val start = RealGames.atMovement(RealGames.CLASSIC)
    private val context = start.first
    private val initial = start.second
    private val other = initial.activeSide

    /** The sides played on the device: all but the one that plays first. */
    private val local: Set<Side> = Side.entries.toSet() - other - Side.NEUTRAL

    /** A game where the other side has played its turn from the movement phase on, and the device has not yet. */
    private val log: PlayLog by lazy {
        val actions = AiTurn.playTurn(HeuristicAi(AiProfiles.NORMAL), context, initial).actions
        PlayLog.of(context, initial, actions)
    }

    private val history by lazy { GameHistory.of(log) }

    private fun turn(sides: Set<Side> = local): OtherTurn = assertNotNull(OtherTurn.of(log, history, sides))

    @Test
    fun `the replay plays every action of the turn once and ends where the game is`() {
        val turn = turn()
        val replay = assertNotNull(TurnReplay.of(log, history, turn, local))
        assertEquals(turn.range.count(), replay.steps.size)
        assertEquals(log.actions.take(turn.range.first), replay.start.actions)
        assertEquals(log.actions.slice(turn.range), replay.steps.map { it.actions.last() })
        assertEquals(turn.range.last, log.actions.lastIndex)
        assertEquals(log.state, replay.steps.last().state)
        for (index in replay.steps.indices) assertEquals(other, replay.sideOf(index))
        assertTrue(replay.steps.any { it.actions.last() is GameAction.MoveCounter })
    }

    @Test
    fun `its lines are the ones of the turn of the others, in order, and tell the same as the card`() {
        val turn = turn()
        val replay = assertNotNull(TurnReplay.of(log, history, turn, local))
        val told = history.flatMap { it.blocks }.filter { it.side !in local }.flatMap { it.lines }
        assertEquals(told.filter { it.action in turn.range }, replay.lines.flatten().filter { it.action in turn.range })
        // Counted as the card counts them.
        assertEquals(turn.sides, listOf(OtherTurn.tally(other, replay.lines.flatten())))
        assertEquals(turn.changes, replay.lines.flatten().filterIsInstance<HistoryLine.Told>())
        // Each line goes with the action that told it.
        for ((index, lines) in replay.lines.withIndex()) {
            val action = turn.range.first + index
            assertTrue(lines.all { it.action == action || (index == 0 && it.action < action) }, "step $index")
        }
        // A move takes the map where the counter ended.
        val moved = replay.lines.indexOfFirst { lines -> lines.any { it is HistoryLine.Moved } }
        assertEquals(
            (replay.lines[moved].first { it is HistoryLine.Moved } as HistoryLine.Moved).to,
            replay.focusOf(moved),
        )
    }

    @Test
    fun `the game is not touched`() {
        val actions = log.actions.toList()
        val state = log.state
        assertNotNull(TurnReplay.of(log, history, turn(), local))
        assertEquals(actions, log.actions)
        assertEquals(state, log.state)
    }

    @Test
    fun `it is the same whoever played the turn and whichever of the sides of the device looks`() {
        // The other side may be the AI, a person on the device or a player online: the replay only has the actions.
        val one = setOf(local.first())
        val seen = assertNotNull(TurnReplay.of(log, history, turn(one), one))
        val all = assertNotNull(TurnReplay.of(log, history, turn(), local))
        assertEquals(all.steps.map { it.state }, seen.steps.map { it.state })
        assertEquals(all.steps.map { it.actions }, seen.steps.map { it.actions })
    }

    @Test
    fun `a turn the log no longer holds gives no replay`() {
        val turn = turn()
        val shorter = PlayLog.of(context, initial, log.actions.take(turn.range.first))
        assertNull(TurnReplay.of(shorter, GameHistory.of(shorter), turn, local))
    }
}

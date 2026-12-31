package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.ReplayResult
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.ui.board.BoardHighlights
import com.jesuslcorominas.mesademando.ui.game.ai.AiPacing
import com.jesuslcorominas.mesademando.ui.game.hud.LogEntry

/** What a line of the history shows on the map: its [highlights] and the hex to centre the map on, if any. */
data class HistoryMark(
    val highlights: BoardHighlights,
    val focus: HexCoord?,
)

/**
 * The marks of a line of the history: the same as the AI's turn draws for the action that told it (where a
 * counter left and ended and the path between, the hexes attacked, the hex of a placement), worked out from the
 * state just before that action. A change of owner marks its city or its territory; one with no place marks the
 * action that brought it.
 */
object HistoryMarks {
    /**
     * The mark of [line] in [log]. The state before its action is played again from the start of the game, so
     * this takes as long as the game is: call it off the main thread.
     */
    fun of(
        log: PlayLog,
        line: HistoryLine,
    ): HistoryMark {
        place(log.context, line)?.let { return HistoryMark(BoardHighlights(selected = setOf(it)), it) }
        val action = log.actions.getOrNull(line.action) ?: return HistoryMark(BoardHighlights.NONE, null)
        val before =
            when (val replay = GameEngine(log.context).replay(log.initial, log.actions.take(line.action))) {
                is ReplayResult.Completed -> replay.state
                is ReplayResult.Failed -> return HistoryMark(BoardHighlights.NONE, null)
            }
        return HistoryMark(AiPacing.highlights(log.context, before, action), focus(line, action))
    }

    /** The place a change of owner happened in, when it says one. */
    private fun place(
        context: GameContext,
        line: HistoryLine,
    ): HexCoord? {
        val entry = (line as? HistoryLine.Told)?.entry ?: return null
        return when (entry) {
            is LogEntry.CityTaken -> context.map.cityHex(entry.city)
            is LogEntry.TerritoryConquered -> context.firstHexOf(entry.territory)
            is LogEntry.Surrendered -> context.firstHexOf(entry.territory)
            is LogEntry.TerritoryLiberated -> context.firstHexOf(entry.territory)
            else -> null
        }
    }

    private fun GameContext.firstHexOf(territory: TerritoryId): HexCoord? =
        map.hexes.firstOrNull { it.territory == territory }?.coord

    /** Where the map goes for [line], told by [action]: where the counter ended, or the first hex attacked. */
    internal fun focus(
        line: HistoryLine,
        action: GameAction,
    ): HexCoord? =
        when (line) {
            is HistoryLine.Moved -> line.to
            is HistoryLine.Embarked -> line.path.lastOrNull() ?: line.from
            is HistoryLine.Disembarked -> line.hex
            is HistoryLine.Advanced -> line.to
            is HistoryLine.Combat -> line.targets.firstOrNull()
            is HistoryLine.Placed -> line.hex
            is HistoryLine.ReinforcementsLost, is HistoryLine.Told ->
                when (action) {
                    is GameAction.MoveCounter -> action.path.lastOrNull()
                    is GameAction.DeclareCombat -> action.targets.firstOrNull()
                    else -> null
                }
        }
}

package com.jesuslcorominas.mesademando.ui.game.ai

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.combat.CombatEvent
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.board.BoardHighlights
import com.jesuslcorominas.mesademando.ui.board.play.DiceRoll
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel

/**
 * How the actions of the AI are shown on the board: how long each one stays on screen before the next, by
 * the level of animation (DESIGN, «Movimiento»), and what it marks on the map. It is only presentation: the
 * actions are already chosen and applied by the engine, so the pace never changes which ones are played.
 */
object AiPacing {
    /** A counter that moves, per hex it goes through, with full animations. */
    const val MOVE_HEX_MILLIS = 120L

    /** The longest a move stays, however long its path. */
    const val MOVE_MAX_MILLIS = 600L

    /** Time to read the result of a combat after the dice. */
    const val COMBAT_READ_MILLIS = 600L

    /** A counter placed on the map. */
    const val PLACE_MILLIS = 120L

    /**
     * How long [action] stays on screen with the animations of [level]; 0 for closing a phase. A combat waits for
     * its whole roll, as the combat panel shows it: every round in [events] (the events of the action), the
     * repeats of a tie included, with the dice at [diceLevel] (none when the system asks for less motion); then
     * time to read the result.
     */
    fun millis(
        action: GameAction,
        level: AnimationLevel,
        events: List<GameEvent> = emptyList(),
        diceLevel: AnimationLevel = level,
    ): Long {
        if (level == AnimationLevel.NONE) return 0L
        if (action is GameAction.DeclareCombat) {
            return scaled(COMBAT_READ_MILLIS, level) + DiceRoll.totalMillis(diceLevel, rounds(events)).toLong()
        }
        val full =
            when (action) {
                is GameAction.MoveCounter -> moveMillis(action.path.size)
                is GameAction.Embark -> moveMillis(action.path.size.coerceAtLeast(1))
                is GameAction.Disembark -> moveMillis(1)
                is GameAction.AdvanceAfterCombat -> moveMillis(1)
                is GameAction.PlaceCounter -> PLACE_MILLIS
                is GameAction.DeclareCombat, is GameAction.EndPhase, is GameAction.LoseTurn -> 0L
            }
        return scaled(full, level)
    }

    /** The rounds thrown in a combat with [events]: more than one when a tie was thrown again. */
    private fun rounds(events: List<GameEvent>): Int =
        events
            .filterIsInstance<CombatEvent.CombatResolved>()
            .firstOrNull()
            ?.rounds
            ?.size ?: 1

    private fun scaled(
        full: Long,
        level: AnimationLevel,
    ): Long =
        when (level) {
            AnimationLevel.FULL -> full
            AnimationLevel.FAST -> full / 2
            AnimationLevel.NONE -> 0L
        }

    /**
     * What [action], played from [before], marks on the map: where a counter left and where it ended, the
     * path between them, the hexes attacked (tinted with the side that defends them) or the hex where a
     * counter was placed.
     */
    fun highlights(
        context: GameContext,
        before: GameState,
        action: GameAction,
    ): BoardHighlights =
        when (action) {
            is GameAction.MoveCounter -> travel(before, action.counter, action.path)
            is GameAction.Embark -> travel(before, action.counter, action.path)
            is GameAction.Disembark -> BoardHighlights(landing = setOf(action.hex))
            is GameAction.AdvanceAfterCombat -> travel(before, action.counter, listOf(action.hex))
            is GameAction.DeclareCombat ->
                BoardHighlights(
                    attacked =
                        action.targets.associateWith { hex ->
                            before
                                .countersAt(hex)
                                .firstNotNullOfOrNull { id ->
                                    context.counter(id)?.let { before.sideOfOrNull(it.nation) }
                                }
                                ?: Side.NEUTRAL
                        },
                )
            is GameAction.PlaceCounter -> BoardHighlights(deployment = setOf(action.hex))
            is GameAction.EndPhase, is GameAction.LoseTurn -> BoardHighlights.NONE
        }

    private fun moveMillis(hexes: Int): Long = (MOVE_HEX_MILLIS * hexes).coerceAtMost(MOVE_MAX_MILLIS)

    private fun travel(
        before: GameState,
        counter: CounterId,
        path: List<HexCoord>,
    ): BoardHighlights {
        val from = (before.locationOf(counter) as? CounterLocation.OnMap)?.hex
        val ends = listOfNotNull(from, path.lastOrNull()).toSet()
        return BoardHighlights(reach = path.toSet() - ends, selected = ends)
    }
}

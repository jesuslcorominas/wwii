package com.jesuslcorominas.mesademando.ui.game.hud

import com.jesuslcorominas.mesademando.core.combat.CombatRejection
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PhaseId
import com.jesuslcorominas.mesademando.core.game.Rejection
import com.jesuslcorominas.mesademando.core.game.TurnPosition
import com.jesuslcorominas.mesademando.core.game.TurnStep
import com.jesuslcorominas.mesademando.ui.board.play.MoveOptions
import com.jesuslcorominas.mesademando.ui.board.play.Obligation
import com.jesuslcorominas.mesademando.ui.board.play.PlacementPhase
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog

/** Where the «next phase» button takes the game. */
sealed interface NextStop {
    /** Another phase of the same side and turn. */
    data class Phase(
        val phase: PhaseId,
    ) : NextStop

    /** The turn of the active side ends: the next side, the next turn or the end of the game. */
    data object EndOfTurn : NextStop
}

/** Why the «next phase» button could not close the phase, as it tells it ([PhaseAdvance.refusalOf]). */
sealed interface PhaseRefusal {
    /** Something required is left that the button does not name. */
    data object Other : PhaseRefusal

    /** Zone of control obligations still open, the one the engine refused with first; [context] names them. */
    data class Obligations(
        val context: GameContext,
        val open: List<Obligation>,
    ) : PhaseRefusal
}

/**
 * The «next phase» button: where it goes, what is still pending and how it closes phases. It closes the
 * current phase with [GameAction.EndPhase] and then, one after another, the phases the ruleset says close
 * themselves ([com.jesuslcorominas.mesademando.core.game.Ruleset.closesItself]), until one that is played or the
 * end of the game. Every closing is an action of the log, so the saved game holds all of them.
 */
object PhaseAdvance {
    /** Result of [advance]. */
    sealed interface Outcome {
        data class Advanced(
            val log: PlayLog,
        ) : Outcome

        /** The engine refused to close the current phase: nothing changed. */
        data class Refused(
            val reason: Rejection,
        ) : Outcome
    }

    /** Where the button goes from the current position of [state]. */
    fun nextStop(
        context: GameContext,
        state: GameState,
    ): NextStop {
        val sequence = context.turnSequence
        val current = state.position
        var step = sequence.next(current, state.turnOrder, context.setup.lastTurn)
        while (true) {
            val position = (step as? TurnStep.Within)?.position ?: return NextStop.EndOfTurn
            if (!position.sameTurnOf(current)) return NextStop.EndOfTurn
            if (!context.ruleset.closesItself(position.phase)) return NextStop.Phase(position.phase)
            step = sequence.next(position, state.turnOrder, context.setup.lastTurn)
        }
    }

    /**
     * Counters of the active side on the board that have not moved and still can ([MoveOptions.canAct]: one
     * with no legal move is not pending), while the phase is the one whose moves the log can undo (the
     * movement phase); 0 in any other phase.
     */
    fun unmovedCounters(log: PlayLog): Int {
        val state = log.state
        if (state.isOver || state.phase != log.undoablePhase) return 0
        return state.counters.count { (id, location) ->
            location is CounterLocation.OnMap &&
                !state.movement.hasMoved(id) &&
                log.context
                    .counter(id)
                    ?.let { state.sideOfOrNull(it.nation) } == state.activeSide &&
                MoveOptions.canAct(log.context, state, id)
        }
    }

    /**
     * Counters the active side may still place, in a phase that takes placements (as the ruleset offers them:
     * the ones with no legal hex are not counted); 0 in any other phase.
     */
    fun unplacedCounters(log: PlayLog): Int {
        if (PlacementPhase.of(log.context, log.state) == null) return 0
        return log.context.ruleset
            .placements(log.context, log.state)
            .size
    }

    /** Closes the current phase and the ones after it that close themselves. */
    fun advance(log: PlayLog): Outcome {
        var current =
            when (val step = log.apply(GameAction.EndPhase(log.state.activeSide))) {
                is PlayLog.Step.Rejected -> return Outcome.Refused(step.reason)
                is PlayLog.Step.Applied -> step.log
            }
        while (!current.state.isOver && current.context.ruleset.closesItself(current.state.phase)) {
            current =
                when (val step = current.apply(GameAction.EndPhase(current.state.activeSide))) {
                    // The phase stays open; the button closes it on the next tap and says why it cannot.
                    is PlayLog.Step.Rejected -> break
                    is PlayLog.Step.Applied -> step.log
                }
        }
        return Outcome.Advanced(current)
    }

    /**
     * What the button says when the engine refused to close the phase with [reason]: the zone of control
     * obligations still open in [log], the one the engine named first, or only that something is left.
     */
    fun refusalOf(
        log: PlayLog,
        reason: Rejection,
    ): PhaseRefusal {
        if (reason !is CombatRejection.UnfulfilledObligation) return PhaseRefusal.Other
        val open = Obligation.of(log.context, log.state)
        if (open.isEmpty()) return PhaseRefusal.Other
        val first = open.indexOfFirst { it.counter == reason.counter }
        val ordered = if (first > 0) listOf(open[first]) + (open - open[first]) else open
        return PhaseRefusal.Obligations(log.context, ordered)
    }

    private fun TurnPosition.sameTurnOf(other: TurnPosition): Boolean = turn == other.turn && side == other.side
}

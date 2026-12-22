package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.InitiativeRoll

/** Outcome of applying an action: never an exception for a rule. */
sealed interface ActionResult {
    /** The action was legal: the new [state] and what happened, in order. */
    data class Applied(
        val state: GameState,
        val events: List<GameEvent> = emptyList(),
    ) : ActionResult

    /** The action was illegal: the state does not change. */
    data class Rejected(
        val reason: Rejection,
    ) : ActionResult
}

/**
 * Something that happened while applying an action, for the interface and the log. Open so that each
 * ruleset can add its own; the engine's are [EngineEvent]. Events are not saved: a replay derives them
 * again.
 */
interface GameEvent

/** Events produced by the engine itself. */
sealed interface EngineEvent : GameEvent {
    data class PhaseEnded(
        val position: TurnPosition,
    ) : EngineEvent

    data class PhaseStarted(
        val position: TurnPosition,
    ) : EngineEvent

    /**
     * Campaign [turn] starts and its sides play in [order]. [initiative] has the value each side rolled
     * when the order was decided by initiative; it is empty in a fixed-order turn.
     */
    data class TurnStarted(
        val turn: Int,
        val order: List<Side>,
        val initiative: List<InitiativeRoll> = emptyList(),
    ) : EngineEvent

    /** The game is over with [result]; no more actions are accepted. */
    data class GameEnded(
        val result: GameResult,
    ) : EngineEvent

    /** Dice thrown while applying the action, in order. */
    data class DiceRolled(
        val rolls: List<DieRoll>,
    ) : EngineEvent
}

/**
 * Why an action was rejected. Open so that each ruleset can add its own reasons; the structural checks
 * of the engine are [EngineRejection]. [message] is for logs and tests, not for the screen.
 */
interface Rejection {
    val message: String
}

/** Reasons the engine rejects an action before any rule of the ruleset is consulted. */
sealed interface EngineRejection : Rejection {
    /** The state was written for another map, catalog, setup or ruleset than the engine's. */
    data class ContextMismatch(
        val what: String,
        val expected: String,
        val found: String,
    ) : EngineRejection {
        override val message get() = "The state is for $what $found but the engine plays $expected"
    }

    /** The state was played with other rule values than the ruleset's config; [differences] names the parts. */
    data class RulesMismatch(
        val differences: List<String>,
    ) : EngineRejection {
        override val message get() = "The state was played with other rules: ${differences.joinToString()} differ"
    }

    /** The position of the state cannot happen in the turn sequence of the ruleset (a corrupt or forged state). */
    data class InvalidPosition(
        val position: TurnPosition,
        val turnOrder: List<Side>,
        val issue: PositionIssue,
    ) : EngineRejection {
        override val message get() = "Invalid position $position: ${issue.message}"
    }

    data class NotActiveSide(
        val active: Side,
        val actual: Side,
    ) : EngineRejection {
        override val message get() = "It is the turn of $active, not of $actual"
    }

    data class UnknownCounter(
        val counter: CounterId,
    ) : EngineRejection {
        override val message get() = "Counter $counter is not in the game"
    }

    data class NotOwnCounter(
        val counter: CounterId,
        val side: Side,
    ) : EngineRejection {
        override val message get() = "Counter $counter does not belong to $side"
    }

    data class HexNotOnMap(
        val hex: HexCoord,
    ) : EngineRejection {
        override val message get() = "Hex $hex is not on the map"
    }

    data object EmptyPath : EngineRejection {
        override val message get() = "A move needs at least one hex"
    }

    data object NoAttackers : EngineRejection {
        override val message get() = "A combat needs at least one attacker"
    }

    data object NoTargets : EngineRejection {
        override val message get() = "A combat needs at least one target hex"
    }

    data class RepeatedHex(
        val hex: HexCoord,
    ) : EngineRejection {
        override val message get() = "Hex $hex appears more than once in the action"
    }

    data class RepeatedCounter(
        val counter: CounterId,
    ) : EngineRejection {
        override val message get() = "Counter $counter appears more than once in the action"
    }

    /** The phase cannot end because the turn sequence has nothing after it. */
    data class NoNextPhase(
        val position: TurnPosition,
    ) : EngineRejection {
        override val message get() = "Nothing comes after $position"
    }

    /** The game is over with [result]: it accepts no more actions. */
    data class GameOver(
        val result: GameResult,
    ) : EngineRejection {
        override val message get() = "The game is over: $result"
    }

    /** The ruleset has no rule for this action. */
    data class NotSupported(
        val action: GameAction,
        val ruleset: RulesetId,
    ) : EngineRejection {
        override val message get() = "Ruleset $ruleset does not support $action"
    }
}

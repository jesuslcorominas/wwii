package com.jesuslcorominas.mesademando.core.movement

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.Rejection
import com.jesuslcorominas.mesademando.core.map.HexCoord

/**
 * What the active side has moved this turn: the counters that already moved ([moved]) and, for each one
 * that stopped in an enemy zone of control, the hexes of the enemy counters it must fight ([mustAttack]).
 * The combat rules (#11) read [mustAttack]. The ruleset empties it when the side closes its turn.
 */
data class MovementLog(
    val moved: Set<CounterId> = emptySet(),
    val mustAttack: Map<CounterId, List<HexCoord>> = emptyMap(),
) {
    fun hasMoved(counter: CounterId): Boolean = counter in moved

    val isEmpty: Boolean get() = moved.isEmpty() && mustAttack.isEmpty()
}

/** Events of the movement rules. */
sealed interface MovementEvent : GameEvent {
    /** [counter] went from [from] along [path] spending [cost] movement points. */
    data class CounterMoved(
        val counter: CounterId,
        val from: HexCoord,
        val path: List<HexCoord>,
        val cost: Int,
    ) : MovementEvent

    /** [counter] stopped in [hex], in the zone of control of the enemy counters in [enemyHexes]: it must fight them. */
    data class ZoneOfControlEntered(
        val counter: CounterId,
        val hex: HexCoord,
        val enemyHexes: List<HexCoord>,
    ) : MovementEvent
}

/** Why a [com.jesuslcorominas.mesademando.core.game.GameAction.MoveCounter] is illegal. */
sealed interface MovementRejection : Rejection {
    data class NotMovementPhase(
        val phase: String,
    ) : MovementRejection {
        override val message get() = "Counters only move in the movement phase, not in $phase"
    }

    data class NotOnMap(
        val counter: CounterId,
    ) : MovementRejection {
        override val message get() = "Counter $counter is not on the board"
    }

    data class AlreadyMoved(
        val counter: CounterId,
    ) : MovementRejection {
        override val message get() = "Counter $counter already moved this turn"
    }

    data class NotAdjacent(
        val from: HexCoord,
        val to: HexCoord,
    ) : MovementRejection {
        override val message get() = "$to is not next to $from"
    }

    data class RepeatedHex(
        val hex: HexCoord,
    ) : MovementRejection {
        override val message get() = "The path goes through $hex twice"
    }

    /** Land counters stay on land, naval ones at sea; nothing but aircraft crosses a lake. */
    data class WrongTerrain(
        val counter: CounterId,
        val hex: HexCoord,
    ) : MovementRejection {
        override val message get() = "Counter $counter cannot enter $hex"
    }

    /** [hex] has counters this one cannot pass through. */
    data class Blocked(
        val hex: HexCoord,
    ) : MovementRejection {
        override val message get() = "Cannot pass through the counters in $hex"
    }

    /** The counter's nation may not enter the territory of [hex]. */
    data class ForbiddenTerritory(
        val hex: HexCoord,
    ) : MovementRejection {
        override val message get() = "Cannot enter the territory of $hex"
    }

    /** The path goes on after [hex], where an enemy zone of control stops the counter. */
    data class StoppedByZoneOfControl(
        val hex: HexCoord,
    ) : MovementRejection {
        override val message get() = "An enemy zone of control stops the counter in $hex"
    }

    /** The last hex of the path is not empty (one counter per hex). */
    data class DestinationOccupied(
        val hex: HexCoord,
    ) : MovementRejection {
        override val message get() = "$hex is occupied"
    }

    data class TooFar(
        val cost: Int,
        val allowance: Int,
    ) : MovementRejection {
        override val message get() = "The path costs $cost and the counter has $allowance"
    }

    /**
     * No route ends in [hex], at any cost: enemy zones of control, counters it cannot pass, water or a
     * strait without a bridge close every way there (or [hex] is where the counter stands).
     */
    data class Unreachable(
        val hex: HexCoord,
    ) : MovementRejection {
        override val message get() = "No route reaches $hex"
    }
}

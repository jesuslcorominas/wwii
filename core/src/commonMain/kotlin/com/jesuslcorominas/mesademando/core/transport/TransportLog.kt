package com.jesuslcorominas.mesademando.core.transport

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.Rejection
import com.jesuslcorominas.mesademando.core.map.HexCoord

/**
 * What the active side has done with transports this turn: the movement points each counter that went
 * aboard this turn has spent ([spent], to know whether it can still land) and how many land counters
 * each naval counter has let across a strait ([bridgeCrossings]). The ruleset empties it when the side
 * closes its turn, like the movement log.
 */
data class TransportLog(
    val spent: Map<CounterId, Int> = emptyMap(),
    val bridgeCrossings: Map<CounterId, Int> = emptyMap(),
) {
    fun spentBy(counter: CounterId): Int = spent[counter] ?: 0

    fun crossingsOf(ship: CounterId): Int = bridgeCrossings[ship] ?: 0

    val isEmpty: Boolean get() = spent.isEmpty() && bridgeCrossings.isEmpty()
}

/** Events of the transport rules. */
sealed interface TransportEvent : GameEvent {
    /** [counter] went from [from] along [path] (empty if it started next to the carrier) and went aboard [carrier]. */
    data class Embarked(
        val counter: CounterId,
        val carrier: CounterId,
        val from: HexCoord,
        val path: List<HexCoord>,
        val cost: Int,
    ) : TransportEvent

    /** [counter] got off [carrier] onto [hex]. */
    data class Disembarked(
        val counter: CounterId,
        val carrier: CounterId,
        val hex: HexCoord,
    ) : TransportEvent

    /** [counter] crossed from [from] to [to] over the strait [strait], held by the naval counter [ship]. */
    data class StraitCrossed(
        val counter: CounterId,
        val ship: CounterId,
        val strait: HexCoord,
        val from: HexCoord,
        val to: HexCoord,
    ) : TransportEvent

    /** [carrier] was eliminated with [cargo] aboard, which is eliminated with it. */
    data class CargoLost(
        val carrier: CounterId,
        val cargo: List<CounterId>,
    ) : TransportEvent
}

/** Why an `Embark`, a `Disembark` or the move of a loaded carrier is illegal. */
sealed interface TransportRejection : Rejection {
    data class NotMovementPhase(
        val phase: String,
    ) : TransportRejection {
        override val message get() = "Transport only happens in the movement phase, not in $phase"
    }

    /** Only land counters travel aboard. */
    data class NotCargo(
        val counter: CounterId,
    ) : TransportRejection {
        override val message get() = "Counter $counter cannot be carried"
    }

    /** Only naval and air counters carry others. */
    data class NotCarrier(
        val counter: CounterId,
    ) : TransportRejection {
        override val message get() = "Counter $counter cannot carry other counters"
    }

    data class NotOnMap(
        val counter: CounterId,
    ) : TransportRejection {
        override val message get() = "Counter $counter is not on the board"
    }

    data class AlreadyMoved(
        val counter: CounterId,
    ) : TransportRejection {
        override val message get() = "Counter $counter already moved this turn"
    }

    data class CarrierFull(
        val carrier: CounterId,
        val capacity: Int,
    ) : TransportRejection {
        override val message get() = "Carrier $carrier already carries $capacity counters"
    }

    /** The counter does not end next to the carrier, or [hex] is not next to it. */
    data class NotNextToCarrier(
        val carrier: CounterId,
        val hex: HexCoord,
    ) : TransportRejection {
        override val message get() = "$hex is not next to carrier $carrier"
    }

    /** Air transport only loads and unloads at an airport the side controls. */
    data class NotAtControlledAirport(
        val carrier: CounterId,
        val hex: HexCoord,
    ) : TransportRejection {
        override val message get() = "Carrier $carrier is not at an airport its side controls ($hex)"
    }

    /** The path to the carrier ends in an enemy zone of control: the counter stops there and fights. */
    data class StoppedByZoneOfControl(
        val hex: HexCoord,
    ) : TransportRejection {
        override val message get() = "An enemy zone of control stops the counter in $hex"
    }

    /** Going aboard after moving by land is not allowed when boarding takes the whole movement. */
    data object MustStartNextToCarrier : TransportRejection {
        override val message get() = "Boarding takes the whole movement: the counter must start next to the carrier"
    }

    /** Boarding or landing costs more than the counter has left this turn. */
    data class NotEnoughMovement(
        val cost: Int,
        val allowance: Int,
    ) : TransportRejection {
        override val message get() = "It costs $cost and the counter has $allowance"
    }

    data class NotAboard(
        val counter: CounterId,
    ) : TransportRejection {
        override val message get() = "Counter $counter is not aboard a carrier"
    }

    /** The counter cannot get off onto [hex]: not land, occupied or a territory it may not enter. */
    data class CannotLand(
        val hex: HexCoord,
    ) : TransportRejection {
        override val message get() = "Cannot land on $hex"
    }
}

package com.jesuslcorominas.mesademando.core.reinforcement

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.PhaseId
import com.jesuslcorominas.mesademando.core.game.Rejection
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.setup.SpecialId

/** Events of the deployment and reinforcement rules. */
sealed interface ReinforcementEvent : GameEvent {
    /** [counter] was put on [hex]: by its side, or by the engine for a neutral. */
    data class CounterPlaced(
        val counter: CounterId,
        val hex: HexCoord,
    ) : ReinforcementEvent

    /** [counters] could not be placed, or were not, and are eliminated for good. */
    data class ReinforcementsLost(
        val counters: List<CounterId>,
    ) : ReinforcementEvent

    /** [nation] joined [side] and the war, through the special [special]. */
    data class NationJoinedSide(
        val nation: NationId,
        val side: Side,
        val special: SpecialId,
    ) : ReinforcementEvent
}

/** Why a placement or the end of a placement phase was rejected. */
sealed interface ReinforcementRejection : Rejection {
    /** Counters are only placed in the deployment or the reinforcement phase. */
    data class NotPlacementPhase(
        val phase: PhaseId,
    ) : ReinforcementRejection {
        override val message get() = "Counters cannot be placed in phase $phase"
    }

    /** [counter] is not waiting to be placed now: not pending in the deployment, or not due as a reinforcement. */
    data class NotPlaceable(
        val counter: CounterId,
    ) : ReinforcementRejection {
        override val message get() = "Counter $counter cannot be placed now"
    }

    /** [hex] is not a legal place for [counter]. */
    data class IllegalHex(
        val counter: CounterId,
        val hex: HexCoord,
    ) : ReinforcementRejection {
        override val message get() = "Counter $counter cannot be placed on $hex"
    }

    /** The side still has [counters] of its deployment to place, and each has a legal hex. */
    data class DeploymentNotFinished(
        val counters: List<CounterId>,
    ) : ReinforcementRejection {
        override val message get() = "Counters still to deploy: ${counters.joinToString()}"
    }
}

package com.jesuslcorominas.mesademando.core.combat

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.Rejection
import com.jesuslcorominas.mesademando.core.map.HexCoord

/**
 * The counters that have fought in the turn of the active side, attacking or defending: each counter
 * fights once per turn. [pendingAdvance] is the advance the last combat left open, if any. The ruleset
 * empties the log when the side closes its turn.
 */
data class CombatLog(
    val fought: Set<CounterId> = emptySet(),
    val pendingAdvance: PendingAdvance? = null,
) {
    fun hasFought(counter: CounterId): Boolean = counter in fought

    val isEmpty: Boolean get() = fought.isEmpty() && pendingAdvance == null
}

/**
 * The advance a combat won by the attacker leaves open (`loser.winnerMayAdvance`): the target [hexes]
 * that were left empty and the attacking [counters] that survived, each in the order of the combat. It
 * closes with the next combat, with the end of the combat phase or when nothing is left to advance.
 */
data class PendingAdvance(
    val hexes: List<HexCoord>,
    val counters: List<CounterId>,
) {
    init {
        require(hexes.isNotEmpty() && counters.isNotEmpty()) { "An open advance needs hexes and counters" }
        require(hexes.distinct().size == hexes.size) { "A hex appears more than once in an advance" }
        require(counters.distinct().size == counters.size) { "A counter appears more than once in an advance" }
    }

    /** What is left after [counter] advances into [hex], or null when nothing is. */
    fun after(
        counter: CounterId,
        hex: HexCoord,
    ): PendingAdvance? {
        val restHexes = hexes - hex
        val restCounters = counters - counter
        return if (restHexes.isEmpty() || restCounters.isEmpty()) null else PendingAdvance(restHexes, restCounters)
    }
}

/** Events of the combat rules. */
sealed interface CombatEvent : GameEvent {
    /**
     * A combat of [kind] between [attackers] and [defenders] was thrown: every [rounds] (more than one when
     * a tie is thrown again), the [winner] (null when it had no effect) and the faces of the winner's
     * elimination rolls.
     */
    data class CombatResolved(
        val kind: BattleKind,
        val attackers: List<CounterId>,
        val defenders: List<CounterId>,
        val rounds: List<CombatRound>,
        val winner: CombatWinner?,
        val casualtyRolls: List<Int>,
    ) : CombatEvent

    /**
     * [counter] was eliminated in [hex]. One per counter, in the order they fall, right after
     * [CombatResolved]. Transport listens to it: the cargo of a carrier that falls is lost with it.
     */
    data class CounterEliminated(
        val counter: CounterId,
        val hex: HexCoord,
    ) : CombatEvent

    /** [counter] retreated from [from] to [to], straight along one direction (`loser = retreat`). */
    data class CounterRetreated(
        val counter: CounterId,
        val from: HexCoord,
        val to: HexCoord,
    ) : CombatEvent

    /**
     * [counter], a friendly counter a retreat went through, threw [face] against its combat factor: it
     * [held] its hex, or it retreats too (`friendlyStandCheck`).
     */
    data class StandCheck(
        val counter: CounterId,
        val face: Int,
        val held: Boolean,
    ) : CombatEvent

    /** The winning attacker [counter] advanced from [from] into the emptied hex [to]. */
    data class CounterAdvanced(
        val counter: CounterId,
        val from: HexCoord,
        val to: HexCoord,
    ) : CombatEvent
}

/** Why a [com.jesuslcorominas.mesademando.core.game.GameAction.DeclareCombat] or the end of the combat phase is illegal. */
sealed interface CombatRejection : Rejection {
    data class NotCombatPhase(
        val phase: String,
    ) : CombatRejection {
        override val message get() = "Combats are declared in the combat phase, not in $phase"
    }

    data class NotOnMap(
        val counter: CounterId,
    ) : CombatRejection {
        override val message get() = "Counter $counter is not on the board"
    }

    /** [counter] already fought this turn, attacking or defending. */
    data class AlreadyFought(
        val counter: CounterId,
    ) : CombatRejection {
        override val message get() = "Counter $counter already fought this turn"
    }

    /** No counter on the board in the target [hex]. */
    data class EmptyTarget(
        val hex: HexCoord,
    ) : CombatRejection {
        override val message get() = "There is nothing to attack in $hex"
    }

    /** Surface and air counters mixed outside a combined attack. */
    data object MixedTypes : CombatRejection {
        override val message get() =
            "Surface fights surface and air fights air; only one surface counter and one aircraft may attack together"
    }

    /** A combined attack against a defender in a mountain, which the rules do not allow. */
    data class CombinedAgainstMountain(
        val hex: HexCoord,
    ) : CombatRejection {
        override val message get() = "A combined attack cannot target the mountain hex $hex"
    }

    data class TooManyCounters(
        val max: Int,
        val found: Int,
    ) : CombatRejection {
        override val message get() = "At most $max counters per side, found $found"
    }

    /** [attacker] is not next to the defender in [defender] (or, when null, to any defender). */
    data class NotAdjacent(
        val attacker: CounterId,
        val defender: HexCoord?,
    ) : CombatRejection {
        override val message get() =
            if (defender == null) "$attacker is not next to any defender" else "$attacker is not next to $defender"
    }

    /** No attacker is next to the defender in [hex]. */
    data class NoAttackerNextTo(
        val hex: HexCoord,
    ) : CombatRejection {
        override val message get() = "No attacker is next to $hex"
    }

    /** The defenders belong to different sides (the western allies and the USSR never fight together). */
    data object MixedDefenderSides : CombatRejection {
        override val message get() = "Counters of different sides cannot defend together"
    }

    /**
     * [counter] stopped in an enemy zone of control and this combat leaves out [targets], which it has to
     * attack (`combat.multipleZones`).
     */
    data class ObligationIgnored(
        val counter: CounterId,
        val targets: List<HexCoord>,
    ) : CombatRejection {
        override val message get() = "Counter $counter has to attack $targets"
    }

    /** No advance is open: no combat left one, or it closed with another combat or the end of the phase. */
    data object NoAdvanceOpen : CombatRejection {
        override val message get() = "No advance after combat is open"
    }

    /** [counter] did not attack and survive in the combat that left the advance open, or already advanced. */
    data class NotAnAdvancer(
        val counter: CounterId,
    ) : CombatRejection {
        override val message get() = "Counter $counter cannot advance after this combat"
    }

    /** [hex] is not a target of the last combat that was left empty, or somebody already advanced into it. */
    data class NotAnAdvanceHex(
        val hex: HexCoord,
    ) : CombatRejection {
        override val message get() = "Nobody can advance into $hex"
    }

    /** [counter] cannot stand on the terrain of [hex]. */
    data class WrongTerrain(
        val counter: CounterId,
        val hex: HexCoord,
    ) : CombatRejection {
        override val message get() = "Counter $counter cannot stand on $hex"
    }

    /** The combat phase cannot close: [counter] still has to attack one of [targets]. */
    data class UnfulfilledObligation(
        val counter: CounterId,
        val targets: List<HexCoord>,
    ) : CombatRejection {
        override val message get() = "Counter $counter still has to attack $targets"
    }
}

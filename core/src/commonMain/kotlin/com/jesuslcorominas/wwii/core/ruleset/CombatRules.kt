package com.jesuslcorominas.wwii.core.ruleset

import com.jesuslcorominas.wwii.core.catalog.CounterType

/** How combat is fought: the [RuleBlock.COMBAT] block. Factors and system go together. */
data class CombatRules(
    /** Combat factor of each counter type. */
    val factors: Map<CounterType, Int>,
    val system: CombatSystem,
    val combinedAttack: CombinedAttackRules,
    /** Added for the defender when a river side lies between it and every attacker. 0 for no bonus. */
    val riverDefenseBonus: Int,
    val multipleZones: MultipleZonesRule,
    val loser: LoserOutcome,
) {
    init {
        requireFactorPerType(factors, "combat")
        require(riverDefenseBonus >= 0) { "River defense bonus must not be negative" }
    }

    fun factorOf(type: CounterType): Int = factors.getValue(type)
}

/** How a combat is resolved. Each variant is a strategy with its own parameters. */
sealed interface CombatSystem {
    /** Values of the faces of the die, in face order: a roll of n reads `faces[n - 1]`. */
    val faces: List<Int>

    /**
     * Each side rolls the die once and multiplies the value by the sum of its combat factors; the higher
     * total wins and every counter of the losing side is eliminated. A tie is rolled again. At most
     * [maxCountersPerSide] counters fight on each side, all adjacent to each other (null: no limit).
     */
    data class ScaledDie(
        override val faces: List<Int>,
        val maxCountersPerSide: Int?,
    ) : CombatSystem {
        init {
            requireFaces(faces)
            require(faces.all { it > 0 }) { "Faces of a scaled die must be positive" }
            // With a single value every combat would tie forever, since a tie is rolled again.
            require(faces.distinct().size >= 2) { "A scaled die needs at least two different faces" }
            require(maxCountersPerSide == null || maxCountersPerSide >= 1) { "Max counters per side must be positive" }
        }
    }

    /**
     * Every counter rolls the die and adds its combat factor; the side with the best result wins and a
     * tie has no effect. Then the winner rolls once per counter that fought: each roll above the
     * loser's combat factor removes one losing counter (what happens to the rest is [LoserOutcome]).
     */
    data class UnitRolls(
        override val faces: List<Int>,
    ) : CombatSystem {
        init {
            requireFaces(faces)
        }
    }
}

/**
 * The only way a surface counter and an air counter fight together: one of each attack one enemy
 * counter, using fixed factors instead of their own.
 */
data class CombinedAttackRules(
    val attackerFactor: Int,
    val defenderFactor: Int,
    val navalDefenderFactor: Int,
    /** If the attack fails and the casualty roll is at least this value, both attackers are lost. Null: never. */
    val bothAttackersLostFrom: Int?,
    /** Whether a defender in a mountain hex can be attacked this way. */
    val allowedAgainstMountain: Boolean,
) {
    init {
        require(attackerFactor > 0 && defenderFactor > 0 && navalDefenderFactor > 0) {
            "Combined attack factors must be positive"
        }
    }
}

/** What a counter that ends its move in several enemy zones of control has to attack. */
enum class MultipleZonesRule {
    /** It picks one of them. */
    CHOOSE_ONE,

    /** All of them, except the ones other friendly counters attack. */
    ALL_ENGAGED,
}

/** What happens to the losing side after a combat. */
sealed interface LoserOutcome {
    /** Losers are eliminated. */
    data object Eliminated : LoserOutcome

    /**
     * Surviving losers retreat to the hex farthest from the attackers; a counter that cannot retreat is
     * eliminated. With [friendlyStandCheck], friendly counters the retreat goes through must pass a roll
     * against their factor or retreat too. With [winnerMayAdvance], an attacker may enter the empty hex.
     */
    data class Retreat(
        val winnerMayAdvance: Boolean,
        val friendlyStandCheck: Boolean,
    ) : LoserOutcome
}

private fun requireFaces(faces: List<Int>) {
    require(faces.size >= 2) { "A die needs at least two faces" }
}

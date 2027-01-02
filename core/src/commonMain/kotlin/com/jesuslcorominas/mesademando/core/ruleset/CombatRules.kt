package com.jesuslcorominas.mesademando.core.ruleset

import com.jesuslcorominas.mesademando.core.catalog.CounterType

/**
 * How combat is fought: the [RuleBlock.COMBAT] block. Factors and system go together. Not a data class so
 * that it keeps its own copy of [factors] (see ADR 0027); equality and [copy] work as in one.
 */
class CombatRules(
    /** Combat factor of each counter type. */
    factors: Map<CounterType, Int>,
    val system: CombatSystem,
    val combinedAttack: CombinedAttackRules,
    /** Added for the defender when a river side lies between it and every attacker. 0 for no bonus. */
    val riverDefenseBonus: Int,
    val multipleZones: MultipleZonesRule,
    val loser: LoserOutcome,
) {
    val factors: Map<CounterType, Int> = factors.toMap()

    init {
        requireFactorPerType(this.factors, "combat")
        require(riverDefenseBonus >= 0) { "River defense bonus must not be negative" }
    }

    fun factorOf(type: CounterType): Int = factors.getValue(type)

    /**
     * Whether every counter of the losing side of a combat is eliminated: the [system] always does it, or
     * [loser] says so. Derived, so it is not part of equality nor of the rules format.
     */
    val eliminatesLoser: Boolean get() = system.alwaysEliminatesLoser || loser is LoserOutcome.Eliminated

    fun copy(
        factors: Map<CounterType, Int> = this.factors,
        system: CombatSystem = this.system,
        combinedAttack: CombinedAttackRules = this.combinedAttack,
        riverDefenseBonus: Int = this.riverDefenseBonus,
        multipleZones: MultipleZonesRule = this.multipleZones,
        loser: LoserOutcome = this.loser,
    ): CombatRules = CombatRules(factors, system, combinedAttack, riverDefenseBonus, multipleZones, loser)

    override fun equals(other: Any?): Boolean =
        other is CombatRules &&
            factors == other.factors &&
            system == other.system &&
            combinedAttack == other.combinedAttack &&
            riverDefenseBonus == other.riverDefenseBonus &&
            multipleZones == other.multipleZones &&
            loser == other.loser

    override fun hashCode(): Int {
        var result = factors.hashCode()
        result = 31 * result + system.hashCode()
        result = 31 * result + combinedAttack.hashCode()
        result = 31 * result + riverDefenseBonus
        result = 31 * result + multipleZones.hashCode()
        return 31 * result + loser.hashCode()
    }

    override fun toString(): String =
        "CombatRules(factors=$factors, system=$system, combinedAttack=$combinedAttack, " +
            "riverDefenseBonus=$riverDefenseBonus, multipleZones=$multipleZones, loser=$loser)"
}

/**
 * How a combat is resolved. Each variant is a strategy with its own parameters. The variants are not data
 * classes so that they keep their own copy of [faces] (see ADR 0027); equality and `copy` work as in one.
 */
sealed interface CombatSystem {
    /** Values of the faces of the die, in face order: a roll of n reads `faces[n - 1]`. */
    val faces: List<Int>

    /** Whether this system eliminates the losing side whatever [LoserOutcome] the rules give. */
    val alwaysEliminatesLoser: Boolean

    /**
     * Each side rolls the die once and multiplies the value by the sum of its combat factors; the higher
     * total wins and every counter of the losing side is eliminated. A tie is rolled again. At most
     * [maxCountersPerSide] counters fight on each side, all adjacent to each other (null: no limit).
     */
    class ScaledDie(
        faces: List<Int>,
        val maxCountersPerSide: Int?,
    ) : CombatSystem {
        override val faces: List<Int> = faces.toList()

        override val alwaysEliminatesLoser: Boolean get() = true

        init {
            requireFaces(this.faces)
            require(this.faces.all { it > 0 }) { "Faces of a scaled die must be positive" }
            // With a single value every combat would tie forever, since a tie is rolled again.
            require(this.faces.distinct().size >= 2) { "A scaled die needs at least two different faces" }
            require(maxCountersPerSide == null || maxCountersPerSide >= 1) { "Max counters per side must be positive" }
        }

        fun copy(
            faces: List<Int> = this.faces,
            maxCountersPerSide: Int? = this.maxCountersPerSide,
        ): ScaledDie = ScaledDie(faces, maxCountersPerSide)

        override fun equals(other: Any?): Boolean =
            other is ScaledDie && faces == other.faces && maxCountersPerSide == other.maxCountersPerSide

        override fun hashCode(): Int = 31 * faces.hashCode() + (maxCountersPerSide ?: 0)

        override fun toString(): String = "ScaledDie(faces=$faces, maxCountersPerSide=$maxCountersPerSide)"
    }

    /**
     * Every counter rolls the die and adds its combat factor; the side with the best result wins and a
     * tie has no effect. Then the winner rolls once per counter that fought: each roll above the
     * loser's combat factor removes one losing counter (what happens to the rest is [LoserOutcome]).
     */
    class UnitRolls(
        faces: List<Int>,
    ) : CombatSystem {
        override val faces: List<Int> = faces.toList()

        override val alwaysEliminatesLoser: Boolean get() = false

        init {
            requireFaces(this.faces)
        }

        fun copy(faces: List<Int> = this.faces): UnitRolls = UnitRolls(faces)

        override fun equals(other: Any?): Boolean = other is UnitRolls && faces == other.faces

        override fun hashCode(): Int = faces.hashCode()

        override fun toString(): String = "UnitRolls(faces=$faces)"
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

    /**
     * All of them that can join its combat (same enemy side, within the limit of the combat system, of a type
     * its attackers can fight), except the ones other friendly counters attack.
     */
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

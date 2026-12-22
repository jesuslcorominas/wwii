package com.jesuslcorominas.mesademando.core.ruleset

import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.setup.GameSetup
import com.jesuslcorominas.mesademando.core.setup.SpecialId
import com.jesuslcorominas.mesademando.core.setup.SpecialReinforcement

/** Which special reinforcements of the setup are in play: the [RuleBlock.SPECIAL_REINFORCEMENTS] block. */
sealed interface SpecialSelection {
    fun isActive(id: SpecialId): Boolean

    /** The specials of [setup] in play, in setup order. */
    fun activeSpecials(setup: GameSetup): List<SpecialReinforcement> = setup.specials.filter { isActive(it.id) }

    data object None : SpecialSelection {
        override fun isActive(id: SpecialId) = false
    }

    /** Every special of the setup. */
    data object All : SpecialSelection {
        override fun isActive(id: SpecialId) = true
    }

    /**
     * Only the specials in [ids]. `RulesContextValidator` checks that the setup has them all. Not a data class
     * so that it keeps its own copy of [ids] (see ADR 0027); equality and [copy] work as in one.
     */
    class Only(
        ids: Set<SpecialId>,
    ) : SpecialSelection {
        val ids: Set<SpecialId> = ids.toSet()

        override fun isActive(id: SpecialId) = id in ids

        fun copy(ids: Set<SpecialId> = this.ids): Only = Only(ids)

        override fun equals(other: Any?): Boolean = other is Only && ids == other.ids

        override fun hashCode(): Int = ids.hashCode()

        override fun toString(): String = "Only(ids=$ids)"
    }
}

/**
 * Nations that stay out of the war at the start: the [RuleBlock.WAR_ENTRY] block. [delayed] is kept
 * ordered by nation id, so two configs with the same entries in another order are equal and a saved
 * game never fails with a false `RulesMismatch`.
 */
class WarEntryRules(
    delayed: List<DelayedEntry>,
) {
    val delayed: List<DelayedEntry> = delayed.sortedBy { it.nation.value }

    init {
        require(
            this.delayed
                .map { it.nation }
                .distinct()
                .size == this.delayed.size,
        ) { "A nation appears twice in war entry" }
    }

    /** First turn [nation] may enter the war by itself, or null if it starts at war. */
    fun earliestTurnOf(nation: NationId): Int? = entryOf(nation)?.earliestTurn

    fun entryOf(nation: NationId): DelayedEntry? = delayed.firstOrNull { it.nation == nation }

    override fun equals(other: Any?): Boolean = other is WarEntryRules && delayed == other.delayed

    override fun hashCode(): Int = delayed.hashCode()

    override fun toString(): String = "WarEntryRules(delayed=$delayed)"
}

/**
 * [nation] starts out of the war and enters it when [earliestTurn] starts; if [unlessAttacked], it
 * enters as soon as an enemy attacks it or enters its territory. Otherwise it cannot be attacked before.
 */
data class DelayedEntry(
    val nation: NationId,
    val earliestTurn: Int,
    val unlessAttacked: Boolean,
) {
    init {
        require(earliestTurn >= 1) { "Earliest entry turn must be at least 1" }
    }
}

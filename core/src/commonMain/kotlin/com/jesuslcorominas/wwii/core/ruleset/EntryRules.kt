package com.jesuslcorominas.wwii.core.ruleset

import com.jesuslcorominas.wwii.core.nation.NationId
import com.jesuslcorominas.wwii.core.setup.GameSetup
import com.jesuslcorominas.wwii.core.setup.SpecialId
import com.jesuslcorominas.wwii.core.setup.SpecialReinforcement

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

    /** Only the specials in [ids]. `RulesContextValidator` checks that the setup has them all. */
    data class Only(
        val ids: Set<SpecialId>,
    ) : SpecialSelection {
        override fun isActive(id: SpecialId) = id in ids
    }
}

/** Nations that stay out of the war at the start: the [RuleBlock.WAR_ENTRY] block. */
data class WarEntryRules(
    val delayed: List<DelayedEntry>,
) {
    init {
        require(delayed.map { it.nation }.distinct().size == delayed.size) { "A nation appears twice in war entry" }
    }

    /** First turn [nation] may enter the war by itself, or null if it starts at war. */
    fun earliestTurnOf(nation: NationId): Int? = entryOf(nation)?.earliestTurn

    fun entryOf(nation: NationId): DelayedEntry? = delayed.firstOrNull { it.nation == nation }
}

/**
 * [nation] starts out of the war and cannot enter it before [earliestTurn]; if [unlessAttacked], it
 * enters as soon as an enemy attacks it or enters its territory.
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

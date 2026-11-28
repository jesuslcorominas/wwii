package com.jesuslcorominas.wwii.core.ruleset

import com.jesuslcorominas.wwii.core.catalog.NationCatalog
import com.jesuslcorominas.wwii.core.map.CityId
import com.jesuslcorominas.wwii.core.map.HexMap
import com.jesuslcorominas.wwii.core.nation.NationId
import com.jesuslcorominas.wwii.core.setup.GameSetup
import com.jesuslcorominas.wwii.core.setup.SpecialId

/** A reference of a rules config that the map, catalog or setup it is played with does not have. */
sealed class RulesContextIssue {
    abstract val message: String

    override fun toString(): String = message

    /** War entry names a nation the catalog does not have. */
    data class UnknownNation(
        val nation: NationId,
    ) : RulesContextIssue() {
        override val message get() = "War entry references unknown nation $nation"
    }

    /** A city victory condition names a city the map does not have. */
    data class UnknownCity(
        val city: CityId,
    ) : RulesContextIssue() {
        override val message get() = "City victory references unknown city $city"
    }

    /** The special selection names a special the setup does not have. */
    data class UnknownSpecial(
        val special: SpecialId,
    ) : RulesContextIssue() {
        override val message get() = "Special selection references unknown special $special"
    }
}

/**
 * Checks that a rules config fits the data it is played with: every nation of the war entry is in the
 * catalog, every city of the city victory is on the map and every special the selection names is in the
 * setup. The config is valid on its own; this is the cross check a game runs before using them together.
 */
object RulesContextValidator {
    fun validate(
        config: RulesConfig,
        catalog: NationCatalog,
        map: HexMap,
        setup: GameSetup,
    ): List<RulesContextIssue> {
        val nations =
            config.warEntry.delayed
                .map { it.nation }
                .filter { catalog.nation(it) == null }
                .map(RulesContextIssue::UnknownNation)
        val cities =
            config.cityVictory.conditions
                .flatMap { it.cities }
                .distinct()
                .filter { map.cityHex(it) == null }
                .map(RulesContextIssue::UnknownCity)
        val specials =
            (config.specials as? SpecialSelection.Only)
                ?.ids
                .orEmpty()
                .sortedBy { it.value }
                .filter { setup.special(it) == null }
                .map(RulesContextIssue::UnknownSpecial)
        return nations + cities + specials
    }
}

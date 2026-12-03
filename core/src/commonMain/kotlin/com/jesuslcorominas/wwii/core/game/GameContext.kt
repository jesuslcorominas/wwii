package com.jesuslcorominas.wwii.core.game

import com.jesuslcorominas.wwii.core.catalog.Counter
import com.jesuslcorominas.wwii.core.catalog.CounterId
import com.jesuslcorominas.wwii.core.catalog.NationCatalog
import com.jesuslcorominas.wwii.core.map.HexMap
import com.jesuslcorominas.wwii.core.movement.MapGraph
import com.jesuslcorominas.wwii.core.reinforcement.ReinforcementSchedule
import com.jesuslcorominas.wwii.core.ruleset.RulesContextValidator
import com.jesuslcorominas.wwii.core.setup.GameSetup
import com.jesuslcorominas.wwii.core.setup.SetupMapValidator

/**
 * Everything a game is played with besides its state: the map, the catalog, the setup and the ruleset.
 * They are data and configuration, never globals, so one engine can play any theatre.
 *
 * Throws [IllegalArgumentException] if the setup was not written for [catalog] or does not fit [map], or
 * if the rules name nations, cities or specials these data do not have: that is a configuration error,
 * not a rule of the game.
 */
class GameContext(
    val map: HexMap,
    val catalog: NationCatalog,
    val setup: GameSetup,
    val ruleset: Ruleset,
) {
    init {
        require(setup.catalogId == catalog.id) {
            "Setup ${setup.id} is written for catalog ${setup.catalogId}, not ${catalog.id}"
        }
        val issues = SetupMapValidator.validate(setup, catalog, map)
        require(issues.isEmpty()) { "Setup ${setup.id} does not fit map ${map.id}: ${issues.joinToString("; ")}" }
        val rulesIssues = RulesContextValidator.validate(ruleset.config, catalog, map, setup)
        require(rulesIssues.isEmpty()) {
            "Ruleset ${ruleset.id} does not fit these data: ${rulesIssues.joinToString("; ") { it.message }}"
        }
    }

    private val counterById: Map<CounterId, Counter> = catalog.counters.associateBy { it.id }

    fun counter(id: CounterId): Counter? = counterById[id]

    /** The map as flat arrays for the movement search, built on first use and kept for the whole game. */
    val movementGraph: MapGraph by lazy { MapGraph(map) }

    /** When each counter of the reserve arrives, derived once from the setup and the specials in play. */
    val reinforcementSchedule: ReinforcementSchedule by lazy {
        ReinforcementSchedule.of(catalog, setup, ruleset.config.specials)
    }
}

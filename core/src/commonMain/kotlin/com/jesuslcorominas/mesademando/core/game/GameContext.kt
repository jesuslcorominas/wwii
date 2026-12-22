package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.Counter
import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.NationCatalog
import com.jesuslcorominas.mesademando.core.map.HexMap
import com.jesuslcorominas.mesademando.core.movement.MapGraph
import com.jesuslcorominas.mesademando.core.nation.BELLIGERENT_SIDES
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.reinforcement.ReinforcementSchedule
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition
import com.jesuslcorominas.mesademando.core.ruleset.RulesContextValidator
import com.jesuslcorominas.mesademando.core.setup.GameSetup
import com.jesuslcorominas.mesademando.core.setup.ScenarioMap
import com.jesuslcorominas.mesademando.core.setup.SetupMapValidator

/**
 * Everything a game is played with besides its state: the map, the catalog, the setup and the ruleset.
 * They are data and configuration, never globals, so one engine can play any theatre. What depends on the
 * scenario of the setup (playable area, turn sequence, sides that play, city conditions) is worked out here
 * once, and the rules read it here.
 *
 * Throws [IllegalArgumentException] if the setup was not written for [catalog] or does not fit [map], or
 * if the rules name nations, cities or specials these data do not have: that is a configuration error,
 * not a rule of the game.
 */
class GameContext(
    map: HexMap,
    val catalog: NationCatalog,
    val setup: GameSetup,
    val ruleset: Ruleset,
) {
    /** The whole map, as received: what the setup and the rules are checked against. */
    val fullMap: HexMap = map

    init {
        require(setup.catalogId == catalog.id) {
            "Setup ${setup.id} is written for catalog ${setup.catalogId}, not ${catalog.id}"
        }
        val issues = SetupMapValidator.validate(setup, catalog, fullMap)
        require(issues.isEmpty()) { "Setup ${setup.id} does not fit map ${fullMap.id}: ${issues.joinToString("; ")}" }
        val rulesIssues = RulesContextValidator.validate(ruleset.config, catalog, fullMap, setup)
        require(rulesIssues.isEmpty()) {
            "Ruleset ${ruleset.id} does not fit these data: ${rulesIssues.joinToString("; ") { it.message }}"
        }
    }

    /**
     * The map the game is played on: the playable area of the setup ([ScenarioMap.crop]), with the id of
     * [fullMap]. Without a region it is [fullMap] itself. Every rule reads this one, so nothing moves, is placed
     * or is taken outside the area.
     */
    val map: HexMap = ScenarioMap.crop(fullMap, setup.region)

    /** Order of turns, sides and phases of this game: the one the ruleset gives for the setup. */
    val turnSequence: TurnSequence = ruleset.turnSequenceFor(setup, catalog)

    /**
     * Sides that take part, in side order: the belligerent sides, or only those with an active nation when the
     * setup lists its nations ([GameSetup.playingSides]).
     */
    val playingSides: List<Side> =
        setup.playingSides(catalog).let { sides -> BELLIGERENT_SIDES.filter { sides == null || it in sides } }

    /** City conditions of the game: those of the scenario, which replace those of the rules, or the rules' ones. */
    val cityVictory: List<CityVictoryCondition> = setup.victory ?: ruleset.config.cityVictory.conditions

    private val counterById: Map<CounterId, Counter> = catalog.counters.associateBy { it.id }

    fun counter(id: CounterId): Counter? = counterById[id]

    /** The map as flat arrays for the movement search, built on first use and kept for the whole game. */
    val movementGraph: MapGraph by lazy { MapGraph(map) }

    /** When each counter of the reserve arrives, derived once from the setup and the specials in play. */
    val reinforcementSchedule: ReinforcementSchedule by lazy {
        ReinforcementSchedule.of(catalog, setup, ruleset.config.specials)
    }
}

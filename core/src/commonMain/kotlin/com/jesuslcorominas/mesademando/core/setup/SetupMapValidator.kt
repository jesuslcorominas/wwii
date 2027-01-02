package com.jesuslcorominas.mesademando.core.setup

import com.jesuslcorominas.mesademando.core.catalog.NationCatalog
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexMap
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side

/** A mismatch between a setup and the map it is played on. */
sealed class SetupMapIssue {
    abstract val message: String

    override fun toString(): String = message

    data class UnknownTerritory(
        val nation: NationId,
        val territory: TerritoryId,
    ) : SetupMapIssue() {
        override val message get() = "Deployment of $nation references unknown territory $territory"
    }

    /** A nation deploys in a territory of a nation that does not start on its side (or of another neutral). */
    data class TerritoryOfAnotherSide(
        val nation: NationId,
        val territory: TerritoryId,
        val owner: NationId,
    ) : SetupMapIssue() {
        override val message get() = "Nation $nation deploys in $territory, which belongs to $owner of another side"
    }

    data class NoCoast(
        val nation: NationId,
        val territory: TerritoryId,
    ) : SetupMapIssue() {
        override val message get() = "Nation $nation deploys naval counters in $territory, which has no coast"
    }

    /** [where] (a special, `cityOwners` or `victory`) refers to a city id that the map does not have. */
    data class UnknownCity(
        val where: String,
        val cityId: String,
    ) : SetupMapIssue() {
        override val message get() = "City $cityId of $where is not on the map"
    }

    data class UnknownRegionTerritory(
        val territory: TerritoryId,
    ) : SetupMapIssue() {
        override val message get() = "Region territory $territory is not on the map"
    }

    data class DuplicateRegionTerritory(
        val territory: TerritoryId,
    ) : SetupMapIssue() {
        override val message get() = "Region territory $territory is listed more than once"
    }

    /**
     * A territory of the playable area (the region or, without one, the whole map) belongs to a nation that does
     * not take part: its cities would start with that nation, and entering it would bring the nation into the
     * war. A scenario that leaves nations of the map out declares a region without their territories.
     */
    data class InactiveNationTerritory(
        val territory: TerritoryId,
        val nation: NationId,
    ) : SetupMapIssue() {
        override val message get() =
            "Territory $territory of the playable area belongs to $nation, which is not an active nation"
    }

    data class DeploymentOutsideRegion(
        val nation: NationId,
        val territory: TerritoryId,
    ) : SetupMapIssue() {
        override val message get() = "Nation $nation deploys in $territory, which is outside the region"
    }

    /** [where] (a special, `cityOwners` or `victory`) refers to a city outside the region. */
    data class CityOutsideRegion(
        val where: String,
        val cityId: String,
    ) : SetupMapIssue() {
        override val message get() = "City $cityId of $where is outside the region"
    }

    data class NoAirport(
        val nation: NationId,
        val territory: TerritoryId,
    ) : SetupMapIssue() {
        override val message get() = "Nation $nation deploys air counters in $territory, which has no airport"
    }
}

/**
 * Checks that a setup fits a map: every deployment territory exists and belongs to a nation of the
 * same starting side, naval counters go to territories with coast and air counters to territories
 * with an airport, and every city a special reinforcement refers to exists on the map.
 *
 * For a scenario, it also checks that the territories of the region exist and do not repeat, that the
 * deployment and every city the setup names (specials, starting owners, victory) are inside the region,
 * and that the cities of the starting owners and of the victory exist. Sides are those the nations start
 * the scenario with, and a territory also counts as of a side when the scenario gives all its cities to
 * nations of that side.
 *
 * The setup is valid against its catalog on its own; this is the cross check a game or scenario
 * runs before using setup, catalog and map together.
 */
object SetupMapValidator {
    fun validate(
        setup: GameSetup,
        catalog: NationCatalog,
        map: HexMap,
    ): List<SetupMapIssue> {
        val issues = (regionIssues(setup, map) + inactiveTerritories(setup, map)).toMutableList()
        for (deployment in setup.deployment) {
            val nation = deployment.nation
            val territory = map.territory(deployment.territory)
            if (territory == null) {
                issues += SetupMapIssue.UnknownTerritory(nation, deployment.territory)
                continue
            }
            if (!setup.inRegion(territory.id)) issues += SetupMapIssue.DeploymentOutsideRegion(nation, territory.id)
            val ownSide = setup.startingSideOf(nation, catalog)
            val ownerSide = setup.startingSideOf(territory.nation, catalog)
            // Neutrals are nobody's allies: a neutral only deploys in its own territories, whoever holds them.
            val foreign =
                ownSide != null &&
                    ownerSide != null &&
                    (ownSide != ownerSide || (ownSide == Side.NEUTRAL && nation != territory.nation)) &&
                    (ownSide == Side.NEUTRAL || !heldBy(ownSide, territory.id, setup, catalog, map))
            if (foreign) {
                issues += SetupMapIssue.TerritoryOfAnotherSide(nation, territory.id, territory.nation)
            }
            val coords = map.hexesOf(territory.id)
            if (deployment.counts.naval > 0 && coords.none { map.isCoastal(it) }) {
                issues += SetupMapIssue.NoCoast(nation, territory.id)
            }
            if (deployment.counts.air > 0 && coords.none { map.hex(it)?.hasAirport == true }) {
                issues += SetupMapIssue.NoAirport(nation, territory.id)
            }
        }
        val cities =
            setup.specials.map { "special ${it.id}" to citiesOf(it.effect) } +
                (CITY_OWNERS to setup.initialCityOwners.keys.map { it.value }) +
                (VICTORY to setup.victory.orEmpty().flatMap { condition -> condition.cities.map { it.value } })
        for ((where, ids) in cities) {
            for (id in ids.distinct()) {
                val hex = map.cityHex(CityId(id))
                if (hex == null) {
                    issues += SetupMapIssue.UnknownCity(where, id)
                } else if (setup.region != null && map.territoryAt(hex)?.let { setup.inRegion(it.id) } != true) {
                    issues += SetupMapIssue.CityOutsideRegion(where, id)
                }
            }
        }
        return issues
    }

    private const val CITY_OWNERS = "cityOwners"
    private const val VICTORY = "victory"

    private fun regionIssues(
        setup: GameSetup,
        map: HexMap,
    ): List<SetupMapIssue> {
        val region = setup.region ?: return emptyList()
        val repeated =
            region
                .groupingBy { it }
                .eachCount()
                .filterValues { it > 1 }
                .keys
                .map { SetupMapIssue.DuplicateRegionTerritory(it) }
        val unknown =
            region
                .distinct()
                .filterNot(map.territoryIds()::contains)
                .map { SetupMapIssue.UnknownRegionTerritory(it) }
        return repeated + unknown
    }

    /** Territories of the playable area whose nation does not take part. Without a list of nations, none. */
    private fun inactiveTerritories(
        setup: GameSetup,
        map: HexMap,
    ): List<SetupMapIssue> {
        if (setup.activeNations == null) return emptyList()
        val area = setup.region?.distinct()?.mapNotNull { map.territory(it) } ?: map.territories
        return area
            .filterNot { setup.isActive(it.nation) }
            .map { SetupMapIssue.InactiveNationTerritory(it.id, it.nation) }
    }

    private fun HexMap.territoryIds(): Set<TerritoryId> = territories.mapTo(mutableSetOf()) { it.id }

    /** Whether the scenario gives every city of [territory] (it has at least one) to nations of [side]. */
    private fun heldBy(
        side: Side,
        territory: TerritoryId,
        setup: GameSetup,
        catalog: NationCatalog,
        map: HexMap,
    ): Boolean {
        val cities = map.hexesOf(territory).mapNotNull { map.hex(it)?.city?.id }
        return cities.isNotEmpty() &&
            cities.all { city -> setup.initialCityOwners[city]?.let { setup.startingSideOf(it, catalog) } == side }
    }

    private fun citiesOf(effect: SpecialEffect): List<String> =
        when (effect) {
            is SpecialEffect.KeyCityBonus -> effect.bonuses.map { it.condition.cityId }
            is SpecialEffect.JoinSide -> listOfNotNull((effect.condition as? SpecialCondition.ControlsCity)?.cityId)
            is SpecialEffect.DeferredEntry, is SpecialEffect.Volunteers -> emptyList()
        }
}

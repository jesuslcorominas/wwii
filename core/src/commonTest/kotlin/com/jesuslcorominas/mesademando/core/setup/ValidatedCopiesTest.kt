package com.jesuslcorominas.mesademando.core.setup

import com.jesuslcorominas.mesademando.core.catalog.CounterEntry
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.catalog.NationCatalog
import com.jesuslcorominas.mesademando.core.catalog.TestCatalogs
import com.jesuslcorominas.mesademando.core.map.HexMap
import com.jesuslcorominas.mesademando.core.map.TestMaps
import kotlin.test.Test
import kotlin.test.assertEquals

/** `build` keeps copies of what it validated: changing the caller's lists afterwards changes nothing. */
class ValidatedCopiesTest {
    @Test
    fun aMapKeepsItsOwnTerritoriesAndHexes() {
        val valid = TestMaps.valid()
        val territories = valid.territories.toMutableList()
        val hexes = valid.hexes.toMutableList()
        val map = HexMap.build(valid.id, valid.name, territories, hexes)
        val territory = territories.first()
        territories.clear()
        hexes.clear()

        assertEquals(valid.territories, map.territories)
        assertEquals(territory, map.territory(territory.id))
        assertEquals(valid.hexes.toList(), map.hexes.toList())
    }

    @Test
    fun aCatalogKeepsItsOwnNationsAndEntries() {
        val valid = TestCatalogs.withUnplacedNeutral()
        val nations = valid.nations.toMutableList()
        val entries = valid.entries.toMutableList()
        val joins = nations.first { it.joinsWhenAttacked.isNotEmpty() }
        val mutableJoins = joins.joinsWhenAttacked.toMutableMap()
        nations[nations.indexOf(joins)] = joins.copy(joinsWhenAttacked = mutableJoins)
        val catalog = NationCatalog.build(valid.id, valid.name, nations, entries)
        val total = catalog.totalCounters
        nations.clear()
        entries[0] = CounterEntry(entries[0].nation, CounterType.LAND, -5)
        mutableJoins.clear()

        assertEquals(valid.nations, catalog.nations)
        assertEquals(valid.entries, catalog.entries)
        assertEquals(total, catalog.counters.size)
        assertEquals(joins.joinsWhenAttacked, catalog.nation(joins.id)?.joinsWhenAttacked)
    }

    @Test
    fun aSetupKeepsItsOwnDeploymentReinforcementsAndSpecials() {
        val catalog = TestCatalogs.valid()
        val valid = TestSetups.valid()
        val deployment = valid.deployment.toMutableList()
        val reinforcements = valid.reinforcements.toMutableList()
        val specials = valid.specials.toMutableList()
        val late = specials.indexOfFirst { it.effect is SpecialEffect.DeferredEntry }
        val lateEffect = specials[late].effect as SpecialEffect.DeferredEntry
        val deferred = lateEffect.nations.toMutableList()
        specials[late] = specials[late].copy(effect = lateEffect.copy(nations = deferred))
        val setup =
            GameSetup.build(
                valid.id,
                valid.name,
                valid.catalogId,
                valid.lastTurn,
                deployment,
                reinforcements,
                specials,
                catalog,
                valid.calendar,
            )
        val nation = deployment.first().nation
        val deployed = setup.deployedCountOf(nation)
        // Deploying far more than the catalog has: would have been rejected by validation.
        deployment += Deployment(nation, deployment.first().territory, CounterCounts(land = 999))
        reinforcements.clear()
        specials.clear()
        deferred.clear()

        assertEquals(valid.deployment, setup.deployment)
        assertEquals(deployed, setup.deployedCountOf(nation))
        assertEquals(valid.reinforcements, setup.reinforcements)
        assertEquals(valid.specials, setup.specials)
        assertEquals(lateEffect, setup.specials[late].effect)
    }
}

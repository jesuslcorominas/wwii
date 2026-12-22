package com.jesuslcorominas.mesademando.core.setup

import com.jesuslcorominas.mesademando.core.catalog.TestCatalogs
import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.map.TestMaps
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition
import kotlin.test.Test
import kotlin.test.assertEquals

/** The scenario fields of a setup checked against the map. */
class ScenarioMapValidatorTest {
    private val base = TestSetups.valid()
    private val catalog = TestCatalogs.valid()
    private val map = TestMaps.valid()
    private val aa = NationId("AA")
    private val bb = NationId("BB")
    private val territoryAa = TerritoryId("AA")
    private val territoryBb = TerritoryId("BB")
    private val colony = TerritoryId("BC")

    /** The base deployment with one land counter of AA moved to [territory]: the catalog has no spare one. */
    private fun withAlfaIn(territory: TerritoryId): List<Deployment> =
        base.deployment.map {
            if (it.nation ==
                aa
            ) {
                it.copy(counts = it.counts.copy(land = it.counts.land - 1))
            } else {
                it
            }
        } +
            Deployment(aa, territory, CounterCounts(land = 1))

    private fun issuesOf(
        region: List<TerritoryId>? = null,
        initialCityOwners: Map<CityId, NationId> = emptyMap(),
        initialStatus: Map<NationId, StartingStatus> = emptyMap(),
        victory: List<CityVictoryCondition>? = null,
        deployment: List<Deployment> = base.deployment,
        specials: List<SpecialReinforcement> = base.specials,
    ): List<SetupMapIssue> {
        val setup =
            GameSetup.build(
                base.id,
                base.name,
                base.catalogId,
                base.lastTurn,
                deployment,
                base.reinforcements,
                specials,
                catalog,
                region = region,
                initialCityOwners = initialCityOwners,
                initialStatus = initialStatus,
                victory = victory,
            )
        return SetupMapValidator.validate(setup, catalog, map)
    }

    @Test
    fun regionTerritoriesExistAndDoNotRepeat() {
        assertEquals(
            listOf<SetupMapIssue>(
                SetupMapIssue.DuplicateRegionTerritory(territoryAa),
                SetupMapIssue.UnknownRegionTerritory(TerritoryId("ZZ")),
            ),
            issuesOf(region = listOf(territoryAa, territoryAa, TerritoryId("ZZ"), territoryBb, colony)),
        )
    }

    @Test
    fun theRegionHasOnlyTerritoriesOfActiveNations() {
        fun issuesWith(
            active: List<NationId>,
            region: List<TerritoryId>? = listOf(territoryAa, territoryBb, colony),
        ): List<SetupMapIssue> {
            val setup =
                GameSetup.build(
                    base.id,
                    base.name,
                    base.catalogId,
                    base.lastTurn,
                    base.deployment.filter { it.nation in active },
                    emptyList(),
                    emptyList(),
                    catalog,
                    region = region,
                    activeNations = active,
                )
            return SetupMapValidator.validate(setup, catalog, map)
        }

        // Without Bravo, its homeland and its colony would start as Bravo's and bring it into the war.
        assertEquals(
            listOf<SetupMapIssue>(
                SetupMapIssue.InactiveNationTerritory(territoryBb, bb),
                SetupMapIssue.InactiveNationTerritory(colony, bb),
            ),
            issuesWith(listOf(aa)),
        )
        assertEquals(emptyList(), issuesWith(listOf(aa, bb)))
        assertEquals(emptyList(), issuesWith(listOf(aa), region = listOf(territoryAa)))
    }

    @Test
    fun withoutRegionTheWholeMapHasOnlyTerritoriesOfActiveNations() {
        val setup =
            GameSetup.build(
                base.id,
                base.name,
                base.catalogId,
                base.lastTurn,
                base.deployment.filter { it.nation == aa },
                emptyList(),
                emptyList(),
                catalog,
                activeNations = listOf(aa),
            )

        // Leaving Bravo out without a region keeps its territories in play: the scenario has to declare a region.
        assertEquals(
            listOf<SetupMapIssue>(
                SetupMapIssue.InactiveNationTerritory(territoryBb, bb),
                SetupMapIssue.InactiveNationTerritory(colony, bb),
            ),
            SetupMapValidator.validate(setup, catalog, map),
        )
        // The campaign lists no nations: every nation takes part and nothing is checked.
        assertEquals(emptyList(), SetupMapValidator.validate(base, catalog, map))
    }

    @Test
    fun deploymentsAndCitiesStayInTheRegion() {
        // Without the colony: BB deploys there, and the special that makes BB join names its town.
        assertEquals(
            listOf<SetupMapIssue>(
                SetupMapIssue.DeploymentOutsideRegion(bb, colony),
                SetupMapIssue.CityOutsideRegion("special bravo-joins-axis", "colony-town"),
                SetupMapIssue.CityOutsideRegion("cityOwners", "colony-town"),
                SetupMapIssue.CityOutsideRegion("victory", "colony-town"),
            ),
            issuesOf(
                region = listOf(territoryAa, territoryBb),
                initialCityOwners = mapOf(CityId("colony-town") to aa),
                victory = listOf(CityVictoryCondition.HoldAll(listOf(CityId("bravo-city"), CityId("colony-town")))),
            ),
        )
    }

    @Test
    fun scenarioCitiesExistOnTheMap() {
        assertEquals(
            listOf<SetupMapIssue>(
                SetupMapIssue.UnknownCity("cityOwners", "atlantis"),
                SetupMapIssue.UnknownCity("victory", "nowhere"),
            ),
            issuesOf(
                initialCityOwners = mapOf(CityId("atlantis") to aa),
                victory = listOf(CityVictoryCondition.HoldAtLeastAtEnd(listOf(CityId("nowhere")), 1)),
            ),
        )
    }

    @Test
    fun aNationDeploysWhereItsSideHoldsEveryCity() {
        // AA deploys in the colony of BB, whose only city starts in the hands of AA.
        val deployment = withAlfaIn(colony)

        assertEquals(
            emptyList(),
            issuesOf(
                deployment = deployment,
                initialCityOwners =
                    mapOf(
                        CityId("colony-town") to aa,
                    ),
            ),
        )
        assertEquals(
            listOf<SetupMapIssue>(SetupMapIssue.TerritoryOfAnotherSide(aa, colony, bb)),
            issuesOf(deployment = deployment),
        )
    }

    @Test
    fun territoriesOfANationThatChangedSideCountForItsNewSide() {
        // BB starts on the Axis: AA can deploy in its homeland. Its specials would move it to the side it
        // already has, so they are left out.
        val deployment = withAlfaIn(territoryBb)

        assertEquals(
            emptyList(),
            issuesOf(
                deployment = deployment,
                initialStatus = mapOf(bb to StartingStatus(Side.AXIS, atWar = true)),
                specials = base.specials.filter { it.id == SpecialId("key-cities") },
            ),
        )
    }

    @Test
    fun aNeutralOnlyDeploysInItsOwnTerritoriesWhoeverHoldsThem() {
        // Two neutrals: AA deploys in BB, whose cities the scenario gives to AA. Neutrals are nobody's
        // allies, so the cities do not make the territory AA's.
        val neutrals =
            CatalogJson.decode(
                """
                {
                  "formatVersion": 2, "id": "test-small", "name": "Neutrals",
                  "nations": [
                    { "id": "AA", "name": "Alfa", "role": "neutral", "side": "neutral", "joinsWhenAttacked": { "axis": "western_allies", "western_allies": "axis", "ussr": "axis" } },
                    { "id": "BB", "name": "Bravo", "role": "neutral", "side": "neutral", "joinsWhenAttacked": { "axis": "western_allies", "western_allies": "axis", "ussr": "axis" } }
                  ],
                  "counters": [ { "nation": "AA", "type": "land", "count": 1 } ]
                }
                """,
            )
        val setup =
            GameSetup.build(
                "n",
                "N",
                "test-small",
                4,
                listOf(Deployment(aa, territoryBb, CounterCounts(land = 1))),
                emptyList(),
                emptyList(),
                neutrals,
                initialCityOwners = mapOf(CityId("bravo-city") to aa, CityId("bravo-port") to aa),
            )

        assertEquals(
            listOf<SetupMapIssue>(SetupMapIssue.TerritoryOfAnotherSide(aa, territoryBb, bb)),
            SetupMapValidator.validate(setup, neutrals, map),
        )
    }

    @Test
    fun everyScenarioIssueSaysWhatIsWrong() {
        assertEquals(
            listOf(
                "Region territory ZZ is not on the map",
                "Region territory AA is listed more than once",
                "Nation AA deploys in BC, which is outside the region",
                "City colony-town of victory is outside the region",
                "City nowhere of cityOwners is not on the map",
                "Territory BB of the playable area belongs to BB, which is not an active nation",
            ),
            listOf(
                SetupMapIssue.UnknownRegionTerritory(TerritoryId("ZZ")),
                SetupMapIssue.DuplicateRegionTerritory(territoryAa),
                SetupMapIssue.DeploymentOutsideRegion(aa, colony),
                SetupMapIssue.CityOutsideRegion("victory", "colony-town"),
                SetupMapIssue.UnknownCity("cityOwners", "nowhere"),
                SetupMapIssue.InactiveNationTerritory(territoryBb, bb),
            ).map { it.message },
        )
    }
}

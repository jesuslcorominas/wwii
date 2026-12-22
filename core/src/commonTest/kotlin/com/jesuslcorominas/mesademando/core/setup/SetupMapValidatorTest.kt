package com.jesuslcorominas.mesademando.core.setup

import com.jesuslcorominas.mesademando.core.catalog.NationCatalog
import com.jesuslcorominas.mesademando.core.catalog.TestCatalogs
import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.map.TestMaps
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SetupMapValidatorTest {
    private val catalog = TestCatalogs.valid()
    private val map = TestMaps.valid()
    private val aa = NationId("AA")
    private val bb = NationId("BB")

    private fun setupWith(
        deployment: List<Deployment> = TestSetups.valid().deployment,
        specials: List<SpecialReinforcement> = TestSetups.valid().specials,
        against: NationCatalog = catalog,
    ): GameSetup {
        val base = TestSetups.valid()
        return GameSetup.build(
            base.id,
            base.name,
            base.catalogId,
            base.lastTurn,
            deployment,
            base.reinforcements,
            specials,
            against,
        )
    }

    @Test
    fun testSetupFitsTestMap() {
        assertTrue(SetupMapValidator.validate(TestSetups.valid(), catalog, map).isEmpty())
    }

    @Test
    fun unknownTerritory() {
        val setup =
            setupWith(
                deployment =
                    TestSetups.valid().deployment.map {
                        if (it.nation == aa) it.copy(territory = TerritoryId("ZZ")) else it
                    },
            )
        assertEquals(
            listOf<SetupMapIssue>(SetupMapIssue.UnknownTerritory(aa, TerritoryId("ZZ"))),
            SetupMapValidator.validate(setup, catalog, map),
        )
    }

    @Test
    fun territoryOfAnotherSide() {
        val setup =
            setupWith(
                deployment =
                    listOf(
                        Deployment(aa, TerritoryId("BC"), CounterCounts(land = 1)),
                        Deployment(bb, TerritoryId("BB"), CounterCounts(land = 2)),
                    ),
            )
        assertEquals(
            listOf<SetupMapIssue>(SetupMapIssue.TerritoryOfAnotherSide(aa, TerritoryId("BC"), bb)),
            SetupMapValidator.validate(setup, catalog, map),
        )
    }

    @Test
    fun navalNeedsCoastAndAirNeedsAirport() {
        // IN is an inland possession of AA: no sea next to it and no city or airport.
        val landlocked =
            MapJson.decode(
                """
                {
                  "formatVersion": 1, "id": "inland", "name": "Inland",
                  "territories": [
                    { "id": "AA", "nation": "AA", "kind": "homeland", "name": "Alfa" },
                    { "id": "IN", "nation": "AA", "kind": "possession", "name": "Inland" },
                    { "id": "BB", "nation": "BB", "kind": "homeland", "name": "Bravo" }
                  ],
                  "hexes": [
                    { "q": 0, "r": 0, "terrain": "land", "territory": "AA" },
                    { "q": 1, "r": 0, "terrain": "land", "territory": "IN" },
                    { "q": 2, "r": 0, "terrain": "land", "territory": "AA" },
                    { "q": 0, "r": 1, "terrain": "land", "territory": "AA" },
                    { "q": 1, "r": 1, "terrain": "land", "territory": "AA" },
                    { "q": 3, "r": 0, "terrain": "land", "territory": "BB" },
                    { "q": 4, "r": 0, "terrain": "sea" }
                  ]
                }
                """,
            )
        // Same catalog, but AA also has one naval counter.
        val withNavy =
            CatalogJson.decode(
                TestCatalogs.VALID.replace(
                    """{ "nation": "AA", "type": "air", "count": 1 },""",
                    """{ "nation": "AA", "type": "air", "count": 1 },
                    { "nation": "AA", "type": "naval", "count": 1 },""",
                ),
            )
        val setup =
            setupWith(
                deployment =
                    listOf(
                        Deployment(aa, TerritoryId("IN"), CounterCounts(land = 1, naval = 1, air = 1)),
                        Deployment(bb, TerritoryId("BB"), CounterCounts(land = 2)),
                    ),
                // The landlocked map has no cities for the specials.
                specials = emptyList(),
                against = withNavy,
            )
        assertEquals(
            listOf<SetupMapIssue>(
                SetupMapIssue.NoCoast(aa, TerritoryId("IN")),
                SetupMapIssue.NoAirport(aa, TerritoryId("IN")),
            ),
            SetupMapValidator.validate(setup, withNavy, landlocked),
        )
    }

    @Test
    fun specialsReferToCitiesOfTheMap() {
        val unknown =
            SpecialReinforcement(
                SpecialId("lost-city"),
                "Lost city",
                SpecialEffect.KeyCityBonus(
                    listOf(
                        CityBonus(SpecialCondition.ControlsCity(Side.AXIS, "atlantis"), aa, CounterCounts(land = 1)),
                    ),
                ),
            )
        val joins =
            SpecialReinforcement(
                SpecialId("joins"),
                "Joins",
                SpecialEffect.JoinSide(bb, Side.AXIS, SpecialCondition.ControlsCity(Side.AXIS, "nowhere")),
            )
        val setup = setupWith(specials = listOf(unknown, joins))
        assertEquals(
            listOf<SetupMapIssue>(
                SetupMapIssue.UnknownCity("special lost-city", "atlantis"),
                SetupMapIssue.UnknownCity("special joins", "nowhere"),
            ),
            SetupMapValidator.validate(setup, catalog, map),
        )
    }

    @Test
    fun neutralsOnlyDeployInTheirOwnTerritories() {
        // Two neutrals, each with its own country on a tiny map.
        val neutrals =
            CatalogJson.decode(
                """
                {
                  "formatVersion": 2, "id": "test-small", "name": "Neutrals",
                  "nations": [
                    { "id": "AA", "name": "Alfa", "role": "neutral", "side": "neutral", "joinsWhenAttacked": { "axis": "western_allies", "western_allies": "axis", "ussr": "axis" } },
                    { "id": "BB", "name": "Bravo", "role": "neutral", "side": "neutral", "joinsWhenAttacked": { "axis": "western_allies", "western_allies": "axis", "ussr": "axis" } }
                  ],
                  "counters": [ { "nation": "AA", "type": "land", "count": 2 } ]
                }
                """,
            )
        val setup =
            GameSetup.build(
                "n",
                "N",
                "test-small",
                4,
                listOf(
                    Deployment(aa, TerritoryId("AA"), CounterCounts(land = 1)),
                    Deployment(aa, TerritoryId("BB"), CounterCounts(land = 1)),
                ),
                emptyList(),
                emptyList(),
                neutrals,
            )
        assertEquals(
            listOf<SetupMapIssue>(SetupMapIssue.TerritoryOfAnotherSide(aa, TerritoryId("BB"), bb)),
            SetupMapValidator.validate(setup, neutrals, map),
        )
    }
}

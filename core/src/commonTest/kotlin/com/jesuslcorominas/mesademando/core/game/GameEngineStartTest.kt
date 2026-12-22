package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.Nation
import com.jesuslcorominas.mesademando.core.catalog.TestCatalogs
import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.TestGames.AA_A1
import com.jesuslcorominas.mesademando.core.game.TestGames.AA_L1
import com.jesuslcorominas.mesademando.core.game.TestGames.AA_L2
import com.jesuslcorominas.mesademando.core.game.TestGames.AA_L3
import com.jesuslcorominas.mesademando.core.game.TestGames.BB_L1
import com.jesuslcorominas.mesademando.core.game.TestGames.BB_L2
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.map.TestMaps
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.setup.TestSetups
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameEngineStartTest {
    private val state = TestGames.engine().start(seed = 42)

    @Test
    fun referencesItsDataByIdAndKeepsTheSeed() {
        assertEquals("test-small", state.mapId)
        assertEquals("test-small", state.catalogId)
        assertEquals("test-small", state.setupId)
        assertEquals(RulesetId("test"), state.rulesetId)
        assertEquals(TestRuleset.config, state.rules)
        assertEquals(42L, state.seed)
        assertEquals(RngState.seeded(42), state.rng)
    }

    @Test
    fun startsWhereTheTurnSequenceSays() {
        assertEquals(TurnPosition(0, Side.AXIS, TestRuleset.DEPLOYMENT), state.position)
    }

    @Test
    fun deployedCountersWaitInTheirTerritoryAndTheRestAreInReserve() {
        val aa = CounterLocation.PendingDeployment(TerritoryId("AA"))

        assertEquals(aa, state.locationOf(AA_L1))
        assertEquals(aa, state.locationOf(AA_L2))
        assertEquals(aa, state.locationOf(AA_A1))
        assertEquals(CounterLocation.Reserve, state.locationOf(AA_L3))
        assertEquals(CounterLocation.PendingDeployment(TerritoryId("BB")), state.locationOf(BB_L1))
        assertEquals(CounterLocation.PendingDeployment(TerritoryId("BC")), state.locationOf(BB_L2))
        for (id in listOf("CC-L01", "CC-N01", "CC-N02")) {
            assertEquals(CounterLocation.Reserve, state.locationOf(CounterId(id)))
        }
    }

    @Test
    fun everyCounterOfTheCatalogHasALocation() {
        assertEquals(
            TestCatalogs
                .valid()
                .counters
                .map { it.id }
                .toSet(),
            state.counters.keys,
        )
    }

    @Test
    fun citiesBelongToTheNationOfTheirTerritory() {
        assertEquals(
            mapOf(
                CityId("alfa-city") to NationId("AA"),
                CityId("bravo-city") to NationId("BB"),
                CityId("bravo-port") to NationId("BB"),
                CityId("colony-town") to NationId("BB"),
            ),
            state.cityOwners,
        )
        assertEquals(Side.WESTERN_ALLIES, state.controllerOf(CityId("colony-town")))
    }

    @Test
    fun nationsStartOnTheirSideAndLateEntriesAreNotAtWar() {
        assertEquals(NationStatus(Side.AXIS, atWar = true), state.nations[NationId("AA")])
        assertEquals(NationStatus(Side.WESTERN_ALLIES, atWar = true), state.nations[NationId("BB")])
        assertEquals(NationStatus(Side.WESTERN_ALLIES, atWar = false), state.nations[NationId("CC")])
    }

    @Test
    fun theRulesetDecidesWhoIsAtWar() {
        val peaceful =
            object : Ruleset by TestRuleset {
                override fun atWarAtStart(nation: Nation) = false
            }

        val start = TestGames.engine(peaceful).start(1)

        assertFalse(start.nations.values.any { it.atWar })
    }

    @Test
    fun sameDataAndSeedGiveTheSameState() {
        assertEquals(state, TestGames.engine().start(seed = 42))
        assertTrue(state != TestGames.engine().start(seed = 43))
    }

    @Test
    fun contextRejectsASetupOfAnotherCatalog() {
        val otherCatalog = CatalogJson.decode(TestCatalogs.VALID.replace("\"id\": \"test-small\"", "\"id\": \"other\""))
        val otherSetup = TestSetups.VALID.replace("\"catalog\": \"test-small\"", "\"catalog\": \"other\"")
        val setup = SetupJson.decode(otherSetup, otherCatalog)

        assertFailsWith<IllegalArgumentException> {
            GameContext(TestMaps.valid(), TestCatalogs.valid(), setup, TestRuleset)
        }
    }
}

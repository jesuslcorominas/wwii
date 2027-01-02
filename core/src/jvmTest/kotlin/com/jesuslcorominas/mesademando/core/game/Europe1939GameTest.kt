package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.catalog.NationCatalog
import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexMap
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.mesademando.core.setup.CounterCounts
import com.jesuslcorominas.mesademando.core.setup.GameSetup
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Initial state of the real Europe 1939 campaign, built from the files in `data/`. */
class Europe1939GameTest {
    private val dataDir: File by lazy {
        File(requireNotNull(System.getProperty("wwii.dataDir")) { "wwii.dataDir is not set" })
    }

    private val map: HexMap by lazy { MapJson.decode(File(dataDir, "maps/europe-1939.json").readText()) }

    private val catalog: NationCatalog by lazy {
        CatalogJson.decode(File(dataDir, "catalogs/europe-1939.json").readText())
    }

    private val setup: GameSetup by lazy {
        SetupJson.decode(File(dataDir, "setup/europe-1939.json").readText(), catalog)
    }

    /** Any ruleset will do for the initial state: deployment first, then a fixed order of sides. */
    private val ruleset =
        object : Ruleset {
            override val id = RulesetId("europe-test")
            override val config = Europe1939Rulesets.classic.config
            override val turnSequence =
                FixedTurnSequence(
                    sides = listOf(Side.AXIS, Side.WESTERN_ALLIES, Side.USSR),
                    phases = listOf(PhaseId("movement")),
                    deploymentPhase = PhaseId("deployment"),
                )
        }

    private val state: GameState by lazy { GameEngine(GameContext(map, catalog, setup, ruleset)).start(seed = 1939) }

    @Test
    fun everyCounterOfTheCatalogHasALocation() {
        assertEquals(catalog.counters.size, state.counters.size)
        assertEquals(catalog.counters.map { it.id }.toSet(), state.counters.keys)
    }

    @Test
    fun pendingCountersMatchTheDeploymentOfEachTerritory() {
        val pending =
            state.counters.entries
                .mapNotNull { (id, location) ->
                    (location as? CounterLocation.PendingDeployment)?.let {
                        catalog.counters.first { c -> c.id == id } to
                            it.territory
                    }
                }.groupBy({ (counter, territory) -> counter.nation to territory }, { (counter, _) -> counter.type })

        for (deployment in setup.deployment) {
            val types = pending[deployment.nation to deployment.territory].orEmpty()
            val counts =
                CounterCounts(
                    land = types.count { it == CounterType.LAND },
                    naval = types.count { it == CounterType.NAVAL },
                    air = types.count { it == CounterType.AIR },
                )
            assertEquals(deployment.counts, counts, "${deployment.nation} in ${deployment.territory}")
        }
        assertEquals(setup.deployment.sumOf { it.counts.total }, pending.values.sumOf { it.size })
    }

    @Test
    fun everyCityHasAnOwner() {
        assertEquals(278, state.cityOwners.size)
        assertEquals(NationId("DEU"), state.ownerOf(CityId("berlin")))
        assertEquals(Side.WESTERN_ALLIES, state.controllerOf(CityId("suez")))
        assertEquals(Side.USSR, state.controllerOf(CityId("moscow")))
    }

    @Test
    fun neutralsAndTheUnitedStatesStartOutOfTheWar() {
        assertTrue(state.isAtWar(NationId("DEU")))
        assertTrue(!state.isAtWar(NationId("ESP")))
        assertTrue(!state.isAtWar(NationId("USA")))
    }

    @Test
    fun jsonRoundTrip() {
        assertEquals(state, GameJson.decodeState(GameJson.encodeState(state)))
    }
}

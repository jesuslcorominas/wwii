package com.jesuslcorominas.mesademando.core.conquest

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.AA
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.ALFA
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.BB
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.BRAVO_A
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.BRAVO_B
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.BRAVO_C
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.BRAVO_CITIES
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.COLONY
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.COL_A
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.COL_B
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.EMPTY
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.HOME
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.ISLAND
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.ISLE
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.NEUTRIA
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.NN
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.RED
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.RR
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.context
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.hexOf
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.land
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.state
import com.jesuslcorominas.mesademando.core.diplomacy.Diplomacy
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.CityCaptureRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConquestTest {
    private val occupied = context(CityCaptureRule.OCCUPIED_AT_END_OF_TURN)
    private val encircled = context(CityCaptureRule.OCCUPIED_OR_ENCIRCLED)

    private fun end(
        context: GameContext,
        state: GameState,
    ): ActionResult.Applied = Conquest.endOfTurn(context, state)

    private fun allTakenBut(spared: CityId? = null) = BRAVO_CITIES.filter { it != spared }.associateWith { AA }

    // Taking a city

    @Test
    fun anOccupiedEnemyCityIsTakenWithBothRules() {
        for (context in listOf(occupied, encircled)) {
            val result = end(context, state(context, mapOf(land(AA, 1) to hexOf(BRAVO_A))))

            assertEquals(listOf(ConquestEvent.CityCaptured(BRAVO_A, BB, AA)), result.events)
            assertEquals(AA, result.state.ownerOf(BRAVO_A))
            assertEquals(TerritoryStatus.INVADED, Conquest.statusOf(context, result.state, HOME))
        }
    }

    @Test
    fun nothingChangesWithoutCounters() {
        val state = state(occupied, emptyMap())

        val result = end(occupied, state)

        assertEquals(state, result.state)
        assertTrue(result.events.isEmpty())
    }

    @Test
    fun onlyTheActiveSideTakesCities() {
        val state = state(occupied, mapOf(land(AA, 1) to hexOf(BRAVO_A)), side = Side.WESTERN_ALLIES)

        val result = end(occupied, state)

        assertTrue(result.events.isEmpty())
        assertEquals(BB, result.state.ownerOf(BRAVO_A))
    }

    @Test
    fun aCounterOfAnAlliedSideDoesNotTakeTheCity() {
        val state = state(occupied, mapOf(land(RR, 1) to hexOf(BRAVO_A)), side = Side.USSR)

        val result = end(occupied, state)

        assertTrue(result.events.isEmpty())
        assertEquals(BB, result.state.ownerOf(BRAVO_A))
    }

    @Test
    fun aNeutralCityIsOnlyTakenOnceTheNeutralIsAtWar() {
        val placed = state(occupied, mapOf(land(AA, 1) to hexOf(NEUTRIA)))

        assertTrue(end(occupied, placed).events.isEmpty(), "a neutral out of the war is not taken")

        // Entering the territory is an aggression: only through the diplomacy does the city become enemy.
        val entered = Diplomacy.entry(occupied, placed, AA, hexOf(NEUTRIA)) as ActionResult.Applied
        val result = end(occupied, entered.state)

        assertEquals(
            listOf(
                ConquestEvent.CityCaptured(NEUTRIA, NN, AA),
                ConquestEvent.TerritoryConquered(TerritoryId("NN"), NN),
                ConquestEvent.NationConquered(NN),
            ),
            result.events,
        )
    }

    // Encirclement

    private val aroundBravoB =
        listOf(HexCoord(4, 2), HexCoord(6, 2), HexCoord(5, 1), HexCoord(6, 1))

    private fun around(hexes: List<HexCoord>) = hexes.mapIndexed { index, hex -> land(AA, index + 1) to hex }.toMap()

    @Test
    fun aCoastalCityEncircledByLandFallsOnlyWithTheEncirclementRule() {
        val captured = end(encircled, state(encircled, around(aroundBravoB)))
        assertEquals(listOf(ConquestEvent.CityCaptured(BRAVO_B, BB, AA)), captured.events)

        val notCaptured = end(occupied, state(occupied, around(aroundBravoB)))
        assertTrue(notCaptured.events.isEmpty())
    }

    @Test
    fun anEncircledCityWithADefenderDoesNotFall() {
        val placed = around(aroundBravoB) + (land(BB, 1) to hexOf(BRAVO_B))

        val result = end(encircled, state(encircled, placed))

        assertTrue(result.events.isEmpty())
        assertEquals(CounterLocation.OnMap(hexOf(BRAVO_B)), result.state.locationOf(land(BB, 1)))
    }

    @Test
    fun anAlliedDefenderAlsoHoldsAnEncircledCity() {
        val placed = around(aroundBravoB) + (land(RR, 1) to hexOf(BRAVO_B))

        assertTrue(end(encircled, state(encircled, placed)).events.isEmpty())
    }

    @Test
    fun oneFreeLandNeighbourBreaksTheEncirclement() {
        val result = end(encircled, state(encircled, around(aroundBravoB.drop(1))))

        assertTrue(result.events.isEmpty())
    }

    @Test
    fun aCityWithoutLandNeighboursCannotBeEncircled() {
        val state = state(encircled, around(aroundBravoB))

        val result = end(encircled, state)

        assertEquals(BB, result.state.ownerOf(ISLE))
    }

    // Liberation and recapture

    @Test
    fun aCityRetakenByAnAlliedSideGoesBackToItsNation() {
        val state =
            state(occupied, mapOf(land(RR, 1) to hexOf(BRAVO_A)), side = Side.USSR, owners = mapOf(BRAVO_A to AA))

        val result = end(occupied, state)

        assertEquals(listOf(ConquestEvent.CityCaptured(BRAVO_A, AA, BB)), result.events)
        assertEquals(BB, result.state.ownerOf(BRAVO_A))
    }

    @Test
    fun aCityHeldByAnotherNationGoesToTheEnemyThatTakesIt() {
        // Red holds a city of Bravo's colony; Alfa, an enemy of Bravo, takes it for itself, not for Bravo.
        val state = state(occupied, mapOf(land(AA, 1) to hexOf(COL_A)), owners = mapOf(COL_A to RR))

        val result = end(occupied, state)

        assertEquals(listOf(ConquestEvent.CityCaptured(COL_A, RR, AA)), result.events)
        assertEquals(AA, result.state.ownerOf(COL_A))
    }

    // Conquest and surrender

    @Test
    fun conqueringATerritorySurrendersOnlyTheLandCountersOfItsNationInIt() {
        val bravoAir = CounterId("BB-A01")
        val placed =
            mapOf(
                land(AA, 1) to hexOf(BRAVO_A),
                land(BB, 1) to HexCoord(3, 1),
                land(BB, 2) to HexCoord(1, 4),
                bravoAir to HexCoord(5, 1),
                land(RR, 1) to HexCoord(4, 2),
            )
        val state = state(occupied, placed, owners = mapOf(BRAVO_B to AA, BRAVO_C to AA))

        val result = end(occupied, state)

        assertEquals(
            listOf(
                ConquestEvent.CityCaptured(BRAVO_A, BB, AA),
                ConquestEvent.TerritoryConquered(HOME, BB),
                ConquestEvent.CountersSurrendered(HOME, listOf(land(BB, 1))),
            ),
            result.events,
        )
        assertEquals(CounterLocation.Eliminated, result.state.locationOf(land(BB, 1)))
        assertEquals(CounterLocation.OnMap(HexCoord(1, 4)), result.state.locationOf(land(BB, 2)), "colony")
        assertEquals(CounterLocation.OnMap(HexCoord(5, 1)), result.state.locationOf(bravoAir), "aircraft")
        assertEquals(CounterLocation.OnMap(HexCoord(4, 2)), result.state.locationOf(land(RR, 1)), "ally")
        assertEquals(TerritoryStatus.CONQUERED, Conquest.statusOf(occupied, result.state, HOME))
        assertEquals(TerritoryStatus.FREE, Conquest.statusOf(occupied, result.state, COLONY))
        assertFalse(Conquest.isConquered(occupied, result.state, BB), "the colonies still stand")
    }

    @Test
    fun aConquestWithoutCountersInTheTerritoryHasNoSurrender() {
        val state = state(occupied, mapOf(land(AA, 1) to hexOf(BRAVO_A)), owners = mapOf(BRAVO_B to AA, BRAVO_C to AA))

        val result = end(occupied, state)

        assertEquals(
            listOf(ConquestEvent.CityCaptured(BRAVO_A, BB, AA), ConquestEvent.TerritoryConquered(HOME, BB)),
            result.events,
        )
    }

    @Test
    fun aTerritoryOfOneCityFallsWithIt() {
        val result = end(occupied, state(occupied, mapOf(land(AA, 1) to hexOf(ISLE))))

        assertEquals(
            listOf(ConquestEvent.CityCaptured(ISLE, BB, AA), ConquestEvent.TerritoryConquered(ISLAND, BB)),
            result.events,
        )
    }

    @Test
    fun aNationFallsWithItsLastTerritoryAndALiberationBringsItBack() {
        val conquered =
            end(occupied, state(occupied, mapOf(land(AA, 1) to hexOf(ISLE)), owners = allTakenBut(ISLE)))

        assertEquals(
            listOf(
                ConquestEvent.CityCaptured(ISLE, BB, AA),
                ConquestEvent.TerritoryConquered(ISLAND, BB),
                ConquestEvent.NationConquered(BB),
            ),
            conquered.events,
        )
        assertTrue(Conquest.isConquered(occupied, conquered.state, BB))

        val back =
            conquered.state.copy(
                position = conquered.state.position.copy(side = Side.WESTERN_ALLIES),
                counters = conquered.state.counters + (land(BB, 1) to CounterLocation.OnMap(hexOf(COL_A))),
            )
        val liberated = end(occupied, back)

        assertEquals(
            listOf(
                ConquestEvent.CityCaptured(COL_A, AA, BB),
                ConquestEvent.TerritoryLiberated(COLONY, BB),
                ConquestEvent.NationLiberated(BB),
            ),
            liberated.events,
        )
        assertEquals(TerritoryStatus.INVADED, Conquest.statusOf(occupied, liberated.state, COLONY))
        assertFalse(Conquest.isConquered(occupied, liberated.state, BB))
    }

    @Test
    fun aLiberatedTerritoryConqueredAgainSurrendersAgain() {
        val owners = mapOf(BRAVO_B to AA, BRAVO_C to AA)
        val placed = mapOf(land(AA, 1) to hexOf(BRAVO_A), land(BB, 1) to HexCoord(3, 1))
        val once = end(occupied, state(occupied, placed, owners = owners + (BRAVO_A to BB)))
        assertTrue(once.events.contains(ConquestEvent.CountersSurrendered(HOME, listOf(land(BB, 1)))))

        val freed =
            end(
                occupied,
                once.state.copy(
                    position = once.state.position.copy(side = Side.WESTERN_ALLIES),
                    counters =
                        once.state.counters + (land(AA, 1) to CounterLocation.Reserve) +
                            (land(BB, 2) to CounterLocation.OnMap(hexOf(BRAVO_B))),
                ),
            )
        assertTrue(freed.events.contains(ConquestEvent.TerritoryLiberated(HOME, BB)))

        val again =
            end(
                occupied,
                freed.state.copy(
                    position = freed.state.position.copy(side = Side.AXIS),
                    counters =
                        freed.state.counters + (land(AA, 2) to CounterLocation.OnMap(hexOf(BRAVO_B))) +
                            (land(BB, 2) to CounterLocation.OnMap(HexCoord(4, 2))),
                ),
            )
        assertEquals(
            listOf(
                ConquestEvent.CityCaptured(BRAVO_B, BB, AA),
                ConquestEvent.TerritoryConquered(HOME, BB),
                ConquestEvent.CountersSurrendered(HOME, listOf(land(BB, 2))),
            ),
            again.events,
        )
        assertEquals(CounterLocation.Eliminated, again.state.locationOf(land(BB, 1)), "surrendered stay out")
    }

    // Queries

    @Test
    fun aTerritoryWithoutCitiesIsNeverConqueredNorCounted() {
        val state = state(occupied, emptyMap(), owners = allTakenBut())

        assertEquals(TerritoryStatus.FREE, Conquest.statusOf(occupied, state, EMPTY))
        assertEquals(TerritoryStatus.CONQUERED, Conquest.statusOf(occupied, state, HOME))
        assertTrue(Conquest.isConquered(occupied, state, BB), "the territory without cities does not keep it alive")
    }

    @Test
    fun aNationWithoutTerritoriesIsNeverConquered() {
        val state = state(occupied, emptyMap())

        assertFalse(Conquest.isConquered(occupied, state, NationId("USA")))
    }

    @Test
    fun citiesAreCountedBySide() {
        val state = state(occupied, emptyMap(), owners = mapOf(BRAVO_A to AA, COL_B to RR))

        val bySide = Conquest.citiesBySide(state)

        assertEquals(setOf(ALFA, BRAVO_A), bySide[Side.AXIS])
        assertEquals(setOf(BRAVO_B, BRAVO_C, COL_A, ISLE), bySide[Side.WESTERN_ALLIES])
        assertEquals(setOf(RED, COL_B), bySide[Side.USSR])
        assertEquals(setOf(NEUTRIA), bySide[Side.NEUTRAL])
        assertEquals(2, Conquest.cityCount(state, Side.AXIS))
        assertEquals(1, Conquest.cityCount(state, Side.AXIS, listOf(BRAVO_A, RED, COL_B)))
        assertEquals(2, Conquest.cityCount(state, Side.USSR, listOf(BRAVO_A, RED, COL_B)))
    }
}

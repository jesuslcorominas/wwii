package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.game.TestGames.AA_A1
import com.jesuslcorominas.mesademando.core.game.TestGames.AA_L1
import com.jesuslcorominas.mesademando.core.game.TestGames.AA_L2
import com.jesuslcorominas.mesademando.core.game.TestGames.ALFA_CITY
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GameStateTest {
    private val start = TestGames.engine().start(seed = 3)

    @Test
    fun countersAtListsTheCountersOfAHexOrderedById() {
        val state =
            start
                .withCounter(AA_L2, CounterLocation.OnMap(ALFA_CITY))
                .withCounter(AA_A1, CounterLocation.OnMap(ALFA_CITY))
                .withCounter(AA_L1, CounterLocation.OnMap(ALFA_CITY))

        assertEquals(listOf(AA_A1, AA_L1, AA_L2), state.countersAt(ALFA_CITY))
    }

    @Test
    fun countersAboardAndCountersIn() {
        val state = start.withCounter(AA_L1, CounterLocation.Aboard(AA_A1))

        assertEquals(listOf(AA_L1), state.countersAboard(AA_A1))
        assertEquals(
            listOf("AA-L03", "CC-L01", "CC-N01", "CC-N02"),
            state.countersIn(CounterLocation.Reserve).map { it.value },
        )
    }

    @Test
    fun updatesReturnANewStateAndLeaveTheOldOne() {
        val moved = start.withCounter(AA_L1, CounterLocation.Eliminated)

        assertEquals(CounterLocation.Eliminated, moved.locationOf(AA_L1))
        assertTrue(start.locationOf(AA_L1) is CounterLocation.PendingDeployment)
    }

    @Test
    fun sideOfFollowsTheCurrentStatusOfTheNation() {
        val bb = NationId("BB")
        val switched = start.withNation(bb, NationStatus(Side.AXIS, atWar = true))

        assertEquals(Side.WESTERN_ALLIES, start.sideOf(bb))
        assertEquals(Side.AXIS, switched.sideOf(bb))
        assertEquals(Side.AXIS, switched.controllerOf(CityId("colony-town")))
    }

    @Test
    fun unknownNationsHaveNoSide() {
        assertNull(start.sideOfOrNull(NationId("ZZ")))
        assertFalse(start.isAtWar(NationId("ZZ")))
        assertFailsWith<IllegalArgumentException> { start.sideOf(NationId("ZZ")) }
    }

    @Test
    fun cityOwnersChange() {
        val taken = start.withCityOwner(CityId("bravo-city"), NationId("AA"))

        assertEquals(NationId("AA"), taken.ownerOf(CityId("bravo-city")))
        assertEquals(Side.AXIS, taken.controllerOf(CityId("bravo-city")))
        assertNull(taken.ownerOf(CityId("atlantis")))
    }

    @Test
    fun positionShortcuts() {
        assertEquals(0, start.turn)
        assertEquals(Side.AXIS, start.activeSide)
        assertEquals(TestRuleset.DEPLOYMENT, start.phase)
    }

    @Test
    fun idsMustNotBeBlank() {
        assertFailsWith<IllegalArgumentException> { PhaseId(" ") }
        assertFailsWith<IllegalArgumentException> { RulesetId("") }
    }
}

package com.jesuslcorominas.mesademando.core.diplomacy

import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyWorld.AX
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyWorld.AX_HEX
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyWorld.NU
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyWorld.NU_HEX
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyWorld.NW
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyWorld.NW_HEX
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyWorld.SEA
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyWorld.SU
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyWorld.SU_HEX
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyWorld.UM
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyWorld.UM_HEX
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyWorld.US
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyWorld.WA
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyWorld.WA_HEX
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.NationStatus
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DiplomacyTest {
    private val context = DiplomacyWorld.context()
    private val initial = DiplomacyWorld.engine().start(seed = 7)

    private fun applied(result: ActionResult): ActionResult.Applied = assertIs<ActionResult.Applied>(result)

    private fun rejection(result: ActionResult) = assertIs<ActionResult.Rejected>(result).reason

    private fun GameState.atWar(nation: NationId) = withNation(nation, nations.getValue(nation).copy(atWar = true))

    @Test
    fun theStartingStateFollowsTheCatalogAndTheDelayedEntries() {
        assertEquals(NationStatus(Side.USSR, atWar = false), initial.nations[SU])
        assertEquals(NationStatus(Side.WESTERN_ALLIES, atWar = false), initial.nations[US])
        assertEquals(NationStatus(Side.USSR, atWar = true), initial.nations[UM])
        assertEquals(NationStatus(Side.NEUTRAL, atWar = false), initial.nations[NW])
    }

    @Test
    fun onlyNationsAtWarCanAttack() {
        assertTrue(Diplomacy.canAttack(initial, AX))
        assertFalse(Diplomacy.canAttack(initial, SU))
        assertFalse(Diplomacy.canAttack(initial, NW))
        assertFalse(Diplomacy.canAttack(initial, NationId("ZZ")))
    }

    @Test
    fun aNeutralAttackedByTheAxisJoinsTheSideOfItsRow() {
        val toWestern = applied(Diplomacy.aggression(context, initial, AX, NW))
        val toUssr = applied(Diplomacy.aggression(context, initial, AX, NU))

        assertEquals(NationStatus(Side.WESTERN_ALLIES, atWar = true), toWestern.state.nations[NW])
        assertEquals(
            listOf(DiplomacyEvent.NationEnteredWar(NW, Side.WESTERN_ALLIES, WarEntryCause.Attacked(AX))),
            toWestern.events,
        )
        assertEquals(NationStatus(Side.USSR, atWar = true), toUssr.state.nations[NU])
    }

    @Test
    fun aNeutralAttackedByTheAlliesJoinsTheAxis() {
        val byWestern = applied(Diplomacy.aggression(context, initial, WA, NW))
        val byUssrMinor = applied(Diplomacy.aggression(context, initial, UM, NU))

        assertEquals(NationStatus(Side.AXIS, atWar = true), byWestern.state.nations[NW])
        assertEquals(
            listOf(DiplomacyEvent.NationEnteredWar(NU, Side.AXIS, WarEntryCause.Attacked(UM))),
            byUssrMinor.events,
        )
    }

    @Test
    fun theUssrAttackedBeforeItsTurnEntersTheWar() {
        val result = applied(Diplomacy.aggression(context, initial, AX, SU))

        assertEquals(NationStatus(Side.USSR, atWar = true), result.state.nations[SU])
        assertEquals(listOf(DiplomacyEvent.NationEnteredWar(SU, Side.USSR, WarEntryCause.Attacked(AX))), result.events)
        assertTrue(Diplomacy.canAttack(result.state, SU))
    }

    @Test
    fun theUssrCannotAttackBeforeItEntersTheWar() {
        assertEquals(
            DiplomacyRejection.AggressorNotAtWar(SU),
            rejection(Diplomacy.aggression(context, initial, SU, AX)),
        )
        assertEquals(
            DiplomacyRejection.AggressorNotAtWar(SU),
            rejection(Diplomacy.aggression(context, initial, SU, NW)),
        )
    }

    @Test
    fun aNeutralCannotAttack() {
        assertEquals(
            DiplomacyRejection.AggressorNotAtWar(NW),
            rejection(Diplomacy.aggression(context, initial, NW, AX)),
        )
    }

    @Test
    fun alliesCannotAttackEachOther() {
        val ussrAtWar = initial.atWar(SU)

        assertEquals(DiplomacyRejection.NotAnEnemy(WA, SU), rejection(Diplomacy.aggression(context, ussrAtWar, WA, SU)))
        assertEquals(DiplomacyRejection.NotAnEnemy(SU, WA), rejection(Diplomacy.aggression(context, ussrAtWar, SU, WA)))
        assertEquals(DiplomacyRejection.NotAnEnemy(AX, AX), rejection(Diplomacy.aggression(context, initial, AX, AX)))
    }

    @Test
    fun theWesternAlliesCannotBringTheUssrInByAttackingIt() {
        assertEquals(DiplomacyRejection.NotAnEnemy(WA, SU), rejection(Diplomacy.aggression(context, initial, WA, SU)))
        assertEquals(initial, applied(Diplomacy.entry(context, initial, WA, SU_HEX)).state)
    }

    @Test
    fun enteringTheTerritoryOfANationOutOfTheGameIsRejected() {
        val withoutNeutral = initial.copy(nations = initial.nations - NW)

        assertEquals(
            DiplomacyRejection.UnknownNation(NW),
            rejection(Diplomacy.entry(context, withoutNeutral, AX, NW_HEX)),
        )
    }

    @Test
    fun aNationThatCannotBeAttackedBeforeItsTurnIsRejected() {
        assertEquals(DiplomacyRejection.CannotBeAttacked(US), rejection(Diplomacy.aggression(context, initial, AX, US)))
    }

    @Test
    fun attackingANationAlreadyAtWarChangesNothing() {
        val result = applied(Diplomacy.aggression(context, initial, AX, WA))

        assertEquals(initial, result.state)
        assertEquals(emptyList(), result.events)
    }

    @Test
    fun attackingTheUssrMinorsDoesNotBringTheUssrIn() {
        val result = applied(Diplomacy.aggression(context, initial, AX, UM))

        assertFalse(result.state.isAtWar(SU))
        assertEquals(emptyList(), result.events)
    }

    @Test
    fun unknownNationsAreRejected() {
        val zz = NationId("ZZ")

        assertEquals(DiplomacyRejection.UnknownNation(zz), rejection(Diplomacy.aggression(context, initial, zz, AX)))
        assertEquals(DiplomacyRejection.UnknownNation(zz), rejection(Diplomacy.aggression(context, initial, AX, zz)))
        assertEquals(DiplomacyRejection.UnknownNation(zz), rejection(Diplomacy.entry(context, initial, zz, NW_HEX)))
    }

    @Test
    fun enteringANeutralTerritoryIsAnAggression() {
        val result = applied(Diplomacy.entry(context, initial, AX, NW_HEX))

        assertEquals(
            listOf(DiplomacyEvent.NationEnteredWar(NW, Side.WESTERN_ALLIES, WarEntryCause.Attacked(AX))),
            result.events,
        )
    }

    @Test
    fun enteringSovietTerritoryBringsTheUssrIn() {
        val result = applied(Diplomacy.entry(context, initial, AX, SU_HEX))

        assertTrue(result.state.isAtWar(SU))
    }

    @Test
    fun enteringTheSeaOwnOrAlliedTerritoryChangesNothing() {
        val ussrAtWar = initial.atWar(SU)

        for ((nation, hex) in listOf(AX to SEA, AX to AX_HEX, WA to SU_HEX, SU to UM_HEX, SU to WA_HEX, NW to NW_HEX)) {
            val result = applied(Diplomacy.entry(context, ussrAtWar, nation, hex))
            assertEquals(ussrAtWar, result.state, "$nation into $hex")
            assertEquals(emptyList(), result.events, "$nation into $hex")
        }
    }

    @Test
    fun theUssrOutOfTheWarMayStillMoveWithinItsSide() {
        assertEquals(initial, applied(Diplomacy.entry(context, initial, SU, UM_HEX)).state)
        assertEquals(DiplomacyRejection.AggressorNotAtWar(SU), rejection(Diplomacy.entry(context, initial, SU, NU_HEX)))
    }

    @Test
    fun aNeutralThatJoinedASideIsAnAllyFromThenOn() {
        val joined = applied(Diplomacy.aggression(context, initial, AX, NW)).state

        assertEquals(joined, applied(Diplomacy.entry(context, joined, WA, NW_HEX)).state)
        assertTrue(Diplomacy.canAttack(joined, NW))
        assertEquals(DiplomacyRejection.NotAnEnemy(NW, WA), rejection(Diplomacy.aggression(context, joined, NW, WA)))
    }

    @Test
    fun delayedEntriesComeInWhenTheirTurnStarts() {
        val turn2 = Diplomacy.startOfTurn(context, initial, 2)
        val turn3 = Diplomacy.startOfTurn(context, initial, 3)
        val turn4 = Diplomacy.startOfTurn(context, turn3.state, 4)

        assertEquals(initial, turn2.state)
        assertEquals(listOf(DiplomacyEvent.NationEnteredWar(SU, Side.USSR, WarEntryCause.Scheduled(3))), turn3.events)
        assertEquals(
            listOf(DiplomacyEvent.NationEnteredWar(US, Side.WESTERN_ALLIES, WarEntryCause.Scheduled(4))),
            turn4.events,
        )
        assertTrue(turn4.state.isAtWar(SU) && turn4.state.isAtWar(US))
    }

    @Test
    fun aDelayedEntryIsNotRepeated() {
        val attacked = applied(Diplomacy.aggression(context, initial, AX, SU)).state

        val result = Diplomacy.startOfTurn(context, attacked, 3)

        assertEquals(attacked, result.state)
        assertEquals(emptyList(), result.events)
    }

    @Test
    fun entriesDueTogetherComeInNationOrder() {
        val result = Diplomacy.startOfTurn(context, initial, 5)

        assertEquals(listOf(SU, US), result.events.map { (it as DiplomacyEvent.NationEnteredWar).nation })
    }

    @Test
    fun theUnitedStatesReinforcesInEveryWesternTerritory() {
        val joined = applied(Diplomacy.aggression(context, initial, AX, NW)).state

        assertEquals(listOf(TerritoryId("WA")), Diplomacy.alliedTerritories(context, initial, US).map { it.id })
        assertEquals(
            listOf(
                TerritoryId("WA"),
                TerritoryId("NW"),
            ),
            Diplomacy.alliedTerritories(context, joined, US).map {
                it.id
            },
        )
        assertEquals(emptyList(), Diplomacy.alliedTerritories(context, initial, NW))
        assertEquals(emptyList(), Diplomacy.alliedTerritories(context, initial, NationId("ZZ")))
    }
}

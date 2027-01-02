package com.jesuslcorominas.mesademando.core.movement

import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyEvent
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.NationStatus
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.AA
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.BB
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.NN
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.RR
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.counter
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class WithoutNewWarsTest {
    private val aaLand = counter(AA, 'L', 1)
    private val context = MovementWorld.context()
    private val peaceful = DiplomaticBelligerence.withoutNewWars()

    private fun hex(
        q: Int,
        r: Int,
    ) = HexCoord(q, r)

    private fun nationsOf(
        reach: Reach,
        nation: (HexCoord) -> Any?,
    ) = reach.destinations.keys
        .map(nation)
        .toSet()

    private fun territoryNation(hex: HexCoord) = context.map.territoryAt(hex)?.nation

    @Test
    fun theRulesLetACounterInvadeANationOutOfTheWarButThePeacefulReachDoesNot() {
        // From the south shore, inside Red (out of the war until turn 3 unless attacked), next to Neutria.
        val state = MovementWorld.state(context, mapOf(aaLand to hex(4, 4)))

        val full = assertNotNull(Movement.reachable(context, state, aaLand))
        val calm = assertNotNull(Movement.reachable(context, state, aaLand, peaceful))

        assertTrue(NN in nationsOf(full, ::territoryNation), "the rules allow invading the neutral")
        assertTrue(RR in nationsOf(full, ::territoryNation), "and the nation with a delayed entry")
        assertTrue(calm.destinations.isEmpty(), "every land hex around is of a nation out of the war: $calm")
    }

    @Test
    fun aNationAlreadyAtWarCanBeEnteredWithoutBringingAnyoneIn() {
        val placed = mapOf(aaLand to hex(4, 4))
        val state =
            MovementWorld
                .state(context, placed)
                .withNation(RR, NationStatus(Side.USSR, atWar = true))

        val calm = assertNotNull(Movement.reachable(context, state, aaLand, peaceful))

        assertEquals(setOf(RR), nationsOf(calm, ::territoryNation), "Red is at war: entering it is no new war")
        for (hex in calm.destinations.keys) {
            val path = assertNotNull(calm.pathTo(hex))
            val result = GameEngine(context).apply(state, MovementWorld.move(Side.AXIS, aaLand, *path.toTypedArray()))
            val applied = assertIs<ActionResult.Applied>(result, "$hex")
            assertTrue(
                applied.events.none { it is DiplomacyEvent.NationEnteredWar },
                "a peaceful path never brings a nation into the war: $hex",
            )
        }
    }

    @Test
    fun ownTerritoryAndEnemiesAtWarStayOpen() {
        val state = MovementWorld.state(context, mapOf(aaLand to hex(2, 2)))

        val full = assertNotNull(Movement.reachable(context, state, aaLand))
        val calm = assertNotNull(Movement.reachable(context, state, aaLand, peaceful))

        val atWar = full.destinations.keys.filter { hex -> territoryNation(hex)?.let(state::isAtWar) == true }
        assertEquals(atWar.toSet(), calm.destinations.keys)
        assertTrue(calm.destinations.keys.any { territoryNation(it) == AA })
        assertTrue(calm.destinations.keys.any { territoryNation(it) == BB }, "Bravo is an enemy at war")
    }

    @Test
    fun zonesOfControlAndEnemiesAreThoseOfTheBase() {
        val state = MovementWorld.state(context, mapOf(aaLand to hex(0, 2)))

        assertEquals(
            DiplomaticBelligerence.areEnemies(state, AA, BB),
            peaceful.areEnemies(state, AA, BB),
        )
        assertSame(peaceful, peaceful.withoutNewWars())
    }
}

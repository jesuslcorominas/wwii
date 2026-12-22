package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.combat.Battle
import com.jesuslcorominas.mesademando.core.combat.BattleKind
import com.jesuslcorominas.mesademando.core.combat.CombatEvent
import com.jesuslcorominas.mesademando.core.combat.Fighter
import com.jesuslcorominas.mesademando.core.map.HexCoord
import kotlin.test.Test
import kotlin.test.assertEquals

/** The result of a combat told from its events, each counter once. */
class CombatOutcomeTest {
    private val first = CounterId("first-loser")
    private val second = CounterId("second-loser")
    private val bystander = CounterId("bystander")
    private val defender = CounterId("defender")

    private fun fighter(
        id: CounterId,
        hex: HexCoord,
    ) = Fighter(id, CounterType.LAND, hex, factor = 2)

    private val battle =
        Battle(
            BattleKind.SURFACE,
            attackers = listOf(fighter(first, HexCoord(0, 0)), fighter(second, HexCoord(1, 0))),
            defenders = listOf(fighter(defender, HexCoord(1, 1))),
        )

    @Test
    fun aLoserARetreatWentThroughIsToldOnceAsRetreated() {
        // The first loser retreats through the hex of the second, which fails to hold and retreats, and then
        // retreats again as a loser of its own; a counter outside the combat holds its hex.
        val events =
            listOf(
                CombatEvent.CounterRetreated(first, HexCoord(0, 0), HexCoord(2, 0)),
                CombatEvent.StandCheck(second, face = 6, held = false),
                CombatEvent.CounterRetreated(second, HexCoord(1, 0), HexCoord(2, -1)),
                CombatEvent.StandCheck(bystander, face = 1, held = true),
                CombatEvent.CounterRetreated(second, HexCoord(2, -1), HexCoord(3, -1)),
            )

        val outcome = CombatPanelModel.Outcome.of(CombatResult(battle, events))

        assertEquals(listOf(first, second), outcome.attackersRetreated)
        assertEquals(listOf(bystander), outcome.standChecks.map { it.counter })
    }

    @Test
    fun aLoserRetreatedByAStandCheckAndThenEliminatedIsToldOnceAsEliminated() {
        // The first loser retreats through the hex of the second, which fails to hold and retreats; then, as a
        // loser of its own, the second finds no way out and is eliminated.
        val events =
            listOf(
                CombatEvent.CounterRetreated(first, HexCoord(0, 0), HexCoord(2, 0)),
                CombatEvent.StandCheck(second, face = 6, held = false),
                CombatEvent.CounterRetreated(second, HexCoord(1, 0), HexCoord(2, -1)),
                CombatEvent.CounterEliminated(second, HexCoord(2, -1)),
            )

        val outcome = CombatPanelModel.Outcome.of(CombatResult(battle, events))

        assertEquals(listOf(first), outcome.attackersRetreated)
        assertEquals(listOf(second), outcome.attackersEliminated)
        assertEquals(emptyList(), outcome.standChecks)
    }
}

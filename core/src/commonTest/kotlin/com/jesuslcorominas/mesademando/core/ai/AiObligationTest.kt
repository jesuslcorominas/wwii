package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.RngState
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.TurnPosition
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.MovementLog
import com.jesuslcorominas.mesademando.core.movement.MovementWorld
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.AA
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.BB
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * The AI meets a zone of control obligation that cannot take in every target: a land counter of Alfa with a naval,
 * two land counters and a hex with a land counter and an aircraft around it, under one roll per counter and every
 * zone engaged.
 */
class AiObligationTest {
    private val rules =
        MovementWorld.classic.copy(
            combat = TestRulesets.unitRolls().config.combat,
            mountain = TestRulesets.unitRolls().config.mountain,
        )
    private val context = MovementWorld.context(rules)
    private val attacker = MovementWorld.counter(AA, 'L', 1)

    private fun state(
        placed: Map<CounterId, HexCoord>,
        zones: List<HexCoord>,
    ): GameState =
        MovementWorld.state(context, placed, Side.AXIS).copy(
            position = TurnPosition(1, Side.AXIS, StandardRuleset.COMBAT),
            rng = RngState.seeded(1),
            movement = MovementLog(moved = setOf(attacker), mustAttack = mapOf(attacker to zones)),
        )

    @Test
    fun theAiAttacksEveryTargetThatCanJoinAndClosesThePhase() {
        val placed =
            mapOf(
                attacker to HexCoord(7, 1),
                MovementWorld.counter(BB, 'N', 1) to HexCoord(8, 1),
                MovementWorld.counter(BB, 'L', 1) to HexCoord(6, 1),
                MovementWorld.counter(BB, 'L', 2) to HexCoord(7, 2),
                MovementWorld.counter(BB, 'L', 3) to HexCoord(7, 0),
                MovementWorld.counter(BB, 'A', 1) to HexCoord(7, 0),
            )
        val zones = listOf(HexCoord(6, 1), HexCoord(7, 0), HexCoord(7, 2), HexCoord(8, 1))

        val phase = HeuristicAi(AiProfiles.NORMAL.copy(minAttackOdds = 1.0)).playPhase(context, state(placed, zones))

        val obliged = phase.actions.filterIsInstance<GameAction.DeclareCombat>().first { attacker in it.attackers }
        assertEquals(setOf(HexCoord(6, 1), HexCoord(7, 2), HexCoord(8, 1)), obliged.targets.toSet())
        assertNotEquals(StandardRuleset.COMBAT, phase.state.phase)
    }

    @Test
    fun theAiClosesThePhaseWhenTheObligationLapses() {
        val placed =
            mapOf(
                attacker to HexCoord(7, 1),
                MovementWorld.counter(BB, 'L', 3) to HexCoord(7, 0),
                MovementWorld.counter(BB, 'A', 1) to HexCoord(7, 0),
            )

        val phase = HeuristicAi().playPhase(context, state(placed, listOf(HexCoord(7, 0))))

        assertNotEquals(StandardRuleset.COMBAT, phase.state.phase)
    }
}

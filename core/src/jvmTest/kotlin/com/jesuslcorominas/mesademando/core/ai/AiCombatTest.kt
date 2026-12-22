package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.ai.Europe1939AiWorld.cleared
import com.jesuslcorominas.mesademando.core.ai.Europe1939AiWorld.placed
import com.jesuslcorominas.mesademando.core.ai.Europe1939AiWorld.reserveOf
import com.jesuslcorominas.mesademando.core.combat.Combat
import com.jesuslcorominas.mesademando.core.combat.CombatPreview
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.Movement
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The combat phase of the AI on the real map with the classic rules: a German counter next to a Polish one
 * on a city, in a cleared area, in the Axis turn 1.
 */
class AiCombatTest {
    private val context = Europe1939AiWorld.context(Europe1939Rulesets.classic)
    private val engine = GameEngine(context)
    private val base = Europe1939AiWorld.afterDeployment(context)
    private val city = requireNotNull(context.map.cityHex(CityId("warsaw")))
    private val cleared = base.cleared(city, CLEAR_RADIUS)
    private val attacker = cleared.reserveOf("DEU").first()
    private val defenders = cleared.reserveOf("POL")

    /** A land hex next to the city from which another land hex without a city is also next. */
    private val spot: HexCoord
    private val other: HexCoord

    init {
        assertEquals(Side.AXIS, base.activeSide)
        val (first, second) =
            city
                .neighbors()
                .filter(::isPlainLand)
                .sorted()
                .firstNotNullOf { from ->
                    from
                        .neighbors()
                        .filter { it != city && isPlainLand(it) }
                        .minOrNull()
                        ?.let { from to it }
                }
        spot = first
        other = second
    }

    @Test
    fun `it attacks only when the chance of winning reaches the level's threshold`() {
        val state = inCombat(cleared.placed(attacker, spot).placed(defenders[0], city))
        val odds = odds(state, listOf(city))
        val strict = AiProfiles.NORMAL.copy(minAttackOdds = minOf(1.0, odds + 0.01), lossAversion = 0.0)
        assertTrue(attacksOn(state, strict).isEmpty())
        val willing = AiProfiles.NORMAL.copy(minAttackOdds = maxOf(0.0, odds - 0.01), lossAversion = 0.0)
        assertEquals(listOf(listOf(city)), attacksOn(state, willing).map { it.targets })
    }

    @Test
    fun `between two targets it prefers the one with a city`() {
        val state = inCombat(cleared.placed(attacker, spot).placed(defenders[0], city).placed(defenders[1], other))
        val profile = AiProfiles.NORMAL.copy(minAttackOdds = 0.0, lossAversion = 0.0, cityAttackBonus = 10.0)
        assertEquals(listOf(city), attacksOn(state, profile).first().targets)
    }

    @Test
    fun `an attack a zone of control obliges is made whatever its odds, and the phase closes`() {
        val from =
            spot
                .neighbors()
                .filter { it.distanceTo(city) == 2 && isPlainLand(it) }
                .minOrNull()
        assertNotNull(from)
        val movement =
            cleared
                .placed(attacker, from)
                .placed(defenders[0], city)
                .copy(position = base.position.copy(phase = StandardRuleset.MOVEMENT))
        val path = assertNotNull(Movement.reachable(context, movement, attacker)?.pathTo(spot))
        val moved =
            assertIs<ActionResult.Applied>(engine.apply(movement, GameAction.MoveCounter(Side.AXIS, attacker, path)))
        assertTrue(attacker in moved.state.movement.mustAttack)
        val combat = assertIs<ActionResult.Applied>(engine.apply(moved.state, GameAction.EndPhase(Side.AXIS))).state
        assertEquals(StandardRuleset.COMBAT, combat.phase)

        val phase = HeuristicAi(AiProfiles.NORMAL.copy(minAttackOdds = 1.0)).playPhase(context, combat)
        assertTrue(phase.actions.filterIsInstance<GameAction.DeclareCombat>().any { attacker in it.attackers })
        assertNotEquals(StandardRuleset.COMBAT, phase.state.phase)
    }

    private fun isPlainLand(hex: HexCoord): Boolean {
        val found = context.map.hex(hex) ?: return false
        return found.isLand && !found.mountain && found.city == null && cleared.countersAt(hex).isEmpty()
    }

    private fun inCombat(state: GameState): GameState =
        state.copy(position = base.position.copy(phase = StandardRuleset.COMBAT))

    private fun odds(
        state: GameState,
        targets: List<HexCoord>,
    ): Double {
        val preview = Combat.preview(context, state, GameAction.DeclareCombat(Side.AXIS, targets, listOf(attacker)))
        return assertIs<CombatPreview.Legal>(preview).odds.attackerWins
    }

    /** The attacks of the AI's combat phase that use the German counter of the scene. */
    private fun attacksOn(
        state: GameState,
        profile: AiProfile,
    ): List<GameAction.DeclareCombat> =
        HeuristicAi(profile)
            .playPhase(context, state)
            .actions
            .filterIsInstance<GameAction.DeclareCombat>()
            .filter { attacker in it.attackers }

    private companion object {
        const val CLEAR_RADIUS = 3
    }
}

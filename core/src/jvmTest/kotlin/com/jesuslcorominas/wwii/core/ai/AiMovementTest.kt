package com.jesuslcorominas.wwii.core.ai

import com.jesuslcorominas.wwii.core.ai.Europe1939AiWorld.cleared
import com.jesuslcorominas.wwii.core.ai.Europe1939AiWorld.placed
import com.jesuslcorominas.wwii.core.ai.Europe1939AiWorld.reserveOf
import com.jesuslcorominas.wwii.core.game.CounterLocation
import com.jesuslcorominas.wwii.core.game.GameAction
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.core.game.StandardRuleset
import com.jesuslcorominas.wwii.core.map.CityId
import com.jesuslcorominas.wwii.core.map.HexCoord
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.ruleset.Europe1939Rulesets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The movement phase of the AI on the real map, in the Axis turn 1 after the AI's own deployment. */
class AiMovementTest {
    private val context = Europe1939AiWorld.context(Europe1939Rulesets.classic)
    private val base =
        Europe1939AiWorld.afterDeployment(context).let {
            it.copy(position = it.position.copy(phase = StandardRuleset.MOVEMENT))
        }
    private val city = requireNotNull(context.map.cityHex(CityId("warsaw")))
    private val cleared = base.cleared(city, CLEAR_RADIUS)
    private val mover = cleared.reserveOf("DEU").first()

    @Test
    fun `a land counter takes an empty enemy city in reach`() {
        val from = plainLandAt(cleared, city, 2)
        val end = finalHex(cleared.placed(mover, from), AiProfiles.NORMAL)
        assertEquals(city, end)
    }

    @Test
    fun `no counter stops in an enemy zone of control when the attack would not pay`() {
        val enemyHex = plainLandAt(cleared, city, 1)
        val from = plainLandAt(cleared, enemyHex, 3)
        val scene = cleared.placed(cleared.reserveOf("POL").first(), enemyHex).placed(mover, from)
        val profile = AiProfiles.NORMAL.copy(minAttackOdds = 1.0, budget = AiBudget(maxAttackPlans = 0))
        val end = finalHex(scene, profile)
        assertFalse(end.isAdjacentTo(enemyHex), "ended at $end next to $enemyHex")
    }

    @Test
    fun `no move enters the territory of a nation waiting for its scheduled entry`() {
        val waiting =
            context.ruleset.config.warEntry.delayed
                .map { it.nation }
                .toSet()
        val phase = HeuristicAi().playPhase(context, base)
        val entered =
            phase.actions
                .filterIsInstance<GameAction.MoveCounter>()
                .flatMap { it.path }
                .filter { context.map.territoryAt(it)?.nation in waiting }
        assertEquals(emptyList(), entered)
    }

    @Test
    fun `land counters cut off by sea are carried by naval counters`() {
        val game = Europe1939AiWorld.game(Europe1939Rulesets.advanced, SEED, AiProfiles.NORMAL)
        assertTrue(game.actions.any { it is GameAction.Embark })
        assertTrue(game.actions.any { it is GameAction.Disembark })
    }

    private fun finalHex(
        scene: GameState,
        profile: AiProfile,
    ): HexCoord {
        assertEquals(Side.AXIS, scene.activeSide)
        val phase = HeuristicAi(profile).playPhase(context, scene)
        return assertNotNull((phase.state.locationOf(mover) as? CounterLocation.OnMap)?.hex)
    }

    /** The first free land hex without city or mountain at [distance] from [center]. */
    private fun plainLandAt(
        state: GameState,
        center: HexCoord,
        distance: Int,
    ): HexCoord =
        center.ring(distance).sorted().first { hex ->
            val found = context.map.hex(hex)
            found != null && found.isLand && !found.mountain && found.city == null && state.countersAt(hex).isEmpty()
        }

    private companion object {
        const val CLEAR_RADIUS = 5
        const val SEED = 1939L
    }
}

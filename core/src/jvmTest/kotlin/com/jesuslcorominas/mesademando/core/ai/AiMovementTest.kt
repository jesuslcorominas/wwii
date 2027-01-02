package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.ai.Europe1939AiWorld.cleared
import com.jesuslcorominas.mesademando.core.ai.Europe1939AiWorld.placed
import com.jesuslcorominas.mesademando.core.ai.Europe1939AiWorld.reserveOf
import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.combat.Combat
import com.jesuslcorominas.mesademando.core.combat.CombatPreview
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.mesademando.core.transport.Airfields
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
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
        // Neither the chance of winning (losers retreat) nor the exchange (losers eliminated) is ever enough.
        val profile =
            AiProfiles.NORMAL.copy(minAttackOdds = 1.0, lossAversion = 100.0, budget = AiBudget(maxAttackPlans = 0))
        val end = finalHex(scene, profile)
        assertFalse(end.isAdjacentTo(enemyHex), "ended at $end next to $enemyHex")
    }

    @Test
    fun `an attack plan moves all its counters or none`() {
        for (preset in Europe1939Rulesets.all) {
            val context = Europe1939AiWorld.context(preset)
            val start = Europe1939AiWorld.afterDeployment(context)
            // Alone on the board, so no other plan or move takes the budget first.
            val empty =
                start
                    .copy(
                        position = start.position.copy(phase = StandardRuleset.MOVEMENT),
                    ).cleared(city, Int.MAX_VALUE)
            val enemyHex = plainLandAt(empty, city, 1)
            val enemy = empty.reserveOf("POL").first()
            val (first, second) = empty.reserveOf("DEU").take(2)
            val near = enemyHex.ring(PLAN_DISTANCE).sorted().filter { isPlainLand(empty, it) }
            val scene = empty.placed(enemy, enemyHex).placed(first, near[0]).placed(second, near.last())
            // An attack one attacker does not make worth it and two do: the plan needs both counters.
            val spots = enemyHex.neighbors().sorted().filter { isPlainLand(scene, it) }
            val alone = scene.placed(first, spots[0])
            val together = alone.placed(second, spots[1])
            val profile =
                if (context.ruleset.config.combat.eliminatesLoser) {
                    // The exchange decides: one against one does not pay enough, two against one does.
                    val normal = AiProfiles.NORMAL
                    assertFalse(worthAttacking(context, alone, enemyHex, listOf(first), normal), preset.id)
                    assertTrue(worthAttacking(context, together, enemyHex, listOf(first, second), normal), preset.id)
                    normal
                } else {
                    val one = odds(context, alone, enemyHex, listOf(first))
                    val two = odds(context, together, enemyHex, listOf(first, second))
                    assertTrue(two > one, "${preset.id}: odds alone $one, together $two")
                    AiProfiles.NORMAL.copy(minAttackOdds = (one + two) / 2)
                }

            val planned = HeuristicAi(profile).playPhase(context, scene).state
            assertTrue(
                listOf(first, second).all { hexOf(planned, it).isAdjacentTo(enemyHex) },
                "${preset.id}: both join the attack",
            )

            val short = profile.copy(budget = profile.budget.copy(maxActionsPerPhase = 1))
            val cut = HeuristicAi(short).playPhase(context, scene).state
            assertTrue(
                listOf(first, second).none { hexOf(cut, it).isAdjacentTo(enemyHex) },
                "${preset.id}: none is left halfway",
            )
        }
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

    @Test
    fun `an air counter with cargo aboard ends its move only on an own airport`() {
        val air = cleared.reserveOf("DEU", CounterType.AIR).first()
        val from = plainLandAt(cleared, city, 2)
        val scene = cleared.placed(air, from).withCounter(mover, CounterLocation.Aboard(air))
        val phase = HeuristicAi(AiProfiles.NORMAL).playPhase(context, scene)
        val end = hexOf(phase.state, air)
        assertTrue(
            end != from && Airfields.isControlledBy(context, phase.state, end, Side.AXIS),
            "ended at $end, not an own airport",
        )
        val flights = phase.actions.filterIsInstance<GameAction.MoveCounter>().filter { it.counter == air }
        assertTrue(flights.all { Airfields.isControlledBy(context, scene, it.path.last(), Side.AXIS) })
    }

    private fun finalHex(
        scene: GameState,
        profile: AiProfile,
    ): HexCoord {
        assertEquals(Side.AXIS, scene.activeSide)
        val phase = HeuristicAi(profile).playPhase(context, scene)
        return assertNotNull((phase.state.locationOf(mover) as? CounterLocation.OnMap)?.hex)
    }

    private fun odds(
        context: GameContext,
        state: GameState,
        target: HexCoord,
        attackers: List<CounterId>,
    ): Double = preview(context, state, target, attackers).odds.attackerWins

    /** Whether the AI with [profile] finds the attack of [attackers] on [target] worth making. */
    private fun worthAttacking(
        context: GameContext,
        state: GameState,
        target: HexCoord,
        attackers: List<CounterId>,
        profile: AiProfile,
    ): Boolean {
        val assessment = Assessment(context, state, Side.AXIS, profile)
        val preview = preview(context, state, target, attackers)
        val value = assessment.judge.value(preview, assessment.attackCitiesValue(state, preview, listOf(target)))
        return assessment.judge.worthAttacking(preview, value)
    }

    private fun preview(
        context: GameContext,
        state: GameState,
        target: HexCoord,
        attackers: List<CounterId>,
    ): CombatPreview.Legal {
        val preview = Combat.preview(context, state, GameAction.DeclareCombat(Side.AXIS, listOf(target), attackers))
        return assertIs<CombatPreview.Legal>(preview)
    }

    private fun hexOf(
        state: GameState,
        counter: CounterId,
    ): HexCoord = assertNotNull((state.locationOf(counter) as? CounterLocation.OnMap)?.hex)

    private fun isPlainLand(
        state: GameState,
        hex: HexCoord,
    ): Boolean {
        val found = context.map.hex(hex)
        return found != null && found.isLand && !found.mountain && found.city == null && state.countersAt(hex).isEmpty()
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
        const val PLAN_DISTANCE = 3
        const val SEED = 1939L
    }
}

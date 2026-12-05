package com.jesuslcorominas.wwii.core.ai

import com.jesuslcorominas.wwii.core.ai.Europe1939AiWorld.placed
import com.jesuslcorominas.wwii.core.ai.Europe1939AiWorld.reserveOf
import com.jesuslcorominas.wwii.core.game.CounterLocation
import com.jesuslcorominas.wwii.core.game.GameContext
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.core.map.CityKind
import com.jesuslcorominas.wwii.core.map.HexCoord
import com.jesuslcorominas.wwii.core.nation.NationId
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.ruleset.Europe1939Rulesets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * When the AI may invade a neutral or attack a nation out of the war, on the real map. The scenes put Axis
 * land counters next to a neutral; the policy reads everything from the state and the data.
 */
class NeutralPolicyTest {
    private val context = Europe1939AiWorld.context(Europe1939Rulesets.advanced)
    private val start = Europe1939AiWorld.afterDeployment(context)
    private val spain = NationId("ESP")
    private val portugal = NationId("PRT")

    /** Every rule of the neutral at once, so each test changes one. */
    private val lenient = AiProfiles.NORMAL.copy(neutralInvasionRatio = 1.0, hostileNeutralRatio = 1.0)

    @Test
    fun `a neutral with an objective city is invaded with enough superiority`() {
        val near = axisNear(spain, defendersOf(start, spain).coerceAtLeast(1))
        assertEquals(Stance.OPEN_NEUTRAL, stance(near, lenient, spain))
    }

    @Test
    fun `without superiority the neutral is left alone`() {
        assertEquals(Stance.CLOSED, stance(start, lenient, spain))
        val few = axisNear(spain, 1)
        val demanding = lenient.copy(neutralInvasionRatio = 50.0, hostileNeutralRatio = 50.0)
        assertEquals(Stance.CLOSED, stance(few, demanding, spain))
    }

    @Test
    fun `a neutral that would join the enemy asks for its own ratio`() {
        // In the catalog the neutral joins the side opposite to its aggressor: the hostile ratio applies.
        assertTrue(
            context.catalog
                .nation(spain)
                ?.joinsWhenAttacked
                ?.get(Side.AXIS) != Side.AXIS,
        )
        val near = axisNear(spain, defendersOf(start, spain).coerceAtLeast(1))
        assertEquals(Stance.CLOSED, stance(near, lenient.copy(hostileNeutralRatio = 50.0), spain))
        assertEquals(Stance.OPEN_NEUTRAL, stance(near, lenient.copy(neutralInvasionRatio = 50.0), spain))
    }

    @Test
    fun `a neutral without an objective city and not in the way is left alone`() {
        val objectives = Assessment(context, start, Side.AXIS, lenient).objectives
        val cities =
            context.map
                .territoriesOf(portugal)
                .flatMap {
                    context.map.hexesOf(it.id)
                }.mapNotNull {
                    context.map
                        .hex(it)
                        ?.city
                        ?.id
                }
        assertTrue(cities.none { it in objectives })
        val near = axisNear(portugal, 3)
        assertEquals(Stance.CLOSED, stance(near, lenient, portugal))
    }

    @Test
    fun `a nation waiting for its scheduled entry is never attacked, and is an enemy once in the war`() {
        val waiting =
            context.ruleset.config.warEntry.delayed
                .map { it.nation }
        for (nation in waiting) {
            assertEquals(Stance.CLOSED, stance(start, lenient, nation), "$nation")
            val atWar =
                start.copy(
                    nations =
                        start.nations + (nation to start.nations.getValue(nation).copy(atWar = true)),
                )
            assertEquals(Stance.ENEMY, stance(atWar, lenient, nation), "$nation")
        }
    }

    @Test
    fun `without city conditions the objectives are the national capitals`() {
        val classic = Europe1939AiWorld.context(Europe1939Rulesets.classic)
        val state = Europe1939AiWorld.afterDeployment(classic)
        val objectives = Assessment(classic, state, Side.AXIS, AiProfiles.NORMAL).objectives
        assertTrue(objectives.isNotEmpty())
        val capitals =
            classic.map.hexes.mapNotNull {
                it.city
                    ?.takeIf { city ->
                        city.kind == CityKind.NATIONAL_CAPITAL
                    }?.id
            }
        assertEquals(capitals.toSet(), objectives)
    }

    private fun stance(
        state: GameState,
        profile: AiProfile,
        nation: NationId,
    ): Stance = Assessment(context, state, Side.AXIS, profile).policy.stanceOf(nation)

    private fun defendersOf(
        state: GameState,
        nation: NationId,
    ): Int =
        state.counters.count { (id, location) ->
            location is CounterLocation.OnMap && context.counter(id)?.nation == nation
        }

    /** [start] with [count] German land counters on free land hexes just outside [nation]'s territory. */
    private fun axisNear(
        nation: NationId,
        count: Int,
    ): GameState {
        val inside =
            context.map
                .territoriesOf(nation)
                .flatMap { context.map.hexesOf(it.id) }
                .toSet()
        val spots = freeLandAround(context, start, inside).take(count)
        assertEquals(count, spots.size)
        var state = start
        for ((counter, hex) in start.reserveOf("DEU").zip(spots)) state = state.placed(counter, hex)
        return state
    }

    private fun freeLandAround(
        context: GameContext,
        state: GameState,
        inside: Set<HexCoord>,
    ): List<HexCoord> {
        val occupied =
            state.counters.values
                .mapNotNull { (it as? CounterLocation.OnMap)?.hex }
                .toSet()
        return inside
            .flatMap { it.neighbors() }
            .filter { it !in inside && it !in occupied && context.map.hex(it)?.isLand == true }
            .distinct()
            .sorted()
    }
}

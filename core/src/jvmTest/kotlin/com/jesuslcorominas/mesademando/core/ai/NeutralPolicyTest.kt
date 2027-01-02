package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.ai.Europe1939AiWorld.placed
import com.jesuslcorominas.mesademando.core.ai.Europe1939AiWorld.reserveOf
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.NationStatus
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.map.CityKind
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryRules
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * When the AI may invade a neutral or attack a nation out of the war, on the real map. The scenes put Axis
 * land counters next to a neutral; the policy reads everything from the state and the data.
 */
class NeutralPolicyTest {
    private val spain = NationId("ESP")
    private val portugal = NationId("PRT")

    /** The advanced rules with an objective city in one neutral, whatever cities the preset lists. */
    private val context = contextWithObjectiveIn(spain)
    private val start = Europe1939AiWorld.afterDeployment(context)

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

    /**
     * The motive of the only way by land. The gate is found in the data by its role: a neutral without an
     * objective city, with neutral land neighbours and hexes inside it that touch no other land. The side's
     * land counters are only on those hexes, and the gate's land neighbours are made enemies at war: their
     * objective cities can only be reached across the gate.
     */
    @Test
    fun `a neutral without an objective city is invaded when it is the only way by land to an enemy objective`() {
        val objectives = Assessment(context, start, Side.AXIS, lenient).objectives
        val gate =
            start.nations
                .filterValues { it.side == Side.NEUTRAL }
                .keys
                .sortedBy { it.value }
                .firstOrNull { nation ->
                    citiesOf(nation).none { it in objectives } &&
                        interiorOf(nation).isNotEmpty() &&
                        landNeighboursOf(nation).isNotEmpty() &&
                        landNeighboursOf(nation).all { start.sideOfOrNull(it) == Side.NEUTRAL }
                }
                ?: fail("The data have no neutral without an objective city, with inner hexes and land neighbours")
        val neighbours = landNeighboursOf(gate)
        val inside = axisOnlyAt(interiorOf(gate).take(defendersOf(start, gate).coerceAtLeast(1)))

        // With the neighbours still neutral the gate leads nowhere.
        assertEquals(Stance.CLOSED, stance(inside, lenient, gate))

        val atWar = inside.withEnemies(neighbours)
        assertEquals(Stance.OPEN_NEUTRAL, stance(atWar, lenient, gate), "gate $gate, neighbours $neighbours")

        // Another way by land, from inside a neighbour, takes the motive away.
        val outside =
            neighbours
                .flatMap(::landOf)
                .filter { atWar.countersAt(it).isEmpty() }
                .minOrNull() ?: fail("No free land hex in $neighbours")
        val another = atWar.placed(atWar.reserveOf("DEU").first(), outside)
        assertEquals(Stance.CLOSED, stance(another, lenient, gate))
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

    /** The real data with the advanced rules, whose objectives are those of the preset and a city of [neutral]. */
    private fun contextWithObjectiveIn(neutral: NationId): GameContext {
        val real = Europe1939AiWorld.context(Europe1939Rulesets.advanced)
        val city =
            real.map
                .territoriesOf(neutral)
                .flatMap { real.map.hexesOf(it.id) }
                .firstNotNullOf {
                    real.map
                        .hex(it)
                        ?.city
                        ?.id
                }
        val objectives = real.cityVictory.flatMap { it.cities }.distinct()
        val goal = CityVictoryCondition.HoldAtLeastAtEnd((objectives + city).distinct(), 1)
        val config = real.ruleset.config.copy(cityVictory = CityVictoryRules(listOf(goal)))
        return GameContext(real.map, real.catalog, real.setup, StandardRuleset(config))
    }

    private fun citiesOf(nation: NationId) =
        context.map
            .territoriesOf(nation)
            .flatMap { context.map.hexesOf(it.id) }
            .mapNotNull {
                context.map
                    .hex(it)
                    ?.city
                    ?.id
            }

    private fun landOf(nation: NationId): Set<HexCoord> =
        context.map
            .territoriesOf(nation)
            .flatMap { context.map.hexesOf(it.id) }
            .filter { context.map.hex(it)?.isLand == true }
            .toSet()

    /** Land hexes of [nation], free in [start], that touch no land of another nation; sorted. */
    private fun interiorOf(nation: NationId): List<HexCoord> {
        val land = landOf(nation)
        return land
            .filter { hex ->
                start.countersAt(hex).isEmpty() &&
                    hex.neighbors().none { it !in land && context.map.hex(it)?.isLand == true }
            }.sorted()
    }

    /** Nations whose land touches [nation]'s land. */
    private fun landNeighboursOf(nation: NationId): Set<NationId> {
        val land = landOf(nation)
        return land
            .flatMap { it.neighbors() }
            .filter { it !in land && context.map.hex(it)?.isLand == true }
            .mapNotNull { context.map.territoryAt(it)?.nation }
            .toSet()
    }

    /** [start] with no Axis land counter on the board but German ones on [hexes]. */
    private fun axisOnlyAt(hexes: List<HexCoord>): GameState {
        var state = start
        for ((id, location) in start.counters.entries.sortedBy { it.key.value }) {
            val counter = context.counter(id) ?: continue
            if (location is CounterLocation.OnMap &&
                counter.type == CounterType.LAND &&
                start.sideOfOrNull(counter.nation) == Side.AXIS
            ) {
                state = state.withCounter(id, CounterLocation.Reserve)
            }
        }
        for ((counter, hex) in state.reserveOf("DEU").zip(hexes)) state = state.placed(counter, hex)
        return state
    }

    /** [this] with [enemies] at war on a side that is not the Axis'. */
    private fun GameState.withEnemies(enemies: Set<NationId>): GameState =
        copy(nations = nations + enemies.associateWith { NationStatus(Side.WESTERN_ALLIES, atWar = true) })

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

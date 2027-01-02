package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.combat.CombatPreview
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.CityKind
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.Movement
import com.jesuslcorominas.mesademando.core.nation.BELLIGERENT_SIDES
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.nation.isAlliedWith
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition

/**
 * What the board looks like to [side] at the start of a phase: how much each city is worth, where the
 * enemy can strike, which cities are worth going for and how far each land hex is from them. Worked out
 * once per phase; what changes with the side's own moves (who stands where) is read from the state.
 */
internal class Assessment(
    val context: GameContext,
    val state: GameState,
    val side: Side,
    val profile: AiProfile,
) {
    private val map = context.map

    /**
     * The cities the game makes objectives: those named by its city victory conditions (the scenario's or the
     * rules') or, when it has none, the national capitals of the map.
     */
    val objectives: Set<CityId> =
        context.cityVictory
            .flatMap { it.cities }
            .toSet()
            .ifEmpty {
                map.hexes
                    .mapNotNull { hex -> hex.city?.takeIf { it.kind == CityKind.NATIONAL_CAPITAL }?.id }
                    .toSet()
            }

    private val keyCities: Set<CityId> =
        context.cityVictory
            .filterIsInstance<CityVictoryCondition.HoldAll>()
            .flatMap { it.cities }
            .toSet()

    val policy = DiplomacyPolicy(context, state, side, profile, objectives)

    /** Whether an attack is worth making, by the combat system of the rules. */
    val judge = AttackJudge(context, profile)

    /** Total worth of the cities on [hexes]. */
    fun citiesValue(hexes: List<HexCoord>): Double = hexes.sumOf { hex -> cityAt(hex)?.let(::cityValue) ?: 0.0 }

    /**
     * Worth of the cities an attack on [targets] with [preview] goes for. When the losers are eliminated, a
     * city counts only if winning takes it: every counter on its hex is a defender of the combat, so the hex
     * is left empty, and a land attacker is there to enter it. Otherwise every city of the targets counts.
     */
    fun attackCitiesValue(
        state: GameState,
        preview: CombatPreview.Legal,
        targets: List<HexCoord>,
    ): Double {
        if (!judge.byExchange) return citiesValue(targets)
        if (preview.battle.attackers.none { it.type == CounterType.LAND }) return 0.0
        val defenders =
            preview.battle.defenders
                .map { it.id }
                .toSet()
        return citiesValue(targets.filter { hex -> state.countersAt(hex).all { it in defenders } })
    }

    /**
     * How many enemy land counters could reach each hex or one next to it on their next move: those of nations
     * at war on a side not allied with [side]. Only land counters take cities.
     */
    val threat: Map<HexCoord, Int> = computeThreat()

    /** Cities [side] wants: held by an enemy at war or by a neutral it may invade. */
    val targetCities: List<CityId> =
        state.cityOwners.keys
            .filter { city ->
                val owner = state.ownerOf(city) ?: return@filter false
                val stance = policy.stanceOf(owner)
                stance == Stance.ENEMY || stance == Stance.OPEN_NEUTRAL
            }.sortedBy { it.value }

    private val passable: (HexCoord) -> Boolean = { hex -> map.hex(hex)?.isLand == true && policy.mayEnter(hex) }

    /** Land steps from each hex to the nearest target city. */
    private val toAnyTarget: Map<HexCoord, Int> =
        LandSearch.distances(targetCities.mapNotNull(map::cityHex), passable, limit = null)

    /** Land steps from each hex to the nearest target city that is an objective. */
    private val toObjective: Map<HexCoord, Int> =
        LandSearch.distances(targetCities.filter { it in objectives }.mapNotNull(map::cityHex), passable, limit = null)

    /** Worth of a city: one, more for objectives and key cities, and for national capitals. */
    fun cityValue(city: CityId): Double {
        var value = 1.0
        if (city in objectives) value += OBJECTIVE_VALUE
        if (city in keyCities) value += KEY_VALUE
        if (map.hex(map.cityHex(city) ?: return value)?.city?.kind == CityKind.NATIONAL_CAPITAL) value += CAPITAL_VALUE
        return value
    }

    fun cityAt(hex: HexCoord): CityId? = map.hex(hex)?.city?.id

    fun threatAt(hex: HexCoord): Int = threat[hex] ?: 0

    /** Whether a land counter on [hex] can get by land to some city [side] wants. */
    fun connected(hex: HexCoord): Boolean = hex in toAnyTarget

    /** How good [hex] is for getting closer to the cities [side] wants: higher when nearer. */
    fun advanceValue(hex: HexCoord): Double {
        val any = toAnyTarget[hex]?.let { 1.0 / (1 + it) } ?: 0.0
        val objective = toObjective[hex]?.let { OBJECTIVE_PULL / (1 + it) } ?: 0.0
        return any + objective
    }

    /** Whether [city] is held by [side] or an ally. */
    fun holds(city: CityId): Boolean = state.controllerOf(city)?.isAlliedWith(side) == true

    /** Whether the enemy can take [city] from [side]: held by it, threatened. */
    fun isThreatenedOwnCity(city: CityId): Boolean {
        val hex = map.cityHex(city) ?: return false
        return holds(city) && threatAt(hex) > 0
    }

    private fun computeThreat(): Map<HexCoord, Int> {
        val threat = HashMap<HexCoord, Int>()
        for (enemy in BELLIGERENT_SIDES) {
            if (enemy.isAlliedWith(side)) continue
            val reaches = Movement.reachableForSide(context, state, enemy)
            for ((id, reach) in reaches) {
                if (!isThreatening(id)) continue
                val touched = HashSet<HexCoord>()
                for (hex in reach.destinations.keys + reach.from) {
                    touched += hex
                    touched += hex.neighbors()
                }
                for (hex in touched) threat[hex] = (threat[hex] ?: 0) + 1
            }
        }
        return threat
    }

    /** Land counters on the board of nations at war. */
    private fun isThreatening(id: CounterId): Boolean {
        val counter = context.counter(id) ?: return false
        return counter.type == CounterType.LAND &&
            state.locationOf(id) is CounterLocation.OnMap &&
            state.isAtWar(counter.nation)
    }

    private companion object {
        const val OBJECTIVE_VALUE = 2.0
        const val KEY_VALUE = 1.0
        const val CAPITAL_VALUE = 1.0
        const val OBJECTIVE_PULL = 2.0
    }
}

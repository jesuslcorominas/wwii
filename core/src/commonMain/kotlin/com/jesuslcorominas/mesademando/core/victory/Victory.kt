package com.jesuslcorominas.mesademando.core.victory

import com.jesuslcorominas.mesademando.core.catalog.Nation
import com.jesuslcorominas.mesademando.core.catalog.NationCatalog
import com.jesuslcorominas.mesademando.core.catalog.NationRole
import com.jesuslcorominas.mesademando.core.conquest.Conquest
import com.jesuslcorominas.mesademando.core.conquest.TerritoryCities
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.DrawReason
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexMap
import com.jesuslcorominas.mesademando.core.nation.BELLIGERENT_SIDES
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.nation.isAlliedWith
import com.jesuslcorominas.mesademando.core.reinforcement.Arrival
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition
import com.jesuslcorominas.mesademando.core.setup.GameSetup
import com.jesuslcorominas.mesademando.core.setup.ScenarioMap

/**
 * Victory and end of the game. The conditions are checked at the end of every campaign turn, once the last
 * side of the turn has closed its end phase and taken its cities; never in the middle of a turn.
 *
 * Sides that are allied win and lose together: they form a coalition, a group of allied sides that play the game
 * (`GameContext.playingSides`). The city conditions are those of the game (`GameContext.cityVictory`): the ones
 * of the scenario replace those of the rules. The conditions, in order of priority:
 *
 * 1. [VictoryReason.SURRENDER]: every other coalition has surrendered ([hasSurrendered]).
 * 2. [VictoryReason.ANNIHILATION]: the other coalitions have no counter in play nor counters to come
 *    ([hasCountersToCome]), and this one has some in play.
 * 3. [VictoryReason.FORCE_RATIO]: at least `victory.forceRatio` times the counters in play of the others, who
 *    have some in play (with none, only the annihilation can decide).
 * 4. [VictoryReason.HOLD_ALL_CITIES]: it holds every city of some [CityVictoryCondition.HoldAll].
 * 5. [VictoryReason.HOLD_CITIES_AT_END]: from the last turn of the campaign on, it holds the minimum of some
 *    [CityVictoryCondition.HoldAtLeastAtEnd].
 *
 * The condition of highest priority that some coalition meets decides, whatever the others meet. Only if more
 * than one coalition meets that same condition is the game a draw ([DrawReason.SIMULTANEOUS_VICTORY]). The
 * draw at the end of the campaign is the engine's, when nobody won.
 */
object Victory {
    /** Checks the conditions at the end of the turn of [state] and saves the result, if any. */
    fun endOfTurn(
        context: GameContext,
        state: GameState,
    ): ActionResult.Applied {
        val result = judge(context, state) ?: return ActionResult.Applied(state)
        return ActionResult.Applied(state.copy(result = result))
    }

    /** The result the conditions give for [state] at the end of its turn, or null if nobody has won. */
    fun judge(
        context: GameContext,
        state: GameState,
    ): GameResult? {
        val coalitions = coalitions(context)
        for ((reason, metBy) in conditions(context, state, coalitions)) {
            val winners = coalitions.filter(metBy)
            when {
                winners.size == 1 -> return GameResult.Won(winners.single(), reason, state.turn)
                winners.size > 1 -> return GameResult.Drawn(state.turn, DrawReason.SIMULTANEOUS_VICTORY)
            }
        }
        return null
    }

    /**
     * What decided the game that ended in [state], or null if it has not ended. The result says which condition
     * it was; the names and figures come from the final state, and for a draw by simultaneous victory so does
     * the condition. When the winners meet several conditions of the same kind, it tells the first one.
     */
    fun explain(
        context: GameContext,
        state: GameState,
    ): VictoryDetail? {
        val coalitions = coalitions(context)
        return when (val result = state.result) {
            null -> null
            is GameResult.Won -> explainVictory(context, state, result, coalitions)
            is GameResult.Drawn ->
                when (result.reason) {
                    DrawReason.CAMPAIGN_OVER ->
                        VictoryDetail.CampaignOver(
                            coalitions.flatMap { coalition ->
                                context.cityVictory
                                    .filterIsInstance<CityVictoryCondition.HoldAtLeastAtEnd>()
                                    .filter { it.appliesTo(coalition) }
                                    .map { standing(state, coalition, it) }
                            },
                        )
                    DrawReason.SIMULTANEOUS_VICTORY ->
                        conditions(context, state, coalitions)
                            .firstOrNull { (_, metBy) -> coalitions.count(metBy) > 1 }
                            ?.let { (reason, metBy) ->
                                val standings =
                                    if (reason == VictoryReason.HOLD_CITIES_AT_END) {
                                        coalitions.filter(metBy).mapNotNull { metGoal(context, state, it) }
                                    } else {
                                        emptyList()
                                    }
                                VictoryDetail.Simultaneous(reason, standings)
                            }
                }
        }
    }

    private fun explainVictory(
        context: GameContext,
        state: GameState,
        result: GameResult.Won,
        coalitions: List<List<Side>>,
    ): VictoryDetail? {
        val losers = coalitions.filter { it != result.sides }.flatten()
        return when (result.reason) {
            VictoryReason.SURRENDER ->
                VictoryDetail.Surrender(
                    majorsWithCities(context.map, context.catalog, losers, state::sideOfOrNull).map { it.id },
                )
            VictoryReason.ANNIHILATION -> VictoryDetail.Annihilation(losers)
            VictoryReason.FORCE_RATIO ->
                VictoryDetail.ForceRatio(
                    counters = countersInPlay(context, state, result.sides),
                    enemyCounters = countersInPlay(context, state, losers),
                )
            VictoryReason.HOLD_ALL_CITIES ->
                context.cityVictory
                    .filterIsInstance<CityVictoryCondition.HoldAll>()
                    .firstOrNull { held(state, result.sides, it.cities) == it.cities.size }
                    ?.let { VictoryDetail.KeyCities(it.cities) }
            VictoryReason.HOLD_CITIES_AT_END ->
                metGoal(context, state, result.sides)?.let(VictoryDetail::EndGoal)
        }
    }

    /** How [coalition] stands in the first goal of the end of the campaign it meets. */
    private fun metGoal(
        context: GameContext,
        state: GameState,
        coalition: List<Side>,
    ): GoalStanding? =
        context.cityVictory
            .filterIsInstance<CityVictoryCondition.HoldAtLeastAtEnd>()
            .filter { it.appliesTo(coalition) }
            .map { standing(state, coalition, it) }
            .firstOrNull { it.held >= it.minimum }

    private fun standing(
        state: GameState,
        coalition: List<Side>,
        goal: CityVictoryCondition.HoldAtLeastAtEnd,
    ) = GoalStanding(coalition, held(state, coalition, goal.cities), goal.cities.size, goal.minimum)

    /** How many of [cities] [coalition] controls. */
    private fun held(
        state: GameState,
        coalition: List<Side>,
        cities: List<CityId>,
    ): Int = cities.count { state.controllerOf(it) in coalition }

    /** The coalitions of a game with every belligerent side: groups of sides allied with each other, in side order. */
    fun coalitions(): List<List<Side>> = coalitionsOf(BELLIGERENT_SIDES)

    /**
     * The coalitions of the game of [context]: groups of the sides that play it allied with each other, in side
     * order. A side without active nations is no rival and does not stop the others from winning.
     */
    fun coalitions(context: GameContext): List<List<Side>> = coalitionsOf(context.playingSides)

    private fun coalitionsOf(sides: List<Side>): List<List<Side>> {
        val groups = mutableListOf<MutableList<Side>>()
        for (side in sides) {
            val group = groups.firstOrNull { it.first().isAlliedWith(side) }
            if (group != null) group += side else groups += mutableListOf(side)
        }
        return groups
    }

    /**
     * Counters of [sides] in play: on the board or carried, of every nation fighting for them now, at war or
     * not. Counters in reserve, waiting for the deployment or eliminated are not in play.
     */
    fun countersInPlay(
        context: GameContext,
        state: GameState,
        sides: Collection<Side>,
    ): Int =
        state.counters.count { (id, location) ->
            (location is CounterLocation.OnMap || location is CounterLocation.Aboard) &&
                context.counter(id)?.let { state.sideOfOrNull(it.nation) in sides } == true
        }

    /**
     * Whether [sides] still have counters to come: waiting for the initial deployment, or in the reserve with an
     * arrival by turn after the current one and not after the last turn of the setup, of a nation that fights
     * for them now and is not conquered. Key city bonuses do not count: they depend on holding a city.
     */
    fun hasCountersToCome(
        context: GameContext,
        state: GameState,
        sides: Collection<Side>,
    ): Boolean {
        val schedule = context.reinforcementSchedule
        val conquered = mutableMapOf<NationId, Boolean>()
        return state.counters.any { (id, location) ->
            val nation = context.counter(id)?.nation
            when {
                nation == null || state.sideOfOrNull(nation) !in sides -> false
                location is CounterLocation.PendingDeployment -> true
                location != CounterLocation.Reserve -> false
                else -> {
                    val turn = (schedule.arrivalOf(id) as? Arrival.OnTurn)?.turn
                    turn != null &&
                        turn > state.turn &&
                        turn <= context.setup.lastTurn &&
                        !conquered.getOrPut(nation) { Conquest.isConquered(context, state, nation) }
                }
            }
        }
    }

    /**
     * Whether [sides] have surrendered: every major nation (catalog role) fighting for them now that has a
     * territory with cities on the map is conquered. Majors without such a territory (a nation off the map)
     * do not count; sides without any major that counts never surrender.
     */
    fun hasSurrendered(
        context: GameContext,
        state: GameState,
        sides: Collection<Side>,
    ): Boolean {
        val majors = majorsWithCities(context.map, context.catalog, sides, state::sideOfOrNull)
        return majors.isNotEmpty() && majors.all { Conquest.isConquered(context, state, it.id) }
    }

    /**
     * What makes each coalition of a game of [setup] surrender: the nations [hasSurrendered] counts, as the game
     * starts. A coalition that never surrenders is left out. [map] is the whole map or that of the game.
     */
    fun surrenderGoals(
        map: HexMap,
        catalog: NationCatalog,
        setup: GameSetup,
    ): List<SurrenderGoal> {
        val played = ScenarioMap.crop(map, setup.region)
        val coalitions = coalitionsOf(setup.sidesOfTheGame(catalog))
        // Alone, a coalition has nobody to surrender to.
        if (coalitions.size < 2) return emptyList()
        return coalitions
            .map { coalition ->
                val majors = majorsWithCities(played, catalog, coalition) { setup.startingSideOf(it, catalog) }
                SurrenderGoal(coalition, majors.map { it.id })
            }.filter { it.nations.isNotEmpty() }
    }

    /**
     * The major nations that fight for [sides], as [sideOf] tells, and have a territory with cities on [map], in
     * the order of the catalog.
     */
    private fun majorsWithCities(
        map: HexMap,
        catalog: NationCatalog,
        sides: Collection<Side>,
        sideOf: (NationId) -> Side?,
    ): List<Nation> {
        val withCities = TerritoryCities.of(map).filterValues { it.isNotEmpty() }.keys
        return catalog.nations.filter { nation ->
            nation.role == NationRole.MAJOR &&
                sideOf(nation.id) in sides &&
                map.territoriesOf(nation.id).any { it.id in withCities }
        }
    }

    /**
     * The cities that measure how much each side weighed: those of the first
     * [CityVictoryCondition.HoldAtLeastAtEnd] of the game or, if it has none, every city of the map.
     */
    fun objectiveCities(
        context: GameContext,
        state: GameState,
    ): Collection<CityId> =
        context.cityVictory
            .filterIsInstance<CityVictoryCondition.HoldAtLeastAtEnd>()
            .firstOrNull()
            ?.cities ?: state.cityOwners.keys

    /**
     * What each of [sides] (the winners of the game, by default) holds now: its objective cities
     * ([objectiveCities]) and its counters in play. Allied sides win together; this says who weighed more,
     * and does not pick one.
     */
    fun breakdown(
        context: GameContext,
        state: GameState,
        sides: List<Side> = (state.result as? GameResult.Won)?.sides.orEmpty(),
    ): List<SideShare> {
        val objectives = objectiveCities(context, state)
        return sides.map { side ->
            SideShare(
                side = side,
                objectiveCities = Conquest.cityCount(state, side, objectives),
                countersInPlay = countersInPlay(context, state, listOf(side)),
            )
        }
    }

    /**
     * Conditions in order of priority, each with the test a coalition has to pass. Every condition of the same
     * kind counts as one: a coalition holds the cities if it holds those of any of them.
     */
    private fun conditions(
        context: GameContext,
        state: GameState,
        coalitions: List<List<Side>>,
    ): List<Pair<VictoryReason, (List<Side>) -> Boolean>> {
        val counters = coalitions.associateWith { countersInPlay(context, state, it) }
        val toCome = coalitions.filter { hasCountersToCome(context, state, it) }
        val surrendered = coalitions.filter { hasSurrendered(context, state, it) }
        val ratio = context.ruleset.config.victory.forceRatio

        fun others(coalition: List<Side>) = coalitions.filter { it != coalition }

        fun enemyCounters(coalition: List<Side>) = others(coalition).sumOf { counters.getValue(it) }

        val cityConditions = context.cityVictory
        val holdAll = cityConditions.filterIsInstance<CityVictoryCondition.HoldAll>()
        // The majority only counts from the last turn of the campaign on.
        val holdAtEnd =
            if (state.turn >= context.setup.lastTurn) {
                cityConditions.filterIsInstance<CityVictoryCondition.HoldAtLeastAtEnd>()
            } else {
                emptyList()
            }
        return listOf(
            VictoryReason.SURRENDER to { c -> others(c).let { it.isNotEmpty() && it.all(surrendered::contains) } },
            VictoryReason.ANNIHILATION to
                { c -> counters.getValue(c) > 0 && enemyCounters(c) == 0 && others(c).none(toCome::contains) },
            VictoryReason.FORCE_RATIO to
                { c -> enemyCounters(c) > 0 && counters.getValue(c) >= ratio * enemyCounters(c) },
            VictoryReason.HOLD_ALL_CITIES to { c -> holdAll.any { held(state, c, it.cities) == it.cities.size } },
            VictoryReason.HOLD_CITIES_AT_END to
                { c -> holdAtEnd.any { it.appliesTo(c) && held(state, c, it.cities) >= it.minimum } },
        )
    }
}

/** What [side] holds when the game is judged: its [objectiveCities] and its [countersInPlay]. */
data class SideShare(
    val side: Side,
    val objectiveCities: Int,
    val countersInPlay: Int,
)

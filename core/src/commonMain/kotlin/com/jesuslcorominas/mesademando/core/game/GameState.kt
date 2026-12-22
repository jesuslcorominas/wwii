package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.combat.CombatLog
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.movement.MovementLog
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.core.transport.TransportLog
import kotlin.jvm.JvmInline

/** Identifier of a phase of the turn (`deployment`, `movement`…). Phases are defined by the ruleset. */
@JvmInline
value class PhaseId(
    val value: String,
) {
    init {
        require(value.isNotBlank()) { "PhaseId must not be blank" }
    }

    override fun toString(): String = value
}

/** Identifier of a ruleset. The game state stores it so that a replay uses the same rules. */
@JvmInline
value class RulesetId(
    val value: String,
) {
    init {
        require(value.isNotBlank()) { "RulesetId must not be blank" }
    }

    override fun toString(): String = value
}

/** Where a game stands: [turn] (0 is the initial deployment), the [side] playing and its [phase]. */
data class TurnPosition(
    val turn: Int,
    val side: Side,
    val phase: PhaseId,
)

/** Where a counter is. Every counter of the catalog has exactly one location. */
sealed interface CounterLocation {
    /** On the board, in [hex]. */
    data class OnMap(
        val hex: HexCoord,
    ) : CounterLocation

    /** Part of the initial deployment, waiting to be placed on a hex of [territory]. */
    data class PendingDeployment(
        val territory: TerritoryId,
    ) : CounterLocation

    /** Not in play yet: a future reinforcement. */
    data object Reserve : CounterLocation

    /** Carried by the transport [carrier]. */
    data class Aboard(
        val carrier: CounterId,
    ) : CounterLocation

    /** Out of the game. Eliminated counters never come back. */
    data object Eliminated : CounterLocation
}

/** What a nation is doing in the war: the [side] it fights for now and whether it is [atWar]. */
data class NationStatus(
    val side: Side,
    val atWar: Boolean,
)

/**
 * The whole state of a game at one moment. Immutable: actions produce a new state through
 * `GameEngine.apply`.
 *
 * Map, catalog, setup and ruleset are referenced by id, not embedded: the engine receives them in a
 * `GameContext` and refuses to apply actions to a state written for other ones.
 */
data class GameState(
    val mapId: String,
    val catalogId: String,
    val setupId: String,
    val rulesetId: RulesetId,
    /** Values of the rules the game is played with, saved whole so a replay never depends on a preset. */
    val rules: RulesConfig,
    /** Seed the game was started with; kept to identify the game, the generator runs from [rng]. */
    val seed: Long,
    val rng: RngState,
    val position: TurnPosition,
    /**
     * Order the sides play in the current turn, decided when the turn started (by initiative, if the rules
     * say so). It always contains the active side, and the next turn may need it to break initiative ties.
     */
    val turnOrder: List<Side>,
    /** Location of every counter of the catalog. */
    val counters: Map<CounterId, CounterLocation>,
    /** Nation that controls each city of the map. */
    val cityOwners: Map<CityId, NationId>,
    /** Side and war status of every nation of the catalog. */
    val nations: Map<NationId, NationStatus>,
    /** What the active side has moved this turn and the combats its moves force (see `Movement`). */
    val movement: MovementLog = MovementLog(),
    /** The counters that have fought this turn of the active side (see `Combat`). */
    val combat: CombatLog = CombatLog(),
    /** What the active side has spent on transport this turn (see `Transport`). */
    val transport: TransportLog = TransportLog(),
    /** How the game ended, or null while it is being played. A finished game accepts no more actions. */
    val result: GameResult? = null,
) {
    val turn: Int get() = position.turn
    val activeSide: Side get() = position.side
    val phase: PhaseId get() = position.phase
    val isOver: Boolean get() = result != null

    fun locationOf(counter: CounterId): CounterLocation? = counters[counter]

    /** Counters on [hex], ordered by id. */
    fun countersAt(hex: HexCoord): List<CounterId> = countersWhere { it == CounterLocation.OnMap(hex) }

    /** Counters carried by [carrier], ordered by id. */
    fun countersAboard(carrier: CounterId): List<CounterId> = countersWhere { it == CounterLocation.Aboard(carrier) }

    /** Counters at [location], ordered by id. */
    fun countersIn(location: CounterLocation): List<CounterId> = countersWhere { it == location }

    /** Side [nation] fights for now, or null if the nation is not in the game. */
    fun sideOfOrNull(nation: NationId): Side? = nations[nation]?.side

    /** Side [nation] fights for now. Throws [IllegalArgumentException] if the nation is not in the game. */
    fun sideOf(nation: NationId): Side = requireNotNull(sideOfOrNull(nation)) { "Nation $nation is not in the game" }

    fun isAtWar(nation: NationId): Boolean = nations[nation]?.atWar == true

    fun ownerOf(city: CityId): NationId? = cityOwners[city]

    /** Side that controls [city] now, through the nation that owns it. */
    fun controllerOf(city: CityId): Side? = ownerOf(city)?.let(::sideOfOrNull)

    fun withCounter(
        counter: CounterId,
        location: CounterLocation,
    ): GameState = copy(counters = counters + (counter to location))

    fun withCityOwner(
        city: CityId,
        owner: NationId,
    ): GameState = copy(cityOwners = cityOwners + (city to owner))

    fun withNation(
        nation: NationId,
        status: NationStatus,
    ): GameState = copy(nations = nations + (nation to status))

    private fun countersWhere(predicate: (CounterLocation) -> Boolean): List<CounterId> =
        counters.filterValues(predicate).keys.sortedBy { it.value }
}

/**
 * This state with collections of its own, not shared with whoever built it. The engine takes one on entry,
 * so a caller that changes its list or map afterwards cannot change a game (see ADR 0027).
 */
internal fun GameState.ownCopy(): GameState =
    copy(
        turnOrder = turnOrder.toList(),
        counters = counters.toMap(),
        cityOwners = cityOwners.toMap(),
        nations = nations.toMap(),
        movement =
            movement.copy(
                moved = movement.moved.toSet(),
                mustAttack =
                    movement.mustAttack.mapValues {
                        it.value.toList()
                    },
            ),
        combat =
            combat.copy(
                fought = combat.fought.toSet(),
                pendingAdvance =
                    combat.pendingAdvance?.let {
                        it.copy(
                            hexes = it.hexes.toList(),
                            counters = it.counters.toList(),
                        )
                    },
            ),
        transport =
            transport.copy(
                spent = transport.spent.toMap(),
                bridgeCrossings = transport.bridgeCrossings.toMap(),
            ),
        result = (result as? GameResult.Won)?.let { it.copy(sides = it.sides.toList()) } ?: result,
    )

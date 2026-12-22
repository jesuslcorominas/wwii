package com.jesuslcorominas.mesademando.core.transport

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.Rejection
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.TurnPosition
import com.jesuslcorominas.mesademando.core.map.City
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.Hex
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.HexMap
import com.jesuslcorominas.mesademando.core.map.Strait
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.map.Territory
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.map.TerritoryKind
import com.jesuslcorominas.mesademando.core.movement.MovementLog
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.DelayedEntry
import com.jesuslcorominas.mesademando.core.ruleset.EmbarkCost
import com.jesuslcorominas.mesademando.core.ruleset.MountainMovement
import com.jesuslcorominas.mesademando.core.ruleset.PassOverRule
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.core.ruleset.StraitBridge
import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import com.jesuslcorominas.mesademando.core.ruleset.TransportRules
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrder
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrderRule
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrderSegment
import com.jesuslcorominas.mesademando.core.ruleset.WarEntryRules
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import kotlin.test.assertIs

/**
 * An invented board for the transport tests (axial coordinates: a hex touches (q±1, r), (q, r-1),
 * (q+1, r-1), (q-1, r+1) and (q, r+1)):
 *
 * ```
 *        q: 0 1 2 3 4 5 6 7 8
 *   r=0     A A a A A ~ B B B
 *   r=1     A A A A A ~ B B B
 *   r=2     A A A A A ~ B B b
 *   r=3     ~ ~ ~ ~ S ~ ~ ~ ~
 *   r=4     R R R R R N N ~ ~
 *   r=5     R R R R R N N ~ ~
 * ```
 *
 * A = Alfa (axis), B = Bravo (western allies), R = Red (USSR, out of the war until turn 3), N = Neutria
 * (neutral); ~ = sea, S = strait between (4,2) and (4,4); lowercase = airport without a city. Cities
 * (with their airports): alfa (0,0), bravo (7,0), red (0,5), neutria (6,5).
 */
object TransportWorld {
    val AA = NationId("AA")
    val BB = NationId("BB")
    val RR = NationId("RR")
    val NN = NationId("NN")

    private val ROWS =
        listOf(
            "AAaAA~BBB",
            "AAAAA~BBB",
            "AAAAA~BBb",
            "~~~~S~~~~",
            "RRRRRNN~~",
            "RRRRRNN~~",
        )

    val STRAIT = HexCoord(4, 3)
    val NORTH_SHORE = HexCoord(4, 2)
    val SOUTH_SHORE = HexCoord(4, 4)

    private val CITIES =
        mapOf(
            HexCoord(0, 0) to "alfa",
            HexCoord(7, 0) to "bravo",
            HexCoord(0, 5) to "red",
            HexCoord(6, 5) to "neutria",
        )

    /** Two straits, (3,3) and (4,3), that both join (4,2) with (3,4), for [map] with `twinStraits`. */
    val TWIN_SHORES = HexCoord(4, 2) to HexCoord(3, 4)

    /** The board; with [twinStraits], (3,3) and (4,3) are two straits joining the same shores [TWIN_SHORES]. */
    fun map(twinStraits: Boolean = false): HexMap {
        val territories =
            listOf(
                Territory(TerritoryId("AA"), AA, TerritoryKind.HOMELAND, "Alfa"),
                Territory(TerritoryId("BB"), BB, TerritoryKind.HOMELAND, "Bravo"),
                Territory(TerritoryId("RR"), RR, TerritoryKind.HOMELAND, "Red"),
                Territory(TerritoryId("NN"), NN, TerritoryKind.HOMELAND, "Neutria"),
            )
        val hexes =
            ROWS.flatMapIndexed { r, row ->
                row.mapIndexed { q, code ->
                    val coord = HexCoord(q, r)
                    val twin = twinStraits && (code == 'S' || coord == HexCoord(3, 3))
                    when {
                        twin -> Hex(coord, Terrain.SEA, strait = Strait(TWIN_SHORES.first, TWIN_SHORES.second))
                        code == 'S' -> Hex(coord, Terrain.SEA, strait = Strait(NORTH_SHORE, SOUTH_SHORE))
                        code == '~' -> Hex(coord, Terrain.SEA)
                        else ->
                            Hex(
                                coord,
                                Terrain.LAND,
                                territory = TerritoryId(code.uppercase().repeat(2)),
                                city = CITIES[coord]?.let { City(CityId(it), it) },
                                airport = code.isLowerCase(),
                            )
                    }
                }
            }
        return HexMap.build("transport-test", "Transport test", territories, hexes, emptyList())
    }

    private const val CATALOG =
        """
        {
          "formatVersion": 2, "id": "transport-test", "name": "Transport test",
          "nations": [
            { "id": "AA", "name": "Alfa", "role": "major", "side": "axis" },
            { "id": "BB", "name": "Bravo", "role": "major", "side": "western_allies" },
            { "id": "RR", "name": "Red", "role": "major", "side": "ussr" },
            {
              "id": "NN", "name": "Neutria", "role": "neutral", "side": "neutral",
              "joinsWhenAttacked": { "axis": "western_allies", "western_allies": "axis", "ussr": "axis" }
            }
          ],
          "counters": [
            { "nation": "AA", "type": "land", "count": 6 },
            { "nation": "AA", "type": "naval", "count": 2 },
            { "nation": "AA", "type": "air", "count": 2 },
            { "nation": "BB", "type": "land", "count": 4 },
            { "nation": "BB", "type": "naval", "count": 2 },
            { "nation": "BB", "type": "air", "count": 1 },
            { "nation": "RR", "type": "land", "count": 3 },
            { "nation": "NN", "type": "land", "count": 1 }
          ]
        }
        """

    private const val SETUP =
        """
        {
          "formatVersion": 1, "id": "transport-test", "name": "Transport test", "catalog": "transport-test",
          "turns": 4,
          "deployment": [
            { "nation": "AA", "territory": "AA", "land": 6, "naval": 2, "air": 2 },
            { "nation": "BB", "territory": "BB", "land": 4, "naval": 2, "air": 1 },
            { "nation": "RR", "territory": "RR", "land": 3 },
            { "nation": "NN", "territory": "NN", "land": 1 }
          ]
        }
        """

    /**
     * Classic kind of transport: one land counter per ship and plane, 1 point to go aboard and 1 to get
     * off, no strait bridge. The USSR stays out of the war until turn 3 unless it is attacked.
     */
    val classic: RulesConfig =
        TestRulesets.scaled().config.copy(
            turnOrder =
                TurnOrder(
                    listOf(TurnOrderSegment(1, TurnOrderRule.Fixed(listOf(Side.AXIS, Side.WESTERN_ALLIES, Side.USSR)))),
                ),
            warEntry = WarEntryRules(listOf(DelayedEntry(RR, earliestTurn = 3, unlessAttacked = true))),
            transport = TransportRules(1, 1, EmbarkCost.Points(1, 1), straitBridge = null),
        )

    /** Advanced kind: two land counters per ship, the whole movement to travel and a bridge of 2 per turn, cost 1. */
    val advanced: RulesConfig =
        classic.copy(
            mountain = classic.mountain.copy(movement = MountainMovement.CostPerHex(2)),
            passOver = PassOverRule.OwnSurface(1),
            transport = TransportRules(2, 1, EmbarkCost.WholeMovement, StraitBridge(2, 1)),
        )

    /** [rules] with the USSR out of the war until turn 3 even if attacked: nobody may enter it. */
    fun closedUssr(rules: RulesConfig): RulesConfig =
        rules.copy(warEntry = WarEntryRules(listOf(DelayedEntry(RR, earliestTurn = 3, unlessAttacked = false))))

    fun context(
        rules: RulesConfig = classic,
        twinStraits: Boolean = false,
    ): GameContext {
        val catalog = CatalogJson.decode(CATALOG)
        return GameContext(map(twinStraits), catalog, SetupJson.decode(SETUP, catalog), StandardRuleset(rules))
    }

    fun counter(
        nation: NationId,
        code: Char,
        number: Int,
    ) = CounterId("${nation.value}-$code${number.toString().padStart(2, '0')}")

    /** Turn 1, movement phase of [side], with [placed] counters on the board and the rest in the reserve. */
    fun state(
        context: GameContext,
        placed: Map<CounterId, HexCoord>,
        side: Side = Side.AXIS,
    ): GameState {
        val start = GameEngine(context).start(seed = 1)
        val counters =
            start.counters.mapValues { (id, _) ->
                placed[id]?.let { CounterLocation.OnMap(it) }
                    ?: CounterLocation.Reserve
            }
        return start.copy(
            position = TurnPosition(1, side, StandardRuleset.MOVEMENT),
            turnOrder = listOf(Side.AXIS, Side.WESTERN_ALLIES, Side.USSR),
            counters = counters,
        )
    }

    /** [state] as the next turn of the same side would find it: both turn logs empty. */
    fun nextTurn(state: GameState): GameState = state.copy(movement = MovementLog(), transport = TransportLog())
}

/** A context and a state to apply actions to, through the engine like a real game. */
class TransportGame(
    val context: GameContext,
    var state: GameState,
) {
    private val engine = GameEngine(context)

    fun apply(action: GameAction): ActionResult = engine.apply(state, action)

    /** Applies [action], which must be legal, and keeps the new state. */
    fun play(action: GameAction): ActionResult.Applied {
        val result = assertIs<ActionResult.Applied>(apply(action), "$action")
        state = result.state
        return result
    }

    /** The reason [action] is rejected; the state stays as it was. */
    fun rejection(action: GameAction): Rejection = assertIs<ActionResult.Rejected>(apply(action), "$action").reason
}

package com.jesuslcorominas.mesademando.core.conquest

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.TurnPosition
import com.jesuslcorominas.mesademando.core.map.City
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.Hex
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.HexMap
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.map.Territory
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.map.TerritoryKind
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.CityCaptureRule
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrder
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrderRule
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrderSegment
import com.jesuslcorominas.mesademando.core.ruleset.WarEntryRules
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson

/**
 * An invented board for the conquest tests (axial coordinates: a hex touches (q±1, r), (q, r-1),
 * (q+1, r-1), (q-1, r+1) and (q, r+1)):
 *
 * ```
 *        q: 0 1 2 3 4 5 6 7
 *   r=0     A A A b B B R R
 *   r=1     a A A B b B R r
 *   r=2     A A A B B b R R
 *   r=3     ~ ~ ~ ~ ~ ~ ~ ~
 *   r=4     c C ~ d ~ n N ~
 *   r=5     C c ~ ~ ~ N E ~
 * ```
 *
 * A = Alfa (axis), B = Bravo (western allies), C = Bravo's colony (two cities), D = Bravo's island of one
 * city, E = Bravo's possession without cities, R = Red (USSR, allied with Bravo), N = Neutria (neutral);
 * ~ = sea. Lowercase marks a city: `alfa` (0,1), `bravo-c` (3,0), `bravo-a` (4,1, inland), `bravo-b`
 * (5,2, on the coast), `red` (7,1), `col-a` (0,4), `col-b` (1,5), `isle` (3,4, no land neighbours) and
 * `neutria` (5,4).
 */
object ConquestWorld {
    val AA = NationId("AA")
    val BB = NationId("BB")
    val RR = NationId("RR")
    val NN = NationId("NN")

    val HOME = TerritoryId("BB")
    val COLONY = TerritoryId("BB-COL")
    val ISLAND = TerritoryId("BB-ISL")
    val EMPTY = TerritoryId("BB-EMP")

    val ALFA = CityId("alfa")
    val BRAVO_A = CityId("bravo-a")
    val BRAVO_B = CityId("bravo-b")
    val BRAVO_C = CityId("bravo-c")
    val RED = CityId("red")
    val COL_A = CityId("col-a")
    val COL_B = CityId("col-b")
    val ISLE = CityId("isle")
    val NEUTRIA = CityId("neutria")

    /** Every city of Bravo, in all its territories. */
    val BRAVO_CITIES = listOf(BRAVO_A, BRAVO_B, BRAVO_C, COL_A, COL_B, ISLE)

    private val ROWS =
        listOf(
            "AAAbBBRR",
            "aAABbBRr",
            "AAABBbRR",
            "~~~~~~~~",
            "cC~d~nN~",
            "Cc~~~NE~",
        )

    private val CITIES =
        mapOf(
            HexCoord(0, 1) to ALFA,
            HexCoord(3, 0) to BRAVO_C,
            HexCoord(4, 1) to BRAVO_A,
            HexCoord(5, 2) to BRAVO_B,
            HexCoord(7, 1) to RED,
            HexCoord(0, 4) to COL_A,
            HexCoord(1, 5) to COL_B,
            HexCoord(3, 4) to ISLE,
            HexCoord(5, 4) to NEUTRIA,
        )

    private val TERRITORIES =
        mapOf(
            'A' to TerritoryId("AA"),
            'B' to HOME,
            'C' to COLONY,
            'D' to ISLAND,
            'E' to EMPTY,
            'R' to TerritoryId("RR"),
            'N' to TerritoryId("NN"),
        )

    fun map(): HexMap {
        val territories =
            listOf(
                Territory(TerritoryId("AA"), AA, TerritoryKind.HOMELAND, "Alfa"),
                Territory(HOME, BB, TerritoryKind.HOMELAND, "Bravo"),
                Territory(COLONY, BB, TerritoryKind.COLONY, "Bravo colony"),
                Territory(ISLAND, BB, TerritoryKind.POSSESSION, "Bravo island"),
                Territory(EMPTY, BB, TerritoryKind.POSSESSION, "Bravo empty"),
                Territory(TerritoryId("RR"), RR, TerritoryKind.HOMELAND, "Red"),
                Territory(TerritoryId("NN"), NN, TerritoryKind.HOMELAND, "Neutria"),
            )
        val hexes =
            ROWS.flatMapIndexed { r, row ->
                row.mapIndexed { q, code ->
                    val coord = HexCoord(q, r)
                    if (code == '~') {
                        Hex(coord, Terrain.SEA)
                    } else {
                        Hex(
                            coord,
                            Terrain.LAND,
                            territory = TERRITORIES.getValue(code.uppercaseChar()),
                            city = CITIES[coord]?.let { City(it, it.value) },
                        )
                    }
                }
            }
        return HexMap.build("conquest-test", "Conquest test", territories, hexes)
    }

    private const val CATALOG =
        """
        {
          "formatVersion": 2, "id": "conquest-test", "name": "Conquest test",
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
            { "nation": "AA", "type": "naval", "count": 1 },
            { "nation": "BB", "type": "land", "count": 3 },
            { "nation": "BB", "type": "air", "count": 1 },
            { "nation": "RR", "type": "land", "count": 2 },
            { "nation": "NN", "type": "land", "count": 1 }
          ]
        }
        """

    private const val SETUP =
        """
        {
          "formatVersion": 1, "id": "conquest-test", "name": "Conquest test", "catalog": "conquest-test",
          "turns": 4,
          "deployment": [
            { "nation": "AA", "territory": "AA", "land": 6, "naval": 1 },
            { "nation": "BB", "territory": "BB", "land": 3, "air": 1 },
            { "nation": "RR", "territory": "RR", "land": 2 },
            { "nation": "NN", "territory": "NN", "land": 1 }
          ]
        }
        """

    val ORDER = listOf(Side.AXIS, Side.WESTERN_ALLIES, Side.USSR)

    fun rules(capture: CityCaptureRule): RulesConfig =
        TestRulesets.scaled().config.copy(
            turnOrder = TurnOrder(listOf(TurnOrderSegment(1, TurnOrderRule.Fixed(ORDER)))),
            warEntry = WarEntryRules(emptyList()),
            cityCapture = capture,
        )

    /** The context of this board; [configure] changes the rules (the victory tests use it). */
    fun context(
        capture: CityCaptureRule = CityCaptureRule.OCCUPIED_AT_END_OF_TURN,
        configure: (RulesConfig) -> RulesConfig = { it },
    ): GameContext {
        val catalog = CatalogJson.decode(CATALOG)
        return GameContext(map(), catalog, SetupJson.decode(SETUP, catalog), StandardRuleset(configure(rules(capture))))
    }

    fun land(
        nation: NationId,
        number: Int,
    ) = CounterId("${nation.value}-L${number.toString().padStart(2, '0')}")

    /**
     * Turn 1, end phase of [side], with [placed] counters on the board, every other counter in the reserve
     * and the cities of [owners] already in other hands.
     */
    fun state(
        context: GameContext,
        placed: Map<CounterId, HexCoord>,
        side: Side = Side.AXIS,
        owners: Map<CityId, NationId> = emptyMap(),
    ): GameState {
        val start = GameEngine(context).start(seed = 1)
        return start.copy(
            position = TurnPosition(1, side, StandardRuleset.END),
            turnOrder = ORDER,
            counters =
                start.counters.mapValues { (id, _) ->
                    placed[id]?.let { CounterLocation.OnMap(it) } ?: CounterLocation.Reserve
                },
            cityOwners = start.cityOwners + owners,
        )
    }

    fun hexOf(city: CityId): HexCoord = requireNotNull(map().cityHex(city))
}

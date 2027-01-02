package com.jesuslcorominas.mesademando.core.movement

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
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
import com.jesuslcorominas.mesademando.core.map.Strait
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.map.Territory
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.map.TerritoryKind
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.DelayedEntry
import com.jesuslcorominas.mesademando.core.ruleset.MountainMovement
import com.jesuslcorominas.mesademando.core.ruleset.PassOverRule
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrder
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrderRule
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrderSegment
import com.jesuslcorominas.mesademando.core.ruleset.WarEntryRules
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson

/**
 * An invented board for the movement tests (axial coordinates: q is the column, r the row; a hex
 * touches the two hexes beside it, (q, r-1) and (q+1, r-1) above, and (q-1, r+1) and (q, r+1) below):
 *
 * ```
 *        q: 0 1 2 3 4 5 6 7 8
 *   r=0     A A|A A A B B B ~
 *   r=1     A L A a A B B B ~
 *   r=2     A A A a A B b B ~
 *   r=3     ~ ~ ~ ~ S ~ ~ ~ ~
 *   r=4     R R R R R N N ~ ~
 *   r=5     R R R R R N N ~ ~
 *   r=6     R R R R R N N ~ ~
 * ```
 *
 * A = Alfa (axis), B = Bravo (western allies), R = Red (USSR, out of the war until turn 3 unless
 * attacked), N = Neutria (neutral); lowercase = mountain, L = lake, ~ = sea, S = strait between (4,2)
 * and (4,4), `|` = river between (1,0) and (2,0).
 */
object MovementWorld {
    val AA = NationId("AA")
    val BB = NationId("BB")
    val RR = NationId("RR")
    val NN = NationId("NN")

    private val ROWS =
        listOf(
            "AAAAABBB~",
            "ALAaABBB~",
            "AAAaABbB~",
            "~~~~S~~~~",
            "RRRRRNN~~",
            "RRRRRNN~~",
            "RRRRRNN~~",
        )

    val STRAIT = HexCoord(4, 3)
    val RIVER = HexCoord(1, 0) to HexCoord(2, 0)

    private val CITIES =
        mapOf(
            HexCoord(0, 0) to "alfa",
            HexCoord(7, 0) to "bravo",
            HexCoord(0, 5) to "red",
            HexCoord(6, 5) to "neutria",
        )

    fun map(): HexMap {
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
                    val city = CITIES[coord]?.let { City(CityId(it), it) }
                    when (code) {
                        '~' -> Hex(coord, Terrain.SEA)
                        'L' -> Hex(coord, Terrain.LAKE)
                        'S' -> Hex(coord, Terrain.SEA, strait = Strait(HexCoord(4, 2), HexCoord(4, 4)))
                        else ->
                            Hex(
                                coord,
                                Terrain.LAND,
                                territory = TerritoryId(code.uppercase().repeat(2)),
                                mountain = code.isLowerCase(),
                                city = city,
                            )
                    }
                }
            }
        return HexMap.build("movement-test", "Movement test", territories, hexes, listOf(RIVER))
    }

    private const val CATALOG =
        """
        {
          "formatVersion": 2, "id": "movement-test", "name": "Movement test",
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
          "formatVersion": 1, "id": "movement-test", "name": "Movement test", "catalog": "movement-test",
          "turns": 4,
          "deployment": [
            { "nation": "AA", "territory": "AA", "land": 6, "naval": 2, "air": 2 },
            { "nation": "BB", "territory": "BB", "land": 4, "naval": 2, "air": 1 },
            { "nation": "RR", "territory": "RR", "land": 3 },
            { "nation": "NN", "territory": "NN", "land": 1 }
          ]
        }
        """

    /** Rules of the classic kind: a one-off mountain penalty of 1 and no passing over counters. */
    val classic: RulesConfig =
        TestRulesets.scaled().config.copy(
            turnOrder =
                TurnOrder(
                    listOf(TurnOrderSegment(1, TurnOrderRule.Fixed(listOf(Side.AXIS, Side.WESTERN_ALLIES, Side.USSR)))),
                ),
            warEntry = WarEntryRules(listOf(DelayedEntry(RR, earliestTurn = 3, unlessAttacked = true))),
        )

    /** Rules of the advanced kind: mountains cost 2 each and own surface counters can be passed for 1 more. */
    val advanced: RulesConfig =
        classic.copy(
            mountain = classic.mountain.copy(movement = MountainMovement.CostPerHex(2)),
            passOver = PassOverRule.OwnSurface(1),
        )

    fun context(rules: RulesConfig = classic): GameContext {
        val catalog = CatalogJson.decode(CATALOG)
        return GameContext(map(), catalog, SetupJson.decode(SETUP, catalog), StandardRuleset(rules))
    }

    fun counter(
        nation: NationId,
        code: Char,
        number: Int,
    ) = CounterId("${nation.value}-$code${number.toString().padStart(2, '0')}")

    /**
     * Turn 1, movement phase of [side], with [placed] counters on the board and every other counter in the
     * reserve. Built by hand: the tests are about movement, not about deployment.
     */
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

    fun move(
        side: Side,
        counter: CounterId,
        vararg path: HexCoord,
    ) = GameAction.MoveCounter(side, counter, path.toList())
}

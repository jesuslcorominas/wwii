package com.jesuslcorominas.mesademando.core.diplomacy

import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.DelayedEntry
import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrder
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrderRule
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrderSegment
import com.jesuslcorominas.mesademando.core.ruleset.WarEntryRules
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson

/**
 * Small invented world for the diplomacy tests, one hex per nation in a row:
 *
 * ```
 * (0,0) AX  (1,0) WA  (2,0) SU  (3,0) UM  (4,0) NW  (5,0) NU  (6,0) sea
 * ```
 *
 * - AX: axis major. WA: western allies major. SU: USSR major, out of the war until turn 3 unless attacked.
 * - UM: minor of the USSR side, at war from the start.
 * - US: western allies major, late entry and off the map, enters in turn 4 and cannot be attacked before.
 * - NW: neutral that joins the western allies if the axis attacks it and the axis otherwise.
 * - NU: neutral that joins the USSR if the axis attacks it and the axis otherwise.
 */
object DiplomacyWorld {
    val AX = NationId("AX")
    val WA = NationId("WA")
    val SU = NationId("SU")
    val UM = NationId("UM")
    val US = NationId("US")
    val NW = NationId("NW")
    val NU = NationId("NU")

    val AX_HEX = HexCoord(0, 0)
    val WA_HEX = HexCoord(1, 0)
    val SU_HEX = HexCoord(2, 0)
    val UM_HEX = HexCoord(3, 0)
    val NW_HEX = HexCoord(4, 0)
    val NU_HEX = HexCoord(5, 0)
    val SEA = HexCoord(6, 0)

    private const val MAP =
        """
        {
          "formatVersion": 1, "id": "diplomacy", "name": "Diplomacy test map",
          "territories": [
            { "id": "AX", "nation": "AX", "kind": "homeland", "name": "Axia" },
            { "id": "WA", "nation": "WA", "kind": "homeland", "name": "Westia" },
            { "id": "SU", "nation": "SU", "kind": "homeland", "name": "Sovia" },
            { "id": "UM", "nation": "UM", "kind": "homeland", "name": "Minoria" },
            { "id": "NW", "nation": "NW", "kind": "homeland", "name": "Neutria" },
            { "id": "NU", "nation": "NU", "kind": "homeland", "name": "Nordia" }
          ],
          "hexes": [
            { "q": 0, "r": 0, "terrain": "land", "territory": "AX" },
            { "q": 1, "r": 0, "terrain": "land", "territory": "WA" },
            { "q": 2, "r": 0, "terrain": "land", "territory": "SU" },
            { "q": 3, "r": 0, "terrain": "land", "territory": "UM" },
            { "q": 4, "r": 0, "terrain": "land", "territory": "NW" },
            { "q": 5, "r": 0, "terrain": "land", "territory": "NU" },
            { "q": 6, "r": 0, "terrain": "sea" }
          ]
        }
        """

    private const val CATALOG =
        """
        {
          "formatVersion": 2, "id": "diplomacy", "name": "Diplomacy test catalog",
          "nations": [
            { "id": "AX", "name": "Axia", "role": "major", "side": "axis" },
            { "id": "WA", "name": "Westia", "role": "major", "side": "western_allies" },
            { "id": "US", "name": "Overseas", "role": "major", "side": "western_allies", "lateEntry": true, "offMap": true },
            { "id": "SU", "name": "Sovia", "role": "major", "side": "ussr" },
            { "id": "UM", "name": "Minoria", "role": "minor", "side": "ussr" },
            { "id": "NW", "name": "Neutria", "role": "neutral", "side": "neutral",
              "joinsWhenAttacked": { "axis": "western_allies", "western_allies": "axis", "ussr": "axis" } },
            { "id": "NU", "name": "Nordia", "role": "neutral", "side": "neutral",
              "joinsWhenAttacked": { "axis": "ussr", "western_allies": "axis", "ussr": "axis" } }
          ],
          "counters": [
            { "nation": "AX", "type": "land", "count": 1 },
            { "nation": "WA", "type": "land", "count": 1 },
            { "nation": "US", "type": "land", "count": 1 },
            { "nation": "SU", "type": "land", "count": 1 }
          ]
        }
        """

    private const val SETUP =
        """
        {
          "formatVersion": 1, "id": "diplomacy", "name": "Diplomacy test setup", "catalog": "diplomacy",
          "turns": 6,
          "deployment": [
            { "nation": "AX", "territory": "AX", "land": 1 },
            { "nation": "WA", "territory": "WA", "land": 1 },
            { "nation": "SU", "territory": "SU", "land": 1 }
          ],
          "reinforcements": [ { "turn": 4, "nation": "US", "land": 1 } ]
        }
        """

    val warEntry =
        WarEntryRules(listOf(DelayedEntry(SU, 3, unlessAttacked = true), DelayedEntry(US, 4, unlessAttacked = false)))

    fun context(): GameContext {
        val catalog = CatalogJson.decode(CATALOG)
        val order =
            TurnOrder(
                listOf(TurnOrderSegment(1, TurnOrderRule.Fixed(listOf(Side.AXIS, Side.USSR, Side.WESTERN_ALLIES)))),
            )
        val ruleset = StandardRuleset(TestRulesets.scaled().config.copy(warEntry = warEntry, turnOrder = order))
        return GameContext(MapJson.decode(MAP), catalog, SetupJson.decode(SETUP, catalog), ruleset)
    }

    fun engine(): GameEngine = GameEngine(context())
}

package com.jesuslcorominas.mesademando.core.ruleset

import com.jesuslcorominas.mesademando.core.ruleset.json.RulesJson

/**
 * Two small invented presets for the test map, catalog and setup, not the real ones of `data/rulesets/`.
 * Every block differs between them:
 *
 * - [SCALED]: one die times the factors, fixed order, AA out of the war until turn 3, CC until turn 3, no specials.
 * - [UNIT_ROLLS]: one roll per counter, initiative in turn 2 and another order from turn 3, AA out of the
 *   war until turn 4, two city conditions and two specials of the test setup.
 */
object TestRulesets {
    const val SCALED =
        """
        {
          "formatVersion": 2, "id": "test-scaled", "name": "Scaled test rules",
          "rules": {
            "movement": { "factors": { "land": 5, "naval": 8, "air": 12 }, "riverCrossingCost": 1 },
            "combat": {
              "factors": { "land": 1, "naval": 1, "air": 1 },
              "system": { "type": "scaled_die", "faces": [2, 3, 3, 4, 4, 5], "maxCountersPerSide": 2 },
              "combinedAttack": { "attackerFactor": 3, "defenderFactor": 2, "navalDefenderFactor": 2, "allowedAgainstMountain": false },
              "riverDefenseBonus": 0, "multipleZones": "choose_one", "loser": { "type": "eliminated" }
            },
            "mountain": { "movement": { "type": "penalty_when_crossed", "points": 1 }, "defense": { "type": "multiply_factor", "factor": 2 } },
            "passOver": { "type": "never" },
            "transport": { "navalCapacity": 1, "airCapacity": 1, "embarkCost": { "type": "points", "boarding": 1, "landing": 1 } },
            "turnOrder": [ { "fromTurn": 1, "rule": { "type": "fixed", "sides": ["axis", "western_allies"] } } ],
            "cityCapture": "occupied_or_encircled",
            "cityVictory": [],
            "specials": { "type": "none" },
            "warEntry": [
              { "nation": "AA", "earliestTurn": 3, "unlessAttacked": true },
              { "nation": "CC", "earliestTurn": 3, "unlessAttacked": false }
            ],
            "victory": { "forceRatio": 3, "afterLastTurn": "draw" }
          }
        }
        """

    const val UNIT_ROLLS =
        """
        {
          "formatVersion": 2, "id": "test-unit-rolls", "name": "Unit rolls test rules",
          "rules": {
            "movement": { "factors": { "land": 5, "naval": 8, "air": 12 }, "riverCrossingCost": 1 },
            "combat": {
              "factors": { "land": 5, "naval": 6, "air": 5 },
              "system": { "type": "unit_rolls", "faces": [0, 1, 2, 3, 4, 5, 6, 7, 8, 9] },
              "combinedAttack": { "attackerFactor": 7, "defenderFactor": 5, "navalDefenderFactor": 6, "bothAttackersLostFrom": 8, "allowedAgainstMountain": false },
              "riverDefenseBonus": 1, "multipleZones": "all_engaged",
              "loser": { "type": "retreat", "winnerMayAdvance": true, "friendlyStandCheck": true }
            },
            "mountain": { "movement": { "type": "cost_per_hex", "cost": 2 }, "defense": { "type": "add_to_roll", "bonus": 1 } },
            "passOver": { "type": "own_surface", "extraCost": 1 },
            "transport": {
              "navalCapacity": 2, "airCapacity": 1, "embarkCost": { "type": "whole_movement" },
              "straitBridge": { "countersPerTurn": 2, "cost": 1 }
            },
            "turnOrder": [
              { "fromTurn": 1, "rule": { "type": "fixed", "sides": ["axis", "western_allies"] } },
              { "fromTurn": 2, "rule": { "type": "initiative", "sides": ["axis", "western_allies"], "tieBreak": "reverse_previous_order", "faces": [1, 2, 3, 4, 5, 6] } },
              { "fromTurn": 3, "rule": { "type": "fixed", "sides": ["western_allies", "axis"] } }
            ],
            "cityCapture": "occupied_at_end_of_turn",
            "cityVictory": [
              { "type": "hold_all", "cities": ["alfa-city", "bravo-city"] },
              { "type": "hold_at_least_at_end", "cities": ["alfa-city", "bravo-city", "bravo-port", "colony-town"], "minimum": 3 }
            ],
            "specials": { "type": "only", "ids": ["key-cities", "late-bravo"] },
            "warEntry": [
              { "nation": "AA", "earliestTurn": 4, "unlessAttacked": true },
              { "nation": "CC", "earliestTurn": 3, "unlessAttacked": false }
            ],
            "victory": { "forceRatio": 3, "afterLastTurn": "draw" }
          }
        }
        """

    fun scaled(): RulesPreset = RulesJson.decode(SCALED)

    fun unitRolls(): RulesPreset = RulesJson.decode(UNIT_ROLLS)

    fun all(): List<RulesPreset> = listOf(scaled(), unitRolls())
}

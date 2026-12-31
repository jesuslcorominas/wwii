package com.jesuslcorominas.mesademando.core.game

/**
 * A saved game written by `GameJson` when its format was version 9 (`TestGames.engine().start(2026)` with
 * `TestGames.ACTIONS`, seats and AI profile). Kept literal: it must not change when the encoder does.
 */
const val SAVED_GAME_V9 = """
{
  "formatVersion": 9,
  "initial": {
    "map": "test-small",
    "catalog": "test-small",
    "setup": "test-small",
    "ruleset": "test",
    "rules": {
      "movement": {
        "factors": {
          "land": 5,
          "naval": 8,
          "air": 12
        },
        "riverCrossingCost": 1
      },
      "combat": {
        "factors": {
          "land": 1,
          "naval": 1,
          "air": 1
        },
        "system": {
          "type": "scaled_die",
          "faces": [
            2,
            3,
            3,
            4,
            4,
            5
          ],
          "maxCountersPerSide": 2
        },
        "combinedAttack": {
          "attackerFactor": 3,
          "defenderFactor": 2,
          "navalDefenderFactor": 2,
          "allowedAgainstMountain": false
        },
        "riverDefenseBonus": 0,
        "multipleZones": "choose_one",
        "loser": {
          "type": "eliminated"
        }
      },
      "mountain": {
        "movement": {
          "type": "penalty_when_crossed",
          "points": 1
        },
        "defense": {
          "type": "multiply_factor",
          "factor": 2
        }
      },
      "passOver": {
        "type": "never"
      },
      "transport": {
        "navalCapacity": 1,
        "airCapacity": 1,
        "embarkCost": {
          "type": "points",
          "boarding": 1,
          "landing": 1
        }
      },
      "turnOrder": [
        {
          "fromTurn": 1,
          "rule": {
            "type": "fixed",
            "sides": [
              "axis",
              "western_allies"
            ]
          }
        }
      ],
      "cityCapture": "occupied_or_encircled",
      "cityVictory": [],
      "specials": {
        "type": "none"
      },
      "warEntry": [
        {
          "nation": "AA",
          "earliestTurn": 3,
          "unlessAttacked": true
        },
        {
          "nation": "CC",
          "earliestTurn": 3,
          "unlessAttacked": false
        }
      ],
      "victory": {
        "forceRatio": 3,
        "afterLastTurn": "draw"
      }
    },
    "seed": "2026",
    "rng": "2026",
    "turn": 0,
    "side": "axis",
    "phase": "deployment",
    "turnOrder": [
      "axis",
      "western_allies"
    ],
    "counters": [
      {
        "id": "AA-A01",
        "location": {
          "type": "pending_deployment",
          "territory": "AA"
        }
      },
      {
        "id": "AA-L01",
        "location": {
          "type": "pending_deployment",
          "territory": "AA"
        }
      },
      {
        "id": "AA-L02",
        "location": {
          "type": "pending_deployment",
          "territory": "AA"
        }
      },
      {
        "id": "AA-L03",
        "location": {
          "type": "reserve"
        }
      },
      {
        "id": "BB-L01",
        "location": {
          "type": "pending_deployment",
          "territory": "BB"
        }
      },
      {
        "id": "BB-L02",
        "location": {
          "type": "pending_deployment",
          "territory": "BC"
        }
      },
      {
        "id": "CC-L01",
        "location": {
          "type": "reserve"
        }
      },
      {
        "id": "CC-N01",
        "location": {
          "type": "reserve"
        }
      },
      {
        "id": "CC-N02",
        "location": {
          "type": "reserve"
        }
      }
    ],
    "cities": [
      {
        "city": "alfa-city",
        "nation": "AA"
      },
      {
        "city": "bravo-city",
        "nation": "BB"
      },
      {
        "city": "bravo-port",
        "nation": "BB"
      },
      {
        "city": "colony-town",
        "nation": "BB"
      }
    ],
    "nations": [
      {
        "nation": "AA",
        "side": "axis",
        "atWar": true
      },
      {
        "nation": "BB",
        "side": "western_allies",
        "atWar": true
      },
      {
        "nation": "CC",
        "side": "western_allies",
        "atWar": false
      }
    ]
  },
  "actions": [
    {
      "type": "place_counter",
      "side": "axis",
      "counter": "AA-L01",
      "hex": {
        "q": 0,
        "r": 0
      }
    },
    {
      "type": "place_counter",
      "side": "axis",
      "counter": "AA-L02",
      "hex": {
        "q": 2,
        "r": 0
      }
    },
    {
      "type": "place_counter",
      "side": "axis",
      "counter": "AA-A01",
      "hex": {
        "q": 0,
        "r": 0
      }
    },
    {
      "type": "end_phase",
      "side": "axis"
    },
    {
      "type": "place_counter",
      "side": "western_allies",
      "counter": "BB-L01",
      "hex": {
        "q": 3,
        "r": 0
      }
    },
    {
      "type": "place_counter",
      "side": "western_allies",
      "counter": "BB-L02",
      "hex": {
        "q": 2,
        "r": 3
      }
    },
    {
      "type": "end_phase",
      "side": "western_allies"
    },
    {
      "type": "move_counter",
      "side": "axis",
      "counter": "AA-L02",
      "path": [
        {
          "q": 2,
          "r": 1
        },
        {
          "q": 2,
          "r": 0
        }
      ]
    },
    {
      "type": "end_phase",
      "side": "axis"
    },
    {
      "type": "declare_combat",
      "side": "axis",
      "targets": [
        {
          "q": 3,
          "r": 0
        }
      ],
      "attackers": [
        "AA-L02"
      ]
    },
    {
      "type": "end_phase",
      "side": "axis"
    }
  ],
  "seats": [
    {
      "player": "ai",
      "sides": [
        "western_allies",
        "ussr"
      ]
    },
    {
      "player": "local",
      "sides": [
        "axis"
      ]
    }
  ],
  "aiProfile": "hard"
}
"""

/** The state [SAVED_GAME_V9] ends in, written by the same version. */
const val SAVED_GAME_V9_END = """
{
  "formatVersion": 9,
  "state": {
    "map": "test-small",
    "catalog": "test-small",
    "setup": "test-small",
    "ruleset": "test",
    "rules": {
      "movement": {
        "factors": {
          "land": 5,
          "naval": 8,
          "air": 12
        },
        "riverCrossingCost": 1
      },
      "combat": {
        "factors": {
          "land": 1,
          "naval": 1,
          "air": 1
        },
        "system": {
          "type": "scaled_die",
          "faces": [
            2,
            3,
            3,
            4,
            4,
            5
          ],
          "maxCountersPerSide": 2
        },
        "combinedAttack": {
          "attackerFactor": 3,
          "defenderFactor": 2,
          "navalDefenderFactor": 2,
          "allowedAgainstMountain": false
        },
        "riverDefenseBonus": 0,
        "multipleZones": "choose_one",
        "loser": {
          "type": "eliminated"
        }
      },
      "mountain": {
        "movement": {
          "type": "penalty_when_crossed",
          "points": 1
        },
        "defense": {
          "type": "multiply_factor",
          "factor": 2
        }
      },
      "passOver": {
        "type": "never"
      },
      "transport": {
        "navalCapacity": 1,
        "airCapacity": 1,
        "embarkCost": {
          "type": "points",
          "boarding": 1,
          "landing": 1
        }
      },
      "turnOrder": [
        {
          "fromTurn": 1,
          "rule": {
            "type": "fixed",
            "sides": [
              "axis",
              "western_allies"
            ]
          }
        }
      ],
      "cityCapture": "occupied_or_encircled",
      "cityVictory": [],
      "specials": {
        "type": "none"
      },
      "warEntry": [
        {
          "nation": "AA",
          "earliestTurn": 3,
          "unlessAttacked": true
        },
        {
          "nation": "CC",
          "earliestTurn": 3,
          "unlessAttacked": false
        }
      ],
      "victory": {
        "forceRatio": 3,
        "afterLastTurn": "draw"
      }
    },
    "seed": "2026",
    "rng": "-7046029254386351105",
    "turn": 1,
    "side": "western_allies",
    "phase": "movement",
    "turnOrder": [
      "axis",
      "western_allies"
    ],
    "counters": [
      {
        "id": "AA-A01",
        "location": {
          "type": "on_map",
          "hex": {
            "q": 0,
            "r": 0
          }
        }
      },
      {
        "id": "AA-L01",
        "location": {
          "type": "on_map",
          "hex": {
            "q": 0,
            "r": 0
          }
        }
      },
      {
        "id": "AA-L02",
        "location": {
          "type": "eliminated"
        }
      },
      {
        "id": "AA-L03",
        "location": {
          "type": "reserve"
        }
      },
      {
        "id": "BB-L01",
        "location": {
          "type": "on_map",
          "hex": {
            "q": 3,
            "r": 0
          }
        }
      },
      {
        "id": "BB-L02",
        "location": {
          "type": "on_map",
          "hex": {
            "q": 2,
            "r": 3
          }
        }
      },
      {
        "id": "CC-L01",
        "location": {
          "type": "reserve"
        }
      },
      {
        "id": "CC-N01",
        "location": {
          "type": "reserve"
        }
      },
      {
        "id": "CC-N02",
        "location": {
          "type": "reserve"
        }
      }
    ],
    "cities": [
      {
        "city": "alfa-city",
        "nation": "AA"
      },
      {
        "city": "bravo-city",
        "nation": "BB"
      },
      {
        "city": "bravo-port",
        "nation": "BB"
      },
      {
        "city": "colony-town",
        "nation": "BB"
      }
    ],
    "nations": [
      {
        "nation": "AA",
        "side": "axis",
        "atWar": true
      },
      {
        "nation": "BB",
        "side": "western_allies",
        "atWar": true
      },
      {
        "nation": "CC",
        "side": "western_allies",
        "atWar": false
      }
    ]
  }
}
"""

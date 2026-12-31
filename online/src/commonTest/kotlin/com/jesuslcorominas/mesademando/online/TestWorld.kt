package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.AutoPlacement
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.game.Sha256
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.json.RulesJson
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import kotlin.test.assertIs

/**
 * A tiny invented game of three sides, with two land counters each, in a strip of two rows:
 *
 * ```
 * r=0   AA*  AA  BB  BB*  CC  CC*
 * r=1   AA   AA  BB  BB   CC  CC
 * ```
 *
 * The order makes every kind of change of turn come up: axis, western allies and USSR deploy and play turn 1 in
 * that order; the USSR starts turn 2, so it plays two turns running without a die; turn 3 goes by initiative.
 * With [TWO], one player has two sides; with [THREE], one each.
 */
object TestWorld {
    private const val MAP =
        """
        {
          "formatVersion": 1, "id": "strip", "name": "Strip",
          "territories": [
            { "id": "AA", "nation": "AA", "kind": "homeland", "name": "Alfa" },
            { "id": "BB", "nation": "BB", "kind": "homeland", "name": "Bravo" },
            { "id": "CC", "nation": "CC", "kind": "homeland", "name": "Charlie" }
          ],
          "hexes": [
            { "q": 0, "r": 0, "terrain": "land", "territory": "AA", "city": { "id": "a-city", "name": "A", "kind": "national_capital" } },
            { "q": 1, "r": 0, "terrain": "land", "territory": "AA" },
            { "q": 2, "r": 0, "terrain": "land", "territory": "BB" },
            { "q": 3, "r": 0, "terrain": "land", "territory": "BB", "city": { "id": "b-city", "name": "B", "kind": "national_capital" } },
            { "q": 4, "r": 0, "terrain": "land", "territory": "CC" },
            { "q": 5, "r": 0, "terrain": "land", "territory": "CC", "city": { "id": "c-city", "name": "C", "kind": "national_capital" } },
            { "q": 0, "r": 1, "terrain": "land", "territory": "AA" },
            { "q": 1, "r": 1, "terrain": "land", "territory": "AA" },
            { "q": 2, "r": 1, "terrain": "land", "territory": "BB" },
            { "q": 3, "r": 1, "terrain": "land", "territory": "BB" },
            { "q": 4, "r": 1, "terrain": "land", "territory": "CC" },
            { "q": 5, "r": 1, "terrain": "land", "territory": "CC" }
          ],
          "rivers": []
        }
        """

    private const val CATALOG =
        """
        {
          "formatVersion": 2, "id": "strip", "name": "Strip",
          "nations": [
            { "id": "AA", "name": "Alfa", "role": "major", "side": "axis" },
            { "id": "BB", "name": "Bravo", "role": "major", "side": "western_allies" },
            { "id": "CC", "name": "Charlie", "role": "major", "side": "ussr" }
          ],
          "counters": [
            { "nation": "AA", "type": "land", "count": 2 },
            { "nation": "BB", "type": "land", "count": 2 },
            { "nation": "CC", "type": "land", "count": 2 }
          ]
        }
        """

    private const val SETUP =
        """
        {
          "formatVersion": 2, "id": "strip", "name": "Strip", "catalog": "strip", "lastTurn": 3,
          "deployment": [
            { "nation": "AA", "territory": "AA", "land": 2 },
            { "nation": "BB", "territory": "BB", "land": 2 },
            { "nation": "CC", "territory": "CC", "land": 2 }
          ],
          "reinforcements": [],
          "specials": []
        }
        """

    private const val RULES =
        """
        {
          "formatVersion": 2, "id": "strip", "name": "Strip",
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
            "turnOrder": [
              { "fromTurn": 1, "rule": { "type": "fixed", "sides": ["axis", "western_allies", "ussr"] } },
              { "fromTurn": 2, "rule": { "type": "fixed", "sides": ["ussr", "western_allies", "axis"] } },
              { "fromTurn": 3, "rule": { "type": "initiative", "sides": ["axis", "western_allies", "ussr"], "tieBreak": "reverse_previous_order", "faces": [1, 2, 3, 4, 5, 6] } }
            ],
            "cityCapture": "occupied_or_encircled",
            "cityVictory": [],
            "specials": { "type": "none" },
            "warEntry": [],
            "victory": { "forceRatio": 3, "afterLastTurn": "draw" }
          }
        }
        """

    val ANA = PlayerId("ana")
    val BEA = PlayerId("bea")
    val CARLOS = PlayerId("carlos")

    /** Halves of the seed, by seat. */
    val HALVES =
        listOf(
            "000102030405060708090a0b0c0d0e0f",
            "f0e1d2c3b4a5968778695a4b3c2d1e0f",
            "ffffffffffffffffffffffffffffffff",
        )

    const val START = 1_000_000L

    /** Two players: the first seat has the axis, the second the other two sides. */
    val TWO =
        OnlineGameSetup(
            scenario = "strip",
            ruleset = "strip",
            players = 2,
            sides = mapOf(Side.AXIS to 0, Side.WESTERN_ALLIES to 1, Side.USSR to 1),
            firstSeat = 0,
            deadlineMinutes = 1440,
            maxMissed = 2,
            roomDays = 7,
            compat = ONLINE_COMPAT,
            dice = DiceModel.SEED,
        )

    /** Three players, and the creator does not start. */
    val THREE =
        TWO.copy(
            players = 3,
            sides = mapOf(Side.AXIS to 1, Side.WESTERN_ALLIES to 0, Side.USSR to 2),
            firstSeat = 1,
        )

    val engine: GameEngine by lazy {
        val map = MapJson.decode(MAP)
        val catalog = CatalogJson.decode(CATALOG)
        val setup = SetupJson.decode(SETUP, catalog)
        GameEngine(GameContext(map, catalog, setup, StandardRuleset(RulesJson.decode(RULES).config)))
    }

    /** A game just started, before any submission. */
    fun started(setup: OnlineGameSetup = TWO): OnlineGame {
        val seats = listOf(ANA, BEA, CARLOS).take(setup.players)
        return OnlineGame(
            id = OnlineGameId("game0000000000000001"),
            setup = setup,
            code = GameCode("ABCDEFGH"),
            createdAt = START,
            seats = seats,
            names = seats.associateWith { it.value },
            seedHash = Sha256.hex(HALVES[0]),
            seeds = seats.withIndex().associate { (seat, player) -> player to HALVES[seat] },
            state = OnlineGameState.PLAYING,
            last = 0,
            turn = seats[setup.firstSeat],
            turnStartedAt = START,
            missed = seats.associateWith { 0 },
            left = null,
            closedBy = null,
            about = null,
            updatedAt = START,
            fromCache = false,
        )
    }

    fun apply(
        state: GameState,
        action: GameAction,
    ): GameState = assertIs<ActionResult.Applied>(engine.apply(state, action), "$action").state

    /** A key of a submission that is different for each [n]. */
    fun key(n: Int): String = n.toString(16).padStart(32, '0')
}

/**
 * Writes honest submissions of [game], one after another, keeping the state of the engine. Everything it writes
 * can be changed afterwards to make it dishonest.
 */
class Script(
    val game: OnlineGame,
) {
    val engine = TestWorld.engine
    var state: GameState = checkNotNull(initialState(game, engine))
        private set
    val submissions = mutableListOf<Submission>()

    val active: PlayerId get() = checkNotNull(game.playerOf(state.activeSide))

    /** The next submission, without adding it: [actions] played by [author], declaring what really comes next. */
    fun write(
        vararg actions: GameAction,
        author: PlayerId = active,
        kind: SubmissionKind = SubmissionKind.PLAY,
    ): Submission {
        val after = actions.fold(state, TestWorld::apply)
        return Submission(
            number = submissions.size + 1,
            author = author,
            kind = kind,
            actions = GameJson.encodeActions(actions.toList()),
            next = nextAfter(game, state, after),
            key = TestWorld.key(submissions.size + 1),
        )
    }

    fun play(vararg actions: GameAction): Submission = add(write(*actions), *actions)

    /** The rest of the active side's turn in one submission: it places what it has to, and closes its phases. */
    fun playTurn(): Submission = play(*restOfTurn().toTypedArray())

    fun loseTurn(author: PlayerId): Submission {
        val lose = GameAction.LoseTurn(state.activeSide)
        return add(write(lose, author = author, kind = SubmissionKind.LOST_TURN), lose)
    }

    fun endPhase() = GameAction.EndPhase(state.activeSide)

    fun restOfTurn(): List<GameAction> {
        val actions = mutableListOf<GameAction>()
        var current = state
        while (!current.isOver && current.activeSide == state.activeSide && current.turn == state.turn) {
            val phase =
                AutoPlacement.placeActive(engine.context, current) +
                    GameAction.EndPhase(current.activeSide)
            current = phase.fold(current, TestWorld::apply)
            actions += phase
        }
        return actions
    }

    /** The game as the server has it after what has been written, in a state that is not over. */
    fun played(): OnlineGame = game.copy(last = submissions.size)

    private fun add(
        submission: Submission,
        vararg actions: GameAction,
    ): Submission {
        state = actions.fold(state, TestWorld::apply)
        submissions += submission
        return submission
    }
}

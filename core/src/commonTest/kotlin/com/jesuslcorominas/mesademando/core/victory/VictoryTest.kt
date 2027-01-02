package com.jesuslcorominas.mesademando.core.victory

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.AA
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.ALFA
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.BB
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.BRAVO_A
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.BRAVO_CITIES
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.NN
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.RED
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.RR
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.hexOf
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.land
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.DrawReason
import com.jesuslcorominas.mesademando.core.game.EngineEvent
import com.jesuslcorominas.mesademando.core.game.EngineRejection
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.NationStatus
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.TestGames
import com.jesuslcorominas.mesademando.core.game.TurnPosition
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.AfterLastTurn
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryRules
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Victory on the invented conquest board: Alfa is the only major of the axis; Bravo (western allies) and Red
 * (USSR) are the majors of the allies. The order is axis, western allies, USSR, so the USSR closes each turn.
 */
class VictoryTest {
    private val allies = listOf(Side.WESTERN_ALLIES, Side.USSR)
    private val axis = listOf(Side.AXIS)

    // Land hexes without a city of each nation.
    private val alfa1 = HexCoord(1, 0)
    private val alfa2 = HexCoord(2, 0)
    private val alfa3 = HexCoord(1, 1)
    private val bravo1 = HexCoord(4, 0)
    private val bravo2 = HexCoord(5, 0)
    private val red1 = HexCoord(6, 0)
    private val red2 = HexCoord(6, 2)

    private fun context(
        cities: List<CityVictoryCondition> = emptyList(),
        afterLastTurn: AfterLastTurn = AfterLastTurn.DRAW,
    ): GameContext =
        ConquestWorld.context { config: RulesConfig ->
            config.copy(
                cityVictory = CityVictoryRules(cities),
                victory = config.victory.copy(afterLastTurn = afterLastTurn),
            )
        }

    /** One counter of each major on its own ground: nobody wins by counters or surrender. */
    private val balanced: Map<CounterId, HexCoord> =
        mapOf(land(AA, 1) to alfa1, land(BB, 1) to bravo1, land(RR, 1) to red1)

    /** The end phase of [side] in [turn], with [placed] on the board and [owners] changing cities. */
    private fun state(
        context: GameContext,
        placed: Map<CounterId, HexCoord> = balanced,
        owners: Map<CityId, NationId> = emptyMap(),
        side: Side = Side.USSR,
        turn: Int = 1,
    ): GameState =
        ConquestWorld.state(context, placed, side, owners).let {
            it.copy(position = it.position.copy(turn = turn))
        }

    private fun endPhase(
        context: GameContext,
        state: GameState,
    ): ActionResult.Applied =
        assertIs<ActionResult.Applied>(GameEngine(context).apply(state, GameAction.EndPhase(state.activeSide)))

    private fun resultOf(
        context: GameContext,
        state: GameState,
    ): GameResult? = endPhase(context, state).state.result

    private fun won(
        sides: List<Side>,
        reason: VictoryReason,
        turn: Int = 1,
    ) = GameResult.Won(sides, reason, turn)

    // Coalitions and counting.

    @Test
    fun theWesternAlliesAndTheUssrFormOneCoalition() {
        assertEquals(listOf(axis, allies), Victory.coalitions())
    }

    @Test
    fun onlyCountersOnTheBoardOrAboardAreInPlay() {
        val context = context()
        val state =
            state(context).let {
                it
                    .withCounter(land(BB, 2), CounterLocation.Aboard(CounterId("BB-A01")))
                    .withCounter(land(BB, 3), CounterLocation.Eliminated)
                    .withCounter(land(RR, 2), CounterLocation.PendingDeployment(ConquestWorld.HOME))
            }

        // Bravo: one on the board and one aboard; Red: one on the board (the other waits for the deployment).
        assertEquals(3, Victory.countersInPlay(context, state, allies))
        assertEquals(1, Victory.countersInPlay(context, state, axis))
    }

    @Test
    fun nationsOutOfTheWarCountForTheirSideAndNeutralsForTheSideTheyJoined() {
        val context = context()
        val placed = balanced + (land(NN, 1) to HexCoord(6, 4))
        val outOfWar = state(context, placed).withNation(RR, NationStatus(Side.USSR, atWar = false))

        assertEquals(2, Victory.countersInPlay(context, outOfWar, allies))
        assertEquals(1, Victory.countersInPlay(context, outOfWar, axis))

        val joined = outOfWar.withNation(NN, NationStatus(Side.AXIS, atWar = true))
        assertEquals(2, Victory.countersInPlay(context, joined, axis))
    }

    // Each condition at the end of the turn.

    @Test
    fun theAxisSurrendersWhenItsOnlyMajorIsConquered() {
        val context = context()
        val state = state(context, owners = mapOf(ALFA to BB))

        assertTrue(Victory.hasSurrendered(context, state, axis))
        assertEquals(won(allies, VictoryReason.SURRENDER), resultOf(context, state))
    }

    @Test
    fun theAlliesSurrenderOnlyWhenEveryMajorIsConquered() {
        val context = context()
        val bravoConquered = BRAVO_CITIES.associateWith { AA }
        val onlyBravo = state(context, owners = bravoConquered)

        assertFalse(Victory.hasSurrendered(context, onlyBravo, allies))
        assertNull(resultOf(context, onlyBravo))

        val both = state(context, owners = bravoConquered + (RED to AA))
        assertTrue(Victory.hasSurrendered(context, both, allies))
        assertEquals(won(axis, VictoryReason.SURRENDER), resultOf(context, both))
    }

    @Test
    fun aCoalitionWithoutCountersInPlayIsAnnihilated() {
        val context = context()
        val state = state(context, placed = mapOf(land(BB, 1) to bravo1))

        assertEquals(won(allies, VictoryReason.ANNIHILATION), resultOf(context, state))
    }

    @Test
    fun aCoalitionWithCountersStillToComeIsNotAnnihilated() {
        // The test setup defers the whole deployment of Bravo to turn 2, and Charlie arrives in turn 3: in turn 1
        // the western allies have nothing in play, but they are not beaten.
        val context = TestGames.context(StandardRuleset(TestRulesets.unitRolls().config))
        val start = GameEngine(context).start(seed = 1)
        val axisOnly =
            start.copy(
                position = TurnPosition(1, Side.WESTERN_ALLIES, StandardRuleset.END),
                counters =
                    start.counters.mapValues { (id, location) ->
                        when {
                            id == TestGames.AA_L1 -> CounterLocation.OnMap(TestGames.ALFA_CITY)
                            location is CounterLocation.PendingDeployment -> CounterLocation.Eliminated
                            else -> location
                        }
                    },
            )
        val westernAllies = listOf(Side.WESTERN_ALLIES)

        assertEquals(0, Victory.countersInPlay(context, axisOnly, westernAllies))
        assertTrue(Victory.hasCountersToCome(context, axisOnly, westernAllies))
        assertNull(Victory.judge(context, axisOnly))

        // Past the last turn of their arrival nothing is to come, and then the axis wins.
        val late = axisOnly.copy(position = axisOnly.position.copy(turn = context.setup.lastTurn))
        assertFalse(Victory.hasCountersToCome(context, late, westernAllies))
        assertEquals(
            GameResult.Won(listOf(Side.AXIS), VictoryReason.ANNIHILATION, context.setup.lastTurn),
            Victory.judge(context, late),
        )
    }

    @Test
    fun theForceRatioNeedsAnEnemyWithCountersInPlay() {
        // The axis has three counters and the allies none in play, but one still waiting for the deployment:
        // without that counter they would be annihilated; with it nobody wins, not even by force ratio.
        val context = context()
        val placed = mapOf(land(AA, 1) to alfa1, land(AA, 2) to alfa2, land(AA, 3) to alfa3)
        val waiting =
            state(context, placed).withCounter(land(BB, 1), CounterLocation.PendingDeployment(ConquestWorld.HOME))

        assertEquals(0, Victory.countersInPlay(context, waiting, allies))
        assertNull(resultOf(context, waiting))
        assertEquals(won(axis, VictoryReason.ANNIHILATION), resultOf(context, state(context, placed)))
    }

    @Test
    fun countersWaitingForTheDeploymentAreStillToCome() {
        val context = context()
        val state =
            state(context, placed = mapOf(land(BB, 1) to bravo1))
                .withCounter(land(AA, 1), CounterLocation.PendingDeployment(ConquestWorld.HOME))

        assertTrue(Victory.hasCountersToCome(context, state, axis))
        assertNull(resultOf(context, state))
    }

    @Test
    fun aCoalitionWithForceRatioTimesTheCountersOfTheOtherWins() {
        val context = context()
        val three = state(context, placed = balanced + (land(BB, 2) to bravo2))
        val two = state(context, placed = mapOf(land(AA, 1) to alfa1, land(BB, 1) to bravo1, land(RR, 1) to red1))

        assertEquals(won(allies, VictoryReason.FORCE_RATIO), resultOf(context, three))
        assertNull(resultOf(context, two))
    }

    @Test
    fun theForceRatioAlsoWorksForTheAxis() {
        val context = context()
        val placed = mapOf(land(AA, 1) to alfa1, land(AA, 2) to alfa2, land(AA, 3) to alfa3, land(RR, 1) to red1)

        assertEquals(won(axis, VictoryReason.FORCE_RATIO), resultOf(context, state(context, placed)))
    }

    @Test
    fun holdingEveryKeyCityWinsAndTheAlliesHoldThemTogether() {
        val context = context(listOf(CityVictoryCondition.HoldAll(listOf(BRAVO_A, RED))))

        // Bravo holds bravo-a and Red holds red: neither alone, both together.
        assertEquals(won(allies, VictoryReason.HOLD_ALL_CITIES), resultOf(context, state(context)))

        val axisKeys = context(listOf(CityVictoryCondition.HoldAll(listOf(ALFA, RED))))
        assertEquals(
            won(axis, VictoryReason.HOLD_ALL_CITIES),
            resultOf(axisKeys, state(axisKeys, owners = mapOf(RED to AA))),
        )
    }

    @Test
    fun theMajorityOfCitiesOnlyCountsFromTheLastTurn() {
        val majority = CityVictoryCondition.HoldAtLeastAtEnd(listOf(ALFA, BRAVO_A, RED), minimum = 2)
        val context = context(listOf(majority))

        assertNull(resultOf(context, state(context, turn = 3)))
        assertEquals(
            won(allies, VictoryReason.HOLD_CITIES_AT_END, turn = 4),
            resultOf(context, state(context, turn = 4)),
        )
    }

    @Test
    fun eachCoalitionMeetsOnlyTheMajorityOfItsSides() {
        val cities = listOf(ALFA, BRAVO_A, ConquestWorld.BRAVO_B, RED)
        val axisGoal = CityVictoryCondition.HoldAtLeastAtEnd(cities, minimum = 2, sides = setOf(Side.AXIS))
        val alliedGoal =
            CityVictoryCondition.HoldAtLeastAtEnd(cities, minimum = 3, sides = setOf(Side.WESTERN_ALLIES, Side.USSR))
        val context = context(listOf(axisGoal, alliedGoal))

        // The axis holds alfa and the allies the other three: the allies reach their 3.
        assertEquals(
            won(allies, VictoryReason.HOLD_CITIES_AT_END, turn = 4),
            resultOf(context, state(context, turn = 4)),
        )
        // The axis takes red: it reaches its 2 and the allies, with 2, miss their 3.
        assertEquals(
            won(axis, VictoryReason.HOLD_CITIES_AT_END, turn = 4),
            resultOf(context, state(context, owners = mapOf(RED to AA), turn = 4)),
        )
        // Before the last turn neither goal counts.
        assertNull(resultOf(context, state(context, owners = mapOf(RED to AA), turn = 3)))
    }

    @Test
    fun twoCoalitionsMeetingTheirOwnGoalsAtOnceIsADraw() {
        val cities = listOf(ALFA, BRAVO_A, ConquestWorld.BRAVO_B, RED)
        val axisGoal = CityVictoryCondition.HoldAtLeastAtEnd(cities, minimum = 2, sides = setOf(Side.AXIS))
        val alliedGoal =
            CityVictoryCondition.HoldAtLeastAtEnd(cities, minimum = 2, sides = setOf(Side.WESTERN_ALLIES, Side.USSR))
        val context = context(listOf(axisGoal, alliedGoal))

        // The axis takes red: two cities each, and each coalition reaches its own goal.
        assertEquals(
            GameResult.Drawn(4, DrawReason.SIMULTANEOUS_VICTORY),
            resultOf(context, state(context, owners = mapOf(RED to AA), turn = 4)),
        )
    }

    @Test
    fun aMajorityOfOtherSidesNeverGivesTheWin() {
        // The allies hold all three, but the goal is only the axis's: nobody wins and the campaign ends drawn.
        val axisGoal =
            CityVictoryCondition.HoldAtLeastAtEnd(
                listOf(BRAVO_A, ConquestWorld.BRAVO_B, RED),
                minimum = 1,
                sides = setOf(Side.AXIS),
            )
        val context = context(listOf(axisGoal))

        assertEquals(GameResult.Drawn(4, DrawReason.CAMPAIGN_OVER), resultOf(context, state(context, turn = 4)))
    }

    @Test
    fun oneSideOfTheCoalitionIsEnoughForItsGoal() {
        val cities = listOf(BRAVO_A, ConquestWorld.BRAVO_B, RED)
        val ussrGoal = CityVictoryCondition.HoldAtLeastAtEnd(cities, minimum = 3, sides = setOf(Side.USSR))
        val context = context(listOf(ussrGoal))

        // The western allies hold two of the three: the cities of the whole coalition count.
        assertEquals(
            won(allies, VictoryReason.HOLD_CITIES_AT_END, turn = 4),
            resultOf(context, state(context, turn = 4)),
        )
    }

    // When the conditions are checked.

    @Test
    fun nothingIsCheckedBeforeTheLastSideClosesTheTurn() {
        val context = context()
        val annihilated = mapOf(land(BB, 1) to bravo1)

        for (side in listOf(Side.AXIS, Side.WESTERN_ALLIES)) {
            val result = endPhase(context, state(context, annihilated, side = side))
            assertNull(result.state.result, "$side")
        }
        val movement =
            state(context, annihilated).let {
                it.copy(position = it.position.copy(phase = StandardRuleset.MOVEMENT))
            }
        assertNull(endPhase(context, movement).state.result)
    }

    @Test
    fun theDeploymentIsNeverJudged() {
        val context = context()
        val start = GameEngine(context).start(seed = 1)
        // The last side of the deployment closes it with only allied counters on the board.
        val deployed =
            start.copy(
                position = TurnPosition(0, Side.USSR, StandardRuleset.DEPLOYMENT),
                counters =
                    start.counters.mapValues { (id, _) ->
                        if (id ==
                            land(BB, 1)
                        ) {
                            CounterLocation.OnMap(bravo1)
                        } else {
                            CounterLocation.Reserve
                        }
                    },
            )

        val result = endPhase(context, deployed)

        assertNull(result.state.result)
        assertEquals(1, result.state.turn)
    }

    @Test
    fun theVictoryEndsTheGameWhereTheTurnClosed() {
        val context = context()
        val state = state(context, owners = mapOf(ALFA to BB))

        val result = endPhase(context, state)

        val victory = won(allies, VictoryReason.SURRENDER)
        assertEquals(state.position, result.state.position)
        assertEquals(EngineEvent.PhaseEnded(state.position), result.events[result.events.size - 2])
        assertEquals(EngineEvent.GameEnded(victory), result.events.last())
        assertTrue(result.events.none { it is EngineEvent.TurnStarted })
        assertEquals(
            ActionResult.Rejected(EngineRejection.GameOver(victory)),
            GameEngine(context).apply(result.state, GameAction.EndPhase(Side.USSR)),
        )
    }

    // Priority.

    @Test
    fun theHighestConditionWinsWhenEachCoalitionMeetsADifferentOne() {
        // The axis holds both key cities, but the allies have three times its counters: the ratio comes first.
        val context = context(listOf(CityVictoryCondition.HoldAll(listOf(ALFA, RED))))
        val placed = mapOf(land(AA, 1) to alfa1, land(BB, 1) to bravo1, land(BB, 2) to bravo2, land(RR, 1) to red2)

        assertEquals(
            won(allies, VictoryReason.FORCE_RATIO),
            resultOf(context, state(context, placed, mapOf(RED to AA))),
        )
    }

    @Test
    fun bothCoalitionsMeetingTheSameConditionIsADraw() {
        // Each coalition holds the cities of one of the two conditions: both meet the key cities.
        val context =
            context(listOf(CityVictoryCondition.HoldAll(listOf(ALFA)), CityVictoryCondition.HoldAll(listOf(RED))))

        assertEquals(GameResult.Drawn(1, DrawReason.SIMULTANEOUS_VICTORY), resultOf(context, state(context)))
    }

    @Test
    fun bothCoalitionsSurrenderingAtOnceIsADraw() {
        val context = context()
        val owners = mapOf(ALFA to BB) + BRAVO_CITIES.associateWith { AA } + (RED to AA)

        assertEquals(
            GameResult.Drawn(1, DrawReason.SIMULTANEOUS_VICTORY),
            resultOf(context, state(context, owners = owners)),
        )
    }

    // The last turn.

    @Test
    fun theLastTurnIsConqueredBeforeItIsJudged() {
        // Red takes alfa, the only city of the axis, when it closes the last turn: the axis surrenders.
        val context = context()
        val placed = mapOf(land(AA, 1) to alfa1, land(BB, 1) to bravo1, land(RR, 1) to hexOf(ALFA))

        assertEquals(
            won(allies, VictoryReason.SURRENDER, turn = 4),
            resultOf(context, state(context, placed, turn = 4)),
        )
    }

    @Test
    fun withoutAWinnerTheLastTurnEndsInADraw() {
        val context = context()

        val result = endPhase(context, state(context, turn = 4))

        val draw = GameResult.Drawn(4, DrawReason.CAMPAIGN_OVER)
        assertEquals(draw, result.state.result)
        assertEquals(EngineEvent.GameEnded(draw), result.events.last())
    }

    @Test
    fun keepPlayingStartsTurnsAfterTheLastOne() {
        val context = context(afterLastTurn = AfterLastTurn.KEEP_PLAYING)
        val engine = GameEngine(context)

        var state = endPhase(context, state(context, turn = 4)).state
        assertNull(state.result)
        assertEquals(TurnPosition(5, Side.AXIS, StandardRuleset.REINFORCEMENTS), state.position)

        // Turn 5 is played whole and the next one starts: there is no limit.
        while (state.turn == 5) {
            state = assertIs<ActionResult.Applied>(engine.apply(state, GameAction.EndPhase(state.activeSide))).state
        }
        assertEquals(6, state.turn)
        assertNull(state.result)
    }

    @Test
    fun inTheExtraTurnsTheMajorityStillCounts() {
        // Nobody holds the three cities: the game goes on to turn 7.
        val split = CityVictoryCondition.HoldAtLeastAtEnd(listOf(ALFA, BRAVO_A, RED), minimum = 3)
        val goesOn = context(listOf(split), AfterLastTurn.KEEP_PLAYING)
        val next = endPhase(goesOn, state(goesOn, turn = 6)).state
        assertNull(next.result)
        assertEquals(7, next.turn)

        // The allies hold the three cities: the majority ends the game at the end of the extra turn.
        val allied = CityVictoryCondition.HoldAtLeastAtEnd(listOf(BRAVO_A, ConquestWorld.BRAVO_B, RED), minimum = 3)
        val ends = context(listOf(allied), AfterLastTurn.KEEP_PLAYING)
        assertEquals(won(allies, VictoryReason.HOLD_CITIES_AT_END, turn = 6), resultOf(ends, state(ends, turn = 6)))
    }

    @Test
    fun aPositionAfterTheLastTurnIsInvalidUnlessTheGameKeepsPlaying() {
        val draw = context()
        val beyond = state(draw, turn = 5)

        assertIs<EngineRejection.InvalidPosition>(
            assertIs<ActionResult.Rejected>(GameEngine(draw).apply(beyond, GameAction.EndPhase(Side.USSR))).reason,
        )
    }

    // Breakdown.

    @Test
    fun theBreakdownSaysWhatEachAlliedSideHolds() {
        val majority =
            CityVictoryCondition.HoldAtLeastAtEnd(
                listOf(ALFA, BRAVO_A, ConquestWorld.BRAVO_B, RED),
                minimum = 2,
            )
        val context = context(listOf(majority))
        val placed = balanced + (land(BB, 2) to bravo2)
        val over = endPhase(context, state(context, placed)).state

        assertEquals(won(allies, VictoryReason.FORCE_RATIO), over.result)
        assertEquals(
            listOf(SideShare(Side.WESTERN_ALLIES, objectiveCities = 2, countersInPlay = 2), SideShare(Side.USSR, 1, 1)),
            Victory.breakdown(context, over),
        )
    }

    @Test
    fun withoutAMajorityConditionTheBreakdownUsesEveryCity() {
        val context = context()
        val state = state(context)

        // Bravo has six cities, Red one and Alfa one; neutria is neutral.
        assertEquals(
            listOf(SideShare(Side.WESTERN_ALLIES, 6, 1), SideShare(Side.USSR, 1, 1)),
            Victory.breakdown(context, state, allies),
        )
        assertEquals(emptyList(), Victory.breakdown(context, state))
    }
}

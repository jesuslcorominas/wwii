package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.TestGames.AA_L1
import com.jesuslcorominas.mesademando.core.game.TestGames.AA_L2
import com.jesuslcorominas.mesademando.core.game.TestGames.ALFA_CITY
import com.jesuslcorominas.mesademando.core.game.TestGames.BB_L1
import com.jesuslcorominas.mesademando.core.game.TestGames.BB_WEST
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.RuleBlock
import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class GameEngineApplyTest {
    private val engine = TestGames.engine()
    private val start = engine.start(seed = 7)

    private fun rejection(
        state: GameState,
        action: GameAction,
    ): Rejection = assertIs<ActionResult.Rejected>(engine.apply(state, action)).reason

    private fun applied(
        state: GameState,
        action: GameAction,
    ): ActionResult.Applied = assertIs<ActionResult.Applied>(engine.apply(state, action))

    /** State after both deployments, at the Axis movement phase of turn 1. */
    private val turnOne: GameState =
        (engine.replay(start, TestGames.ACTIONS.take(7)) as ReplayResult.Completed).state

    @Test
    fun placeCounterGoesThroughTheRuleset() {
        val result = applied(start, GameAction.PlaceCounter(Side.AXIS, AA_L1, ALFA_CITY))

        assertEquals(CounterLocation.OnMap(ALFA_CITY), result.state.locationOf(AA_L1))
        assertEquals(listOf(AA_L1), result.state.countersAt(ALFA_CITY))
    }

    @Test
    fun rulesetRejectionsAreTypedAndKeepTheState() {
        val reason = rejection(start, GameAction.PlaceCounter(Side.AXIS, AA_L1, BB_WEST))

        assertEquals(TestRejection("outside AA"), reason)
    }

    @Test
    fun actionsOfTheInactiveSideAreRejected() {
        val reason = rejection(start, GameAction.PlaceCounter(Side.WESTERN_ALLIES, BB_L1, BB_WEST))

        assertEquals(EngineRejection.NotActiveSide(Side.AXIS, Side.WESTERN_ALLIES), reason)
    }

    @Test
    fun unknownCountersAreRejected() {
        val ghost = CounterId("ZZ-L01")

        assertEquals(
            EngineRejection.UnknownCounter(ghost),
            rejection(start, GameAction.PlaceCounter(Side.AXIS, ghost, ALFA_CITY)),
        )
    }

    @Test
    fun countersOfAnotherSideAreRejected() {
        assertEquals(
            EngineRejection.NotOwnCounter(BB_L1, Side.AXIS),
            rejection(start, GameAction.PlaceCounter(Side.AXIS, BB_L1, BB_WEST)),
        )
    }

    @Test
    fun hexesOffTheMapAreRejected() {
        val far = HexCoord(40, 40)

        assertEquals(EngineRejection.HexNotOnMap(far), rejection(start, GameAction.PlaceCounter(Side.AXIS, AA_L1, far)))
        assertEquals(
            EngineRejection.HexNotOnMap(far),
            rejection(turnOne, GameAction.MoveCounter(Side.AXIS, AA_L1, listOf(HexCoord(1, 0), far))),
        )
        assertEquals(
            EngineRejection.HexNotOnMap(far),
            rejection(turnOne, GameAction.DeclareCombat(Side.AXIS, listOf(far), listOf(AA_L1))),
        )
    }

    @Test
    fun emptyMovesAndCombatsAreRejected() {
        assertEquals(
            EngineRejection.EmptyPath,
            rejection(turnOne, GameAction.MoveCounter(Side.AXIS, AA_L1, emptyList())),
        )
        assertEquals(
            EngineRejection.NoAttackers,
            rejection(turnOne, GameAction.DeclareCombat(Side.AXIS, listOf(BB_WEST), emptyList())),
        )
    }

    @Test
    fun repeatedCountersAreRejected() {
        assertEquals(
            EngineRejection.RepeatedCounter(AA_L1),
            rejection(turnOne, GameAction.DeclareCombat(Side.AXIS, listOf(BB_WEST), listOf(AA_L1, AA_L2, AA_L1))),
        )
        assertEquals(
            EngineRejection.RepeatedCounter(AA_L1),
            rejection(turnOne, GameAction.Embark(Side.AXIS, AA_L1, AA_L1)),
        )
    }

    @Test
    fun attackersOfAnotherSideAreRejected() {
        assertEquals(
            EngineRejection.NotOwnCounter(BB_L1, Side.AXIS),
            rejection(turnOne, GameAction.DeclareCombat(Side.AXIS, listOf(BB_WEST), listOf(AA_L1, BB_L1))),
        )
    }

    @Test
    fun actionsTheRulesetDoesNotKnowAreNotSupported() {
        val embark = GameAction.Embark(Side.AXIS, AA_L1, AA_L2)

        assertEquals(EngineRejection.NotSupported(embark, RulesetId("test")), rejection(start, embark))
    }

    @Test
    fun aStateOfAnotherContextIsRejected() {
        val foreign = start.copy(mapId = "elsewhere")

        assertEquals(
            EngineRejection.ContextMismatch("map", "test-small", "elsewhere"),
            rejection(foreign, GameAction.EndPhase(Side.AXIS)),
        )
        assertIs<EngineRejection.ContextMismatch>(
            rejection(start.copy(rulesetId = RulesetId("other")), GameAction.EndPhase(Side.AXIS)),
        )
    }

    @Test
    fun aStatePlayedWithOtherRulesIsRejectedNamingWhatDiffers() {
        val oneBlock = TestRulesets.scaled().build(mapOf(RuleBlock.TRANSPORT to TestRulesets.unitRolls()))

        assertEquals(
            EngineRejection.RulesMismatch(listOf("transport")),
            rejection(start.copy(rules = oneBlock), GameAction.EndPhase(Side.AXIS)),
        )
        assertEquals(
            EngineRejection.RulesMismatch(RuleBlock.entries.map { it.name.lowercase() }),
            rejection(start.copy(rules = TestRulesets.unitRolls().config), GameAction.EndPhase(Side.AXIS)),
        )
    }

    @Test
    fun endPhaseAdvancesWithTheTurnSequence() {
        val result = applied(start, GameAction.EndPhase(Side.AXIS))

        val next = TurnPosition(0, Side.WESTERN_ALLIES, TestRuleset.DEPLOYMENT)
        assertEquals(next, result.state.position)
        assertEquals(listOf(EngineEvent.PhaseEnded(start.position), EngineEvent.PhaseStarted(next)), result.events)
    }

    @Test
    fun endPhaseRunsTheRulesetHookFirst() {
        val hooked =
            object : Ruleset by TestRuleset {
                override fun onPhaseEnd(
                    context: GameContext,
                    state: GameState,
                    step: TurnStep,
                    dice: Dice,
                ): ActionResult = ActionResult.Applied(state.withCounter(AA_L1, CounterLocation.Eliminated))
            }
        val engine = TestGames.engine(hooked)

        val result = assertIs<ActionResult.Applied>(engine.apply(engine.start(7), GameAction.EndPhase(Side.AXIS)))

        assertEquals(CounterLocation.Eliminated, result.state.locationOf(AA_L1))
    }

    @Test
    fun theLastPhaseOfTheCampaignEndsTheGameInADraw() {
        val last = start.copy(position = TurnPosition(4, Side.WESTERN_ALLIES, TestRuleset.COMBAT))

        val result = applied(last, GameAction.EndPhase(Side.WESTERN_ALLIES))

        val draw = GameResult.Drawn(4, DrawReason.CAMPAIGN_OVER)
        assertEquals(last.copy(result = draw), result.state)
        assertEquals(listOf(EngineEvent.PhaseEnded(last.position), EngineEvent.GameEnded(draw)), result.events)
    }

    @Test
    fun aFinishedGameRejectsEveryActionWithoutTouchingTheState() {
        val draw = GameResult.Drawn(4, DrawReason.CAMPAIGN_OVER)
        val over = turnOne.copy(result = draw)
        val actions =
            listOf(
                GameAction.EndPhase(Side.AXIS),
                GameAction.PlaceCounter(Side.AXIS, AA_L1, ALFA_CITY),
                GameAction.EndPhase(Side.WESTERN_ALLIES),
            )

        for (action in actions) {
            val outcome = engine.apply(over, action)
            assertEquals(ActionResult.Rejected(EngineRejection.GameOver(draw)), outcome, "$action")
        }
        // The generator stays where it was: a replay after the end reads the same dice.
        assertEquals(turnOne.rng, over.rng)
    }

    @Test
    fun theRulesetHookRunsAtTheEndOfTheCampaign() {
        var hookCalls = 0
        val winning =
            object : Ruleset by TestRuleset {
                override fun onPhaseEnd(
                    context: GameContext,
                    state: GameState,
                    step: TurnStep,
                    dice: Dice,
                ): ActionResult {
                    hookCalls++
                    return ActionResult.Applied(
                        state.copy(result = GameResult.Won(listOf(Side.AXIS), VictoryReason.FORCE_RATIO, 4)),
                    )
                }
            }
        val engine = TestGames.engine(winning)
        val last = engine.start(7).copy(position = TurnPosition(4, Side.WESTERN_ALLIES, TestRuleset.COMBAT))

        val result = assertIs<ActionResult.Applied>(engine.apply(last, GameAction.EndPhase(Side.WESTERN_ALLIES)))

        assertEquals(1, hookCalls)
        // The ruleset decided the result: the engine does not turn it into a draw.
        assertEquals(VictoryReason.FORCE_RATIO, assertIs<GameResult.Won>(result.state.result).reason)
        assertEquals(last.position, result.state.position)
    }

    @Test
    fun diceAreThrownFromTheStateAndTheGeneratorAdvances() {
        val combat = applied(turnOne, GameAction.EndPhase(Side.AXIS)).state

        val result = applied(combat, GameAction.DeclareCombat(Side.AXIS, listOf(BB_WEST), listOf(AA_L1)))

        val expected = Dice(combat.rng).also { it.roll() }
        assertEquals(expected.state, result.state.rng)
        assertEquals(listOf(EngineEvent.DiceRolled(expected.rolls)), result.events)
    }

    @Test
    fun actionsWithoutDiceKeepTheGenerator() {
        val result = applied(start, GameAction.PlaceCounter(Side.AXIS, AA_L1, ALFA_CITY))

        assertEquals(start.rng, result.state.rng)
        assertTrue(result.events.isEmpty())
    }

    @Test
    fun aRejectedActionLeavesNoGeneratorBehind() {
        // `Rejected` carries no state, so a rejection can only consume dice through a generator kept outside
        // the state. A ruleset that throws dice and then rejects the move would reveal one: the next action of
        // the same engine would throw different dice than a fresh engine that never saw the rejection.
        val diceThenReject =
            object : Ruleset by TestRuleset {
                override fun resolve(
                    context: GameContext,
                    state: GameState,
                    action: GameAction,
                    dice: Dice,
                ): ActionResult {
                    if (action !is GameAction.MoveCounter) return TestRuleset.resolve(context, state, action, dice)
                    repeat(3) { dice.roll() }
                    return ActionResult.Rejected(TestRejection("changed my mind"))
                }
            }
        val used = TestGames.engine(diceThenReject)
        val fresh = TestGames.engine(diceThenReject)
        val turnOne = (used.replay(used.start(7), TestGames.ACTIONS.take(7)) as ReplayResult.Completed).state
        val combat = assertIs<ActionResult.Applied>(used.apply(turnOne, GameAction.EndPhase(Side.AXIS))).state
        val move = GameAction.MoveCounter(Side.AXIS, AA_L1, listOf(HexCoord(1, 0)))

        assertEquals(
            ActionResult.Rejected(TestRejection("changed my mind")),
            used.apply(turnOne, move),
        )
        val afterRejection = used.apply(combat, TestGames.ACTIONS[9])
        val withoutRejection = fresh.apply(combat, TestGames.ACTIONS[9])

        assertEquals(withoutRejection, afterRejection)
        assertEquals(
            Dice(combat.rng).also { it.roll() }.state,
            assertIs<ActionResult.Applied>(afterRejection).state.rng,
        )
    }
}

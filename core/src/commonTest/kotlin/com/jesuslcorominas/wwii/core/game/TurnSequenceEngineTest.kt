package com.jesuslcorominas.wwii.core.game

import com.jesuslcorominas.wwii.core.game.json.GameJson
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.ruleset.TestRulesets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** The engine walks the turn sequence of [StandardRuleset]: turn starts, initiative and invalid positions. */
class TurnSequenceEngineTest {
    private val engine = TestGames.engine(StandardRuleset(TestRulesets.unitRolls().config))

    /** Ends every phase of the campaign, from [start] until nothing follows. */
    private fun playAll(start: GameState): Pair<List<GameAction>, List<GameEvent>> {
        val actions = mutableListOf<GameAction>()
        val events = mutableListOf<GameEvent>()
        var state = start
        while (true) {
            val action = GameAction.EndPhase(state.activeSide)
            val result = engine.apply(state, action)
            if (result is ActionResult.Rejected) {
                assertEquals(EngineRejection.NoNextPhase(state.position), result.reason)
                return actions to events
            }
            result as ActionResult.Applied
            actions += action
            events += result.events
            state = result.state
        }
    }

    @Test
    fun theStartingStateHoldsTheDeploymentOrder() {
        val start = engine.start(seed = 1)

        assertEquals(listOf(Side.AXIS, Side.WESTERN_ALLIES), start.turnOrder)
        assertEquals(TurnPosition(0, Side.AXIS, StandardRuleset.DEPLOYMENT), start.position)
    }

    @Test
    fun everyTurnStartsWithItsOrderAndTheInitiativeIsRolledWithTheStateDice() {
        val (_, events) = playAll(engine.start(seed = 11))
        val starts = events.filterIsInstance<EngineEvent.TurnStarted>()

        assertEquals(listOf(1, 2, 3, 4), starts.map { it.turn })
        assertEquals(listOf(Side.AXIS, Side.WESTERN_ALLIES), starts[0].order)
        assertEquals(listOf(Side.WESTERN_ALLIES, Side.AXIS), starts[2].order)
        assertTrue(starts.filter { it.turn != 2 }.all { it.initiative.isEmpty() })

        val initiative = starts[1]
        assertEquals(listOf(Side.AXIS, Side.WESTERN_ALLIES), initiative.initiative.map { it.side })
        val rolled = events.filterIsInstance<EngineEvent.DiceRolled>().single().rolls
        assertEquals(initiative.initiative.map { it.value }, rolled.map { it.value })
        assertEquals(
            initiative.order.first(),
            (events[events.indexOf(initiative) + 1] as EngineEvent.PhaseStarted).position.side,
        )
    }

    @Test
    fun aWholeCampaignReplaysIdenticallyFromJson() {
        val start = engine.start(seed = 1939)
        val (actions, _) = playAll(start)
        assertEquals(2 + 4 * 2 * StandardRuleset.PHASES.size - 1, actions.size)
        val played = assertIs<ReplayResult.Completed>(engine.replay(start, actions)).state

        val text = GameJson.encodeSavedGame(SavedGame(start, actions))
        val replayed = assertIs<ReplayResult.Completed>(engine.replay(GameJson.decodeSavedGame(text))).state

        assertEquals(played, replayed)
        assertEquals(GameJson.encodeState(played), GameJson.encodeState(replayed))
        assertEquals(TurnPosition(4, Side.AXIS, StandardRuleset.END), played.position)
    }

    @Test
    fun theSeedDecidesTheInitiative() {
        val orders =
            (1L..30L).map { seed ->
                val (_, events) = playAll(engine.start(seed))
                events.filterIsInstance<EngineEvent.TurnStarted>().single { it.turn == 2 }.order
            }

        assertEquals(
            orders,
            (1L..30L).map { seed ->
                playAll(engine.start(seed))
                    .second
                    .filterIsInstance<EngineEvent.TurnStarted>()
                    .single {
                        it.turn ==
                            2
                    }.order
            },
        )
        assertNotEquals(1, orders.distinct().size, "30 seeds always gave the same order")
    }

    @Test
    fun aStateWithAnImpossiblePositionIsRejectedForEveryAction() {
        val start = engine.start(seed = 1)
        val turnOne =
            (
                engine.replay(
                    start,
                    List(2) {
                        GameAction.EndPhase(
                            if (it ==
                                0
                            ) {
                                Side.AXIS
                            } else {
                                Side.WESTERN_ALLIES
                            },
                        )
                    },
                ) as ReplayResult.Completed
            ).state
        assertEquals(TurnPosition(1, Side.AXIS, StandardRuleset.REINFORCEMENTS), turnOne.position)
        val order = turnOne.turnOrder
        val cases =
            mapOf(
                turnOne.copy(position = turnOne.position.copy(phase = PhaseId("bogus"))) to
                    PositionIssue.PhaseNotInTurn(PhaseId("bogus"), 1),
                turnOne.copy(position = turnOne.position.copy(side = Side.NEUTRAL)) to
                    PositionIssue.SideNotInOrder(Side.NEUTRAL, order),
                turnOne.copy(position = turnOne.position.copy(turn = -3)) to PositionIssue.TurnOutOfRange(-3, 4),
                turnOne.copy(position = turnOne.position.copy(turn = 99)) to PositionIssue.TurnOutOfRange(99, 4),
                turnOne.copy(turnOrder = order.reversed()) to PositionIssue.OrderDoesNotFitTurn(order.reversed(), 1),
            )

        for ((state, issue) in cases) {
            for (action in listOf(
                GameAction.EndPhase(state.activeSide),
                GameAction.MoveCounter(state.activeSide, TestGames.AA_L1, listOf(TestGames.AA_EAST)),
            )) {
                assertEquals(
                    ActionResult.Rejected(EngineRejection.InvalidPosition(state.position, state.turnOrder, issue)),
                    engine.apply(state, action),
                    "$issue / $action",
                )
            }
        }
    }

    @Test
    fun aDecodedStateWithABogusPhaseIsRejectedNotThrown() {
        val text =
            GameJson
                .encodeState(
                    engine.start(seed = 1),
                ).replace("\"phase\":\"deployment\"", "\"phase\":\"bogus\"")
        val state = GameJson.decodeState(text)

        val result = engine.apply(state, GameAction.EndPhase(Side.AXIS))

        assertIs<EngineRejection.InvalidPosition>(assertIs<ActionResult.Rejected>(result).reason)
    }
}

package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.combat.CombatEvent
import com.jesuslcorominas.mesademando.core.combat.CombatLog
import com.jesuslcorominas.mesademando.core.combat.CombatRejection
import com.jesuslcorominas.mesademando.core.combat.PendingAdvance
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.MovementLog
import com.jesuslcorominas.mesademando.core.movement.MovementWorld
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.AA
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.BB
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.reinforcement.ReinforcementEvent
import com.jesuslcorominas.mesademando.core.ruleset.InitiativeTieBreak
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrder
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrderRule
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrderSegment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** [GameAction.LoseTurn]: the turn closes by itself, wherever it was. */
class LoseTurnTest {
    private val order = listOf(Side.AXIS, Side.WESTERN_ALLIES, Side.USSR)

    private val aaLand1 = MovementWorld.counter(AA, 'L', 1)
    private val bbLand1 = MovementWorld.counter(BB, 'L', 1)
    private val duel = mapOf(aaLand1 to HexCoord(4, 1), bbLand1 to HexCoord(5, 0))

    /** The rules with initiative in every turn. */
    private fun RulesConfig.withInitiative() =
        copy(
            turnOrder =
                TurnOrder(
                    listOf(
                        TurnOrderSegment(
                            1,
                            TurnOrderRule.Initiative(
                                order,
                                InitiativeTieBreak.REVERSE_PREVIOUS_ORDER,
                                (1..6).toList(),
                            ),
                        ),
                    ),
                ),
        )

    private fun applied(result: ActionResult) = assertIs<ActionResult.Applied>(result)

    private fun GameContext.lose(state: GameState) =
        applied(GameEngine(this).apply(state, GameAction.LoseTurn(state.activeSide)))

    /** The turn of [state] closed by hand: everything placed by itself and every phase ended. */
    private fun GameContext.closeByHand(state: GameState): Pair<GameState, List<GameEvent>> {
        val engine = GameEngine(this)
        var current = state
        val events = mutableListOf<GameEvent>()
        while (!current.isOver && current.activeSide == state.activeSide && current.turn == state.turn) {
            val actions = AutoPlacement.placeActive(this, current) + GameAction.EndPhase(state.activeSide)
            for (action in actions) {
                val result = applied(engine.apply(current, action))
                current = result.state
                events += result.events
            }
        }
        return current to events
    }

    private fun assertLikeByHand(
        context: GameContext,
        state: GameState,
    ): ActionResult.Applied {
        val lost = context.lose(state)
        val (byHand, events) = context.closeByHand(state)
        assertEquals(byHand, lost.state)
        assertEquals(events, lost.events)
        return lost
    }

    @Test
    fun aDeploymentIsPlacedAndClosed() {
        val context = MovementWorld.context()
        val start = GameEngine(context).start(seed = 1)

        val lost = assertLikeByHand(context, start)

        assertEquals(TurnPosition(0, Side.WESTERN_ALLIES, StandardRuleset.DEPLOYMENT), lost.state.position)
        val own = start.counters.keys.filter { it.value.startsWith("AA") }
        assertTrue(own.all { lost.state.locationOf(it) is CounterLocation.OnMap })
    }

    @Test
    fun aHalfPlayedTurnKeepsWhatWasPlayedAndClosesTheRest() {
        val context = MovementWorld.context()
        val state = MovementWorld.state(context, duel)
        val moved =
            applied(
                GameEngine(context).apply(state, MovementWorld.move(Side.AXIS, aaLand1, HexCoord(4, 0))),
            ).state

        for (phase in listOf(StandardRuleset.REINFORCEMENTS, StandardRuleset.MOVEMENT, StandardRuleset.END)) {
            assertLikeByHand(context, state.copy(position = state.position.copy(phase = phase)))
        }
        val lost = context.lose(moved)

        assertEquals(CounterLocation.OnMap(HexCoord(4, 0)), lost.state.locationOf(aaLand1))
        assertEquals(TurnPosition(1, Side.WESTERN_ALLIES, StandardRuleset.REINFORCEMENTS), lost.state.position)
        assertTrue(lost.state.movement.isEmpty)
    }

    @Test
    fun theAttacksOwedAreForgiven() {
        val context = MovementWorld.context()
        val owed = mapOf(aaLand1 to listOf(HexCoord(5, 0)))
        val state =
            MovementWorld.state(context, duel).let {
                it.copy(
                    position = it.position.copy(phase = StandardRuleset.COMBAT),
                    movement = MovementLog(moved = owed.keys, mustAttack = owed),
                )
            }
        val refused =
            assertIs<ActionResult.Rejected>(GameEngine(context).apply(state, GameAction.EndPhase(Side.AXIS))).reason
        assertIs<CombatRejection.UnfulfilledObligation>(refused)

        for (phase in listOf(StandardRuleset.MOVEMENT, StandardRuleset.COMBAT)) {
            val lost = context.lose(state.copy(position = state.position.copy(phase = phase)))

            assertEquals(Side.WESTERN_ALLIES, lost.state.activeSide)
            assertEquals(state.counters, lost.state.counters)
            assertEquals(state.rng, lost.state.rng)
            assertTrue(lost.events.none { it is CombatEvent })
            assertTrue(lost.state.movement.isEmpty)
        }
    }

    @Test
    fun anOpenAdvanceClosesWithNobodyAdvancing() {
        val context = MovementWorld.context()
        val state =
            MovementWorld.state(context, mapOf(aaLand1 to HexCoord(4, 1))).let {
                it.copy(
                    position = it.position.copy(phase = StandardRuleset.COMBAT),
                    combat = CombatLog(setOf(aaLand1), PendingAdvance(listOf(HexCoord(5, 0)), listOf(aaLand1))),
                )
            }

        val lost = assertLikeByHand(context, state)

        assertEquals(CounterLocation.OnMap(HexCoord(4, 1)), lost.state.locationOf(aaLand1))
        assertNull(lost.state.combat.pendingAdvance)
    }

    /** The last side of turn [turn], at the start of its turn, with one counter of each nation at home. */
    private fun lastSideOf(
        context: GameContext,
        turn: Int,
        owners: Map<CityId, NationId> = emptyMap(),
    ): GameState {
        val placed =
            mapOf(
                ConquestWorld.land(ConquestWorld.AA, 1) to HexCoord(1, 0),
                ConquestWorld.land(ConquestWorld.BB, 1) to HexCoord(4, 0),
                ConquestWorld.land(ConquestWorld.RR, 1) to HexCoord(6, 0),
            )
        return ConquestWorld
            .state(context, placed, Side.USSR, owners)
            .copy(position = TurnPosition(turn, Side.USSR, StandardRuleset.REINFORCEMENTS))
    }

    @Test
    fun theTurnThatDecidesTheGameEndsItWithoutRollingForTheNext() {
        val context = ConquestWorld.context { it.withInitiative() }
        val state = lastSideOf(context, turn = 1, owners = mapOf(ConquestWorld.ALFA to ConquestWorld.BB))

        val lost = assertLikeByHand(context, state)

        // The side that lost its turn wins the game all the same.
        val result = GameResult.Won(listOf(Side.WESTERN_ALLIES, Side.USSR), VictoryReason.SURRENDER, 1)
        assertEquals(result, lost.state.result)
        assertEquals(EngineEvent.GameEnded(result), lost.events.last())
        assertEquals(TurnPosition(1, Side.USSR, StandardRuleset.END), lost.state.position)
        assertEquals(state.rng, lost.state.rng)
        assertEquals(
            ActionResult.Rejected(EngineRejection.GameOver(result)),
            GameEngine(context).apply(lost.state, GameAction.LoseTurn(Side.USSR)),
        )
    }

    @Test
    fun theLastTurnOfTheCampaignEndsInADraw() {
        val context = ConquestWorld.context { it.withInitiative() }

        val lost = assertLikeByHand(context, lastSideOf(context, turn = 4))

        assertEquals(GameResult.Drawn(4, DrawReason.CAMPAIGN_OVER), lost.state.result)
        assertTrue(lost.events.none { it is EngineEvent.DiceRolled })
    }

    @Test
    fun theInitiativeOfTheNextTurnIsRolledAsAlwaysAndADoubleTurnIsNotLost() {
        val context = ConquestWorld.context { it.withInitiative() }
        val firsts = mutableSetOf<Side>()

        for (seed in 1L..30L) {
            val state = lastSideOf(context, turn = 1).copy(rng = RngState.seeded(seed))
            val lost = assertLikeByHand(context, state)

            val started = lost.events.filterIsInstance<EngineEvent.TurnStarted>().single()
            val rolled = lost.events.filterIsInstance<EngineEvent.DiceRolled>().single()
            assertEquals(started.initiative.map { it.value }, rolled.rolls.map { it.value })
            val next = TurnPosition(2, started.order.first(), StandardRuleset.REINFORCEMENTS)
            assertEquals(next, lost.state.position)
            firsts += started.order.first()
        }

        assertTrue(Side.USSR in firsts && firsts.size > 1, "the seeds give a double turn and another order: $firsts")
    }

    @Test
    fun aCounterOfTheDeploymentWithNoLegalHexIsLost() {
        val context = MovementWorld.context()
        val planes = listOf(1, 2).map { MovementWorld.counter(AA, 'A', it) }
        // The only airport of the side is taken by a counter of another one.
        val state =
            GameEngine(context).start(seed = 1).withCounter(bbLand1, CounterLocation.OnMap(HexCoord(0, 0)))

        val lost = assertLikeByHand(context, state)

        assertEquals(
            listOf(planes),
            lost.events.filterIsInstance<ReinforcementEvent.ReinforcementsLost>().map { it.counters },
        )
        assertTrue(planes.all { lost.state.locationOf(it) == CounterLocation.Eliminated })
        assertEquals(Side.WESTERN_ALLIES, lost.state.activeSide)
    }

    @Test
    fun aReinforcementWithNoLegalHexIsLost() {
        val context = TestGames.context(StandardRuleset(TestRulesets.unitRolls().config))
        // Bravo comes in turn 2: its home is conquered and its colony, still its own, is full of the enemy.
        val start = GameEngine(context).start(seed = 1)
        val state =
            start
                .copy(
                    position = TurnPosition(2, Side.WESTERN_ALLIES, StandardRuleset.REINFORCEMENTS),
                    cityOwners =
                        start.cityOwners +
                            listOf("bravo-city", "bravo-port").associate { CityId(it) to NationId("AA") },
                ).withCounter(TestGames.AA_L1, CounterLocation.OnMap(TestGames.COLONY_TOWN))
                .withCounter(TestGames.AA_L2, CounterLocation.OnMap(HexCoord(3, 3)))
                .withCounter(TestGames.AA_A1, CounterLocation.OnMap(TestGames.ALFA_CITY))

        val lost = assertLikeByHand(context, state)

        val late = listOf(TestGames.BB_L1, TestGames.BB_L2)
        assertEquals(
            listOf(late),
            lost.events.filterIsInstance<ReinforcementEvent.ReinforcementsLost>().map { it.counters },
        )
        assertTrue(late.all { lost.state.locationOf(it) == CounterLocation.Eliminated })
    }

    @Test
    fun onlyTheActiveSideLosesItsTurn() {
        val context = MovementWorld.context()
        val start = GameEngine(context).start(seed = 1)

        assertEquals(
            ActionResult.Rejected(EngineRejection.NotActiveSide(Side.AXIS, Side.USSR)),
            GameEngine(context).apply(start, GameAction.LoseTurn(Side.USSR)),
        )
    }

    /** Closes the movement but never the combat. */
    private object NeverEndingCombat : Ruleset by TestRuleset {
        val reason = TestRejection("the combat goes on")

        override fun onPhaseEnd(
            context: GameContext,
            state: GameState,
            step: TurnStep,
            dice: Dice,
        ): ActionResult =
            if (state.phase == TestRuleset.COMBAT) ActionResult.Rejected(reason) else ActionResult.Applied(state)
    }

    @Test
    fun aPhaseTheRulesetDoesNotCloseRejectsTheWholeAction() {
        val engine = TestGames.engine(NeverEndingCombat)
        val movement =
            assertIs<ReplayResult.Completed>(engine.replay(engine.start(seed = 1), TestGames.ACTIONS.take(7))).state

        assertEquals(
            ActionResult.Rejected(NeverEndingCombat.reason),
            engine.apply(movement, GameAction.LoseTurn(Side.AXIS)),
        )
    }

    /**
     * The same literal values on every platform: three deployments with several counters and ties between hexes,
     * and the initiative that follows. The order of the maps of the state does not matter.
     */
    @Test
    fun theSameCountersEndOnTheSameHexesOnEveryPlatform() {
        val context = MovementWorld.context(MovementWorld.classic.withInitiative())
        val start = GameEngine(context).start(seed = 1939)
        val shuffled =
            start.copy(
                counters =
                    start.counters
                        .toList()
                        .reversed()
                        .toMap(),
            )

        for (initial in listOf(start, shuffled)) {
            var end = initial
            repeat(order.size) { end = context.lose(end).state }

            assertEquals(
                DEPLOYED,
                end.counters.map { (id, at) -> id.value to (at as CounterLocation.OnMap).hex }.toMap(),
            )
            assertEquals(listOf(Side.USSR, Side.AXIS, Side.WESTERN_ALLIES), end.turnOrder)
            assertEquals(TurnPosition(1, Side.USSR, StandardRuleset.REINFORCEMENTS), end.position)
            // Three dice after the seed, one per side.
            assertEquals(RngState(-2691343689449505838), end.rng)
        }
    }

    private companion object {
        /** The planes go first and share the only airport; the land counters spread over the free hexes. */
        val DEPLOYED =
            mapOf(
                "AA-A01" to HexCoord(0, 0),
                "AA-A02" to HexCoord(0, 0),
                "AA-L01" to HexCoord(1, 0),
                "AA-L02" to HexCoord(2, 0),
                "AA-L03" to HexCoord(3, 0),
                "AA-L04" to HexCoord(4, 0),
                "AA-L05" to HexCoord(0, 1),
                "AA-L06" to HexCoord(2, 1),
                "AA-N01" to HexCoord(0, 3),
                "AA-N02" to HexCoord(1, 3),
                "BB-A01" to HexCoord(7, 0),
                "BB-L01" to HexCoord(5, 0),
                "BB-L02" to HexCoord(6, 0),
                "BB-L03" to HexCoord(5, 1),
                "BB-L04" to HexCoord(6, 1),
                "BB-N01" to HexCoord(8, 0),
                "BB-N02" to HexCoord(8, 1),
                "NN-L01" to HexCoord(6, 5),
                "RR-L01" to HexCoord(0, 4),
                "RR-L02" to HexCoord(1, 4),
                "RR-L03" to HexCoord(2, 4),
            )
    }
}

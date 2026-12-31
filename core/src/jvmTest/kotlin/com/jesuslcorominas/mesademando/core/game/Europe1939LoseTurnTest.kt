package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.ai.AiTurn
import com.jesuslcorominas.mesademando.core.ai.Europe1939AiWorld
import com.jesuslcorominas.mesademando.core.ai.HeuristicAi
import com.jesuslcorominas.mesademando.core.combat.Combat
import com.jesuslcorominas.mesademando.core.combat.CombatEvent
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.reinforcement.ReinforcementEvent
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The turn lost at any moment of whole games of the scenarios, with the real data and both rulesets. */
class Europe1939LoseTurnTest {
    private enum class Seen { ADVANCE_OPEN, ATTACKS_OWED, ABOARD, PLACED, INITIATIVE, GAME_OVER }

    /** [before] after its side loses the turn, checked against closing it by hand. */
    private fun lose(
        context: GameContext,
        before: GameState,
        seen: MutableSet<Any>,
    ): GameState {
        val engine = GameEngine(context)
        val action = GameAction.LoseTurn(before.activeSide)
        val lost = assertIs<ActionResult.Applied>(engine.apply(before, action), "${before.position}")
        val after = lost.state

        assertTrue(after.isOver || after.activeSide != before.activeSide || after.turn != before.turn)
        assertTrue(lost.events.none { it is CombatEvent })
        val placeable = context.ruleset.placements(context, before).keys
        assertTrue(
            lost.events.filterIsInstance<ReinforcementEvent.ReinforcementsLost>().all { event ->
                event.counters.none { it in placeable }
            },
        )
        // Nothing moves, and only what an ordinary end of turn takes away is gone.
        val byHand = closedByHand(context, before)
        assertEquals(byHand, after, "${before.position}")
        for ((id, location) in before.counters) {
            if (location !is CounterLocation.OnMap && location !is CounterLocation.Aboard) continue
            val now = after.locationOf(id)
            assertTrue(now == location || now == CounterLocation.Eliminated, "$id went from $location to $now")
        }

        seen += before.phase
        if (before.combat.pendingAdvance != null) seen += Seen.ADVANCE_OPEN
        val owes = before.phase == StandardRuleset.COMBAT && Combat.openObligations(context, before).isNotEmpty()
        if (owes) seen += Seen.ATTACKS_OWED
        if (before.counters.values.any { it is CounterLocation.Aboard }) seen += Seen.ABOARD
        if (placeable.isNotEmpty()) seen += Seen.PLACED
        if (after.rng != before.rng) seen += Seen.INITIATIVE
        if (after.isOver) seen += Seen.GAME_OVER
        return after
    }

    /** The turn of [before] closed with ordinary actions, from the same position but owing no attack. */
    private fun closedByHand(
        context: GameContext,
        before: GameState,
    ): GameState {
        val engine = GameEngine(context)
        var state = before.copy(movement = before.movement.copy(mustAttack = emptyMap()))
        while (!state.isOver && state.activeSide == before.activeSide && state.turn == before.turn) {
            for (action in AutoPlacement.placeActive(context, state) + GameAction.EndPhase(state.activeSide)) {
                state = assertIs<ActionResult.Applied>(engine.apply(state, action)).state
            }
        }
        return state
    }

    /** Loses the turn before every action of a game of each ruleset; [also] is what only this scenario has to show. */
    private fun lostAfterEveryAction(
        scenario: Int,
        also: Set<Seen> = emptySet(),
    ) {
        val seen = mutableSetOf<Any>()
        for (preset in Europe1939Rulesets.all) {
            val context = Europe1939AiWorld.context(Europe1939AiWorld.scenarios[scenario], preset)
            val engine = GameEngine(context)
            val game = Europe1939AiWorld.play(context, seed = 1, player = HeuristicAi())
            var state = game.start
            for (action in game.actions) {
                lose(context, state, seen)
                state = assertIs<ActionResult.Applied>(engine.apply(state, action)).state
            }
            assertEquals(game.end, state)
        }
        val wanted: Set<Any> =
            StandardRuleset.PHASES.toSet() + StandardRuleset.DEPLOYMENT + Seen.ADVANCE_OPEN + Seen.ATTACKS_OWED +
                Seen.PLACED + Seen.GAME_OVER + also
        assertEquals(emptySet(), wanted - seen)
    }

    @Test
    fun anyMomentOfTheFirstScenario() = lostAfterEveryAction(0)

    @Test
    fun anyMomentOfTheSecondScenario() = lostAfterEveryAction(1, also = setOf(Seen.ABOARD))

    @Test
    fun anyMomentOfTheThirdScenario() = lostAfterEveryAction(2)

    @Test
    fun everyScenarioIsCovered() = assertEquals(3, Europe1939AiWorld.scenarios.size)

    @Test
    fun aGameGoesOnToItsEndWhenASideOrEverySideLosesEveryTurn() {
        val seen = mutableSetOf<Any>()
        for (setup in Europe1939AiWorld.setups) {
            for (preset in Europe1939Rulesets.all) {
                val context = Europe1939AiWorld.context(setup, preset)
                val start = GameEngine(context).start(seed = 7)
                val everyone = start.turnOrder.toSet()
                // The whole campaign is played by nobody: the AI would take too long for what it adds.
                val losers: List<Set<Side>> =
                    if (setup.region == null) listOf(everyone) else listOf(setOf(start.turnOrder.first()), everyone)
                for (losing in losers) {
                    var state = start
                    while (!state.isOver) {
                        state =
                            if (state.activeSide in losing) {
                                lose(context, state, seen)
                            } else {
                                AiTurn.playTurn(HeuristicAi(), context, state).state
                            }
                    }
                    assertEquals(state, GameJson.decodeState(GameJson.encodeState(state)))
                }
            }
        }
        assertTrue(Seen.INITIATIVE in seen && Seen.GAME_OVER in seen, "$seen")
    }
}

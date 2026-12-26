package com.jesuslcorominas.mesademando.core.victory

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.AA
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.ALFA
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.BB
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.BRAVO_A
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.BRAVO_B
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.BRAVO_CITIES
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.RED
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.RR
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.land
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.DrawReason
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/**
 * What decided a finished game, on the board of [VictoryTest]. Every game ends through the engine, so what is
 * explained is what `Victory.judge` decided.
 */
class VictoryExplainTest {
    private val axis = listOf(Side.AXIS)
    private val allies = listOf(Side.WESTERN_ALLIES, Side.USSR)

    private val balanced: Map<CounterId, HexCoord> =
        mapOf(land(AA, 1) to HexCoord(1, 0), land(BB, 1) to HexCoord(4, 0), land(RR, 1) to HexCoord(6, 0))

    private fun context(vararg cities: CityVictoryCondition): GameContext =
        ConquestWorld.context { it.copy(cityVictory = CityVictoryRules(cities.toList())) }

    /** The game after the USSR, last to play, closes [turn] (4 is the last one). */
    private fun ended(
        context: GameContext,
        placed: Map<CounterId, HexCoord> = balanced,
        owners: Map<CityId, NationId> = emptyMap(),
        turn: Int = 1,
    ): GameState {
        val state =
            ConquestWorld.state(context, placed, Side.USSR, owners).let {
                it.copy(position = it.position.copy(turn = turn))
            }
        return assertIs<ActionResult.Applied>(GameEngine(context).apply(state, GameAction.EndPhase(Side.USSR))).state
    }

    private fun assertWon(
        sides: List<Side>,
        reason: VictoryReason,
        state: GameState,
    ) {
        val result = assertIs<GameResult.Won>(state.result)
        assertEquals(sides to reason, result.sides to result.reason)
    }

    @Test
    fun aGameInProgressHasNothingToExplain() {
        val context = context()

        assertNull(Victory.explain(context, ended(context)))
    }

    @Test
    fun aSurrenderNamesTheConqueredMajorsOfTheLosers() {
        val context = context()
        val state = ended(context, owners = BRAVO_CITIES.associateWith { AA } + (RED to AA))

        assertWon(axis, VictoryReason.SURRENDER, state)
        assertEquals(VictoryDetail.Surrender(listOf(BB, RR)), Victory.explain(context, state))
    }

    @Test
    fun anAnnihilationNamesTheDefeatedSides() {
        val context = context()
        val state = ended(context, placed = mapOf(land(AA, 1) to HexCoord(1, 0)))

        assertWon(axis, VictoryReason.ANNIHILATION, state)
        assertEquals(VictoryDetail.Annihilation(allies), Victory.explain(context, state))
    }

    @Test
    fun aForceRatioGivesTheCountersOfBothParts() {
        val context = context()
        val state = ended(context, placed = balanced + (land(BB, 2) to HexCoord(5, 0)))

        assertWon(allies, VictoryReason.FORCE_RATIO, state)
        assertEquals(VictoryDetail.ForceRatio(counters = 3, enemyCounters = 1), Victory.explain(context, state))
    }

    @Test
    fun keyCitiesAreThoseOfTheListTheWinnersHold() {
        val context =
            context(
                CityVictoryCondition.HoldAll(listOf(ALFA, RED)),
                CityVictoryCondition.HoldAll(listOf(BRAVO_A, RED)),
            )
        val state = ended(context)

        assertWon(allies, VictoryReason.HOLD_ALL_CITIES, state)
        assertEquals(VictoryDetail.KeyCities(listOf(BRAVO_A, RED)), Victory.explain(context, state))
    }

    private val cities = listOf(ALFA, BRAVO_A, BRAVO_B, RED)
    private val axisGoal = CityVictoryCondition.HoldAtLeastAtEnd(cities, minimum = 2, sides = setOf(Side.AXIS))

    @Test
    fun anEndGoalGivesTheCitiesHeldAndTheGoalOfTheWinners() {
        val alliedGoal = CityVictoryCondition.HoldAtLeastAtEnd(cities, minimum = 3, sides = setOf(Side.USSR))
        val context = context(axisGoal, alliedGoal)
        val state = ended(context, turn = 4)

        assertWon(allies, VictoryReason.HOLD_CITIES_AT_END, state)
        assertEquals(
            VictoryDetail.EndGoal(GoalStanding(allies, held = 3, total = 4, minimum = 3)),
            Victory.explain(context, state),
        )
    }

    @Test
    fun aDrawnCampaignTellsHowEachCoalitionStood() {
        val alliedGoal = CityVictoryCondition.HoldAtLeastAtEnd(cities, minimum = 4, sides = setOf(Side.USSR))
        val context = context(axisGoal, alliedGoal)
        val state = ended(context, turn = 4)

        assertEquals(GameResult.Drawn(4, DrawReason.CAMPAIGN_OVER), state.result)
        assertEquals(
            VictoryDetail.CampaignOver(
                listOf(
                    GoalStanding(axis, held = 1, total = 4, minimum = 2),
                    GoalStanding(allies, held = 3, total = 4, minimum = 4),
                ),
            ),
            Victory.explain(context, state),
        )
    }

    @Test
    fun aDrawnCampaignWithoutGoalsHasNoStandings() {
        val context = context()
        val state = ended(context, turn = 4)

        assertEquals(VictoryDetail.CampaignOver(emptyList()), Victory.explain(context, state))
    }

    @Test
    fun aDrawByGoalsTellsHowEachCoalitionReachedItsOwn() {
        val alliedGoal = CityVictoryCondition.HoldAtLeastAtEnd(cities, minimum = 1, sides = setOf(Side.USSR))
        val context = context(axisGoal, alliedGoal)
        // The axis takes red: two cities each.
        val state = ended(context, owners = mapOf(RED to AA), turn = 4)

        assertEquals(
            VictoryDetail.Simultaneous(
                VictoryReason.HOLD_CITIES_AT_END,
                listOf(
                    GoalStanding(axis, held = 2, total = 4, minimum = 2),
                    GoalStanding(allies, held = 2, total = 4, minimum = 1),
                ),
            ),
            Victory.explain(context, state),
        )
    }

    @Test
    fun aSimultaneousVictoryTellsWhichConditionBothMet() {
        val surrender = context()
        val both = ended(surrender, owners = mapOf(ALFA to BB) + BRAVO_CITIES.associateWith { AA } + (RED to AA))
        val keys = context(CityVictoryCondition.HoldAll(listOf(ALFA)), CityVictoryCondition.HoldAll(listOf(RED)))
        val keysHeld = ended(keys)
        val goals = context(CityVictoryCondition.HoldAtLeastAtEnd(cities, minimum = 1))
        val goalsMet = ended(goals, turn = 4)

        for ((context, state, reason) in listOf(
            Triple(surrender, both, VictoryReason.SURRENDER),
            Triple(keys, keysHeld, VictoryReason.HOLD_ALL_CITIES),
            Triple(goals, goalsMet, VictoryReason.HOLD_CITIES_AT_END),
        )) {
            assertEquals(DrawReason.SIMULTANEOUS_VICTORY, assertIs<GameResult.Drawn>(state.result).reason)
            assertEquals(reason, assertIs<VictoryDetail.Simultaneous>(Victory.explain(context, state)).reason)
        }
    }
}

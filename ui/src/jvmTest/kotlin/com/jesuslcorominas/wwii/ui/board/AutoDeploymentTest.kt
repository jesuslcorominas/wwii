package com.jesuslcorominas.wwii.ui.board

import com.jesuslcorominas.wwii.core.game.ActionResult
import com.jesuslcorominas.wwii.core.game.CounterLocation
import com.jesuslcorominas.wwii.core.game.GameAction
import com.jesuslcorominas.wwii.core.game.GameContext
import com.jesuslcorominas.wwii.core.game.GameEngine
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.core.game.ReplayResult
import com.jesuslcorominas.wwii.core.game.json.GameJson
import com.jesuslcorominas.wwii.core.map.HexCoord
import com.jesuslcorominas.wwii.core.reinforcement.Placement
import com.jesuslcorominas.wwii.ui.board.play.RealGames
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class AutoDeploymentTest {
    private val context = RealData.board.context

    @Test
    fun theDeploymentIsPlayedWithEngineActions() {
        val fresh = GameEngine(context).start(SampleCampaign.SEED)
        val actions = AutoDeployment.actions(context, fresh)

        assertTrue(actions.all { it is GameAction.PlaceCounter || it is GameAction.EndPhase })
        assertEquals(fresh.turnOrder.size, actions.count { it is GameAction.EndPhase })
        val replayed = assertIs<ReplayResult.Completed>(GameEngine(context).replay(fresh, actions)).state
        assertEquals(AutoDeployment.deploy(context, fresh), replayed)
    }

    @Test
    fun theActionsDeployLikeThePlacementTheyReplace() {
        for (ruleset in listOf(RealGames.CLASSIC, RealGames.ADVANCED)) {
            val context = RealGames.context(ruleset)
            val fresh = GameEngine(context).start(SampleCampaign.SEED)

            assertEquals(
                GameJson.encodeState(placedThenClosed(context, fresh)),
                GameJson.encodeState(AutoDeployment.deploy(context, fresh)),
                ruleset,
            )
        }
    }

    @Test
    fun placingPutsEveryCounterOfThePlayingSidesOnTheMap() {
        val fresh = GameEngine(context).start(SampleCampaign.SEED)
        val playing = fresh.turnOrder.toSet()
        val placed = AutoDeployment.deploy(context, fresh)
        for ((id, location) in fresh.counters) {
            if (location !is CounterLocation.PendingDeployment) continue
            val side = fresh.sideOf(context.counter(id)!!.nation)
            if (side in playing) assertTrue(placed.locationOf(id) is CounterLocation.OnMap, "$id was not placed")
        }
    }

    @Test
    fun theSampleGameCloseTheDeploymentAndStartsTheFirstTurn() {
        val fresh = GameEngine(context).start(SampleCampaign.SEED)
        val state = AutoDeployment.start(context, SampleCampaign.SEED)
        assertNotEquals(fresh.turn, state.turn, "the deployment is closed")
        assertEquals(0, state.counters.values.count { it is CounterLocation.PendingDeployment })
        val deployed = fresh.counters.values.count { it is CounterLocation.PendingDeployment }
        assertEquals(deployed, state.counters.values.count { it is CounterLocation.OnMap })
    }

    @Test
    fun theSampleGameIsAlwaysTheSame() {
        assertEquals(
            AutoDeployment.start(context, SampleCampaign.SEED),
            AutoDeployment.start(context, SampleCampaign.SEED),
        )
    }

    @Test
    fun placingTheActiveSideLeavesItNothingToPlaceAndThePhaseOpen() {
        val fresh = GameEngine(context).start(SampleCampaign.SEED)

        val placements = AutoDeployment.placeActive(context, fresh)

        assertTrue(placements.all { it.side == fresh.activeSide })
        val placed = assertIs<ReplayResult.Completed>(GameEngine(context).replay(fresh, placements)).state
        assertEquals(emptyMap(), context.ruleset.placements(context, placed))
        assertEquals(fresh.position, placed.position)
    }

    @Test
    fun placingTheActiveSideAfterSomePlacementsPlacesOnlyTheRest() {
        val fresh = GameEngine(context).start(SampleCampaign.SEED)
        val firstTwo = AutoDeployment.placeActive(context, fresh).take(2)
        val partly = assertIs<ReplayResult.Completed>(GameEngine(context).replay(fresh, firstTwo)).state

        val rest = AutoDeployment.placeActive(context, partly)

        assertTrue(rest.none { place -> firstTwo.any { it.counter == place.counter } })
        val placed = assertIs<ReplayResult.Completed>(GameEngine(context).replay(partly, rest)).state
        assertEquals(emptyMap(), context.ruleset.placements(context, placed))
    }

    /**
     * How the deployment was placed before it was played with actions: every counter put straight into the
     * state, then each side closing its phase. The actions must give the same game.
     */
    private fun placedThenClosed(
        context: GameContext,
        initial: GameState,
    ): GameState {
        var placed = initial
        val playing = initial.turnOrder.toSet()
        val occupancy = HashMap<HexCoord, Int>()
        for ((id, location) in initial.counters.entries.sortedBy { it.key.value }) {
            val pending = location as? CounterLocation.PendingDeployment ?: continue
            val counter = context.counter(id) ?: continue
            val side = placed.sideOfOrNull(counter.nation) ?: continue
            if (side !in playing) continue
            val hexes = Placement.deploymentHexes(context, placed, pending.territory, counter.type, side)
            val hex = hexes.minByOrNull { occupancy[it] ?: 0 } ?: continue
            occupancy[hex] = (occupancy[hex] ?: 0) + 1
            placed = placed.withCounter(id, CounterLocation.OnMap(hex))
        }
        val engine = GameEngine(context)
        repeat(placed.turnOrder.size) {
            placed = assertIs<ActionResult.Applied>(engine.apply(placed, GameAction.EndPhase(placed.activeSide))).state
        }
        return placed
    }
}

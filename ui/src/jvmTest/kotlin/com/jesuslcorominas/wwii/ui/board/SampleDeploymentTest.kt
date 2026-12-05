package com.jesuslcorominas.wwii.ui.board

import com.jesuslcorominas.wwii.core.game.CounterLocation
import com.jesuslcorominas.wwii.core.game.GameEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SampleDeploymentTest {
    private val context = RealData.board.context

    @Test
    fun placingPutsEveryCounterOfThePlayingSidesOnTheMap() {
        val fresh = GameEngine(context).start(SampleCampaign.SEED)
        val playing = fresh.turnOrder.toSet()
        val placed = SampleDeployment.place(context, fresh)
        for ((id, location) in fresh.counters) {
            if (location !is CounterLocation.PendingDeployment) continue
            val side = fresh.sideOf(context.counter(id)!!.nation)
            if (side in playing) assertTrue(placed.locationOf(id) is CounterLocation.OnMap, "$id was not placed")
        }
    }

    @Test
    fun theSampleGameCloseTheDeploymentAndStartsTheFirstTurn() {
        val fresh = GameEngine(context).start(SampleCampaign.SEED)
        val state = SampleDeployment.start(context, SampleCampaign.SEED)
        assertNotEquals(fresh.turn, state.turn, "the deployment is closed")
        assertEquals(0, state.counters.values.count { it is CounterLocation.PendingDeployment })
        val deployed = fresh.counters.values.count { it is CounterLocation.PendingDeployment }
        assertEquals(deployed, state.counters.values.count { it is CounterLocation.OnMap })
    }

    @Test
    fun theSampleGameIsAlwaysTheSame() {
        assertEquals(
            SampleDeployment.start(context, SampleCampaign.SEED),
            SampleDeployment.start(context, SampleCampaign.SEED),
        )
    }
}

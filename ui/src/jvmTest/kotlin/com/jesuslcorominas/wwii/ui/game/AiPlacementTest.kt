package com.jesuslcorominas.wwii.ui.game

import com.jesuslcorominas.wwii.core.game.GameAction
import com.jesuslcorominas.wwii.core.game.GameEngine
import com.jesuslcorominas.wwii.ui.board.AutoDeployment
import com.jesuslcorominas.wwii.ui.board.SampleCampaign
import com.jesuslcorominas.wwii.ui.board.play.PlayLog
import com.jesuslcorominas.wwii.ui.board.play.RealGames
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class AiPlacementTest {
    private val context = RealGames.context(RealGames.CLASSIC)
    private val start = GameEngine(context).start(SampleCampaign.SEED)

    @Test
    fun aSideNotPlayedByThePersonDeploysAutomaticallyAndClosesItsPhase() {
        val log = PlayLog.of(context, start)

        val actions = AiPlacement.actions(log, humanSides = emptySet())

        assertEquals(AutoDeployment.placeActive(context, start) + GameAction.EndPhase(start.activeSide), actions)
        var played = log
        for (action in actions) played = (played.apply(action) as PlayLog.Step.Applied).log
        assertNotEquals(start.activeSide, played.state.activeSide)
    }

    @Test
    fun theSideOfThePersonIsNotPlayedForThem() {
        val log = PlayLog.of(context, start)

        assertEquals(emptyList(), AiPlacement.actions(log, humanSides = setOf(start.activeSide)))
    }

    @Test
    fun outsideTheDeploymentNothingIsPlayed() {
        val log = PlayLog.of(context, start, AutoDeployment.actions(context, start))

        assertEquals(emptyList(), AiPlacement.actions(log, humanSides = emptySet()))
    }
}

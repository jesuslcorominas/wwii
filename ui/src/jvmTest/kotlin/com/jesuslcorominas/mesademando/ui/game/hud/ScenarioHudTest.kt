package com.jesuslcorominas.mesademando.ui.game.hud

import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.setup.TurnPeriod
import com.jesuslcorominas.mesademando.core.setup.YearMonth
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.gameover.GameOverSummary
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import kotlin.test.Test
import kotlin.test.assertEquals

/** The HUD, the objectives and the end of a game of the test scenario (turns 3 to 5, axis against the west). */
class ScenarioHudTest {
    private val library by lazy { GameLibrary.of(TestData.withTestScenario()) }
    private val session by lazy { NewGameModel.initial(library).selectSetup("prueba-frente-oeste").start(seed = 3) }
    private val playing = listOf(Side.AXIS, Side.WESTERN_ALLIES)

    @Test
    fun theHudGivesTheTurnOfTheCampaignItsLastTurnAndItsMonths() {
        val state = AutoDeployment.start(session.context, seed = 3)
        val hud = HudModel.of(session.context, state, session.sides, session.yourSides)

        assertEquals(3, hud.turn)
        assertEquals(5, hud.lastTurn)
        assertEquals(TurnPeriod(YearMonth(1940, 5), YearMonth(1940, 8)), hud.period)
        assertEquals(playing, hud.counters.map { it.side })
    }

    @Test
    fun theObjectivesAreThoseOfTheScenario() {
        val state = AutoDeployment.start(session.context, seed = 3)
        val objectives = ObjectivesSummary.of(session.context, state, session.sides)

        assertEquals(10, objectives.total)
        assertEquals(playing, objectives.sides.map { it.side })
        assertEquals(5, objectives.lastTurn)
    }

    @Test
    fun theEndOfTheGameCountsTheCitiesOfTheScenario() {
        val state = AutoDeployment.start(session.context, seed = 3)
        val ended =
            state.copy(
                result = GameResult.Won(listOf(Side.WESTERN_ALLIES), VictoryReason.HOLD_CITIES_AT_END, 5),
            )
        val summary = GameOverSummary.of(session, ended)

        assertEquals(10, summary.objectiveCities)
        assertEquals(playing, summary.shares.map { it.side })
        assertEquals(listOf(Side.WESTERN_ALLIES), summary.winners)
    }
}

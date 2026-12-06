package com.jesuslcorominas.wwii.ui.game

import com.jesuslcorominas.wwii.core.game.CounterLocation
import com.jesuslcorominas.wwii.core.ruleset.RuleBlock
import com.jesuslcorominas.wwii.ui.TestData
import com.jesuslcorominas.wwii.ui.board.AutoDeployment
import com.jesuslcorominas.wwii.ui.board.BoardData
import com.jesuslcorominas.wwii.ui.board.RealData
import com.jesuslcorominas.wwii.ui.newgame.GameLibrary
import com.jesuslcorominas.wwii.ui.newgame.NewGameModel
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

/** The board shows the game the new game screen starts, not a sample. */
class GameBoardTest {
    private val library by lazy { GameLibrary.of(TestData.documents()) }

    @Test
    fun theBoardIsBuiltOnTheContextOfTheStartedGame() {
        val (base, other) = library.setups.first().presets
        val session =
            NewGameModel
                .initial(library)
                .selectPreset(base.id)
                .selectBlockSource(RuleBlock.COMBAT, other.id)
                .start(seed = 21)
        val data = runBlocking { BoardData.forGame(session.context) { RealData.read(it) } }
        assertSame(session.context, data.context)
        assertEquals(session.context.map.id, data.manifest.map)
        assertEquals("files/relief/${session.context.map.id}", data.reliefDir)
    }

    @Test
    fun theStartedGameIsDeployedAutomaticallyUntilThereIsADeploymentScreen() {
        val session = NewGameModel.initial(library).start(seed = 21)
        val initial = session.initialState
        val deployed = AutoDeployment.deploy(session.context, initial)
        assertNotEquals(initial.turn, deployed.turn, "the deployment is closed")
        assertEquals(0, deployed.counters.values.count { it is CounterLocation.PendingDeployment })
        assertEquals(initial.rules, deployed.rules)
        assertEquals(initial.seed, deployed.seed)
    }
}

package com.jesuslcorominas.mesademando.ui.game

import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.ruleset.RuleBlock
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.BoardData
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.board.play.PlacementPhase
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseAdvance
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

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
    fun theStartedGameOpensInItsInitialDeployment() {
        val session = NewGameModel.initial(library).start(seed = 21)
        val log = PlayLog.of(session.context, session.initialState)

        assertEquals(PlacementPhase.DEPLOYMENT, PlacementPhase.of(session.context, log.state))
        assertTrue(PhaseAdvance.unplacedCounters(log) > 0)
        assertEquals(
            0,
            log.state.counters.values
                .count { it is CounterLocation.OnMap },
        )
    }
}

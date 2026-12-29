package com.jesuslcorominas.mesademando.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.BoardData
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.board.play.CombatInteraction
import com.jesuslcorominas.mesademando.ui.board.play.CombatOptions
import com.jesuslcorominas.mesademando.ui.board.play.CombatPanel
import com.jesuslcorominas.mesademando.ui.board.play.CombatSelection
import com.jesuslcorominas.mesademando.ui.board.play.CombatView
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.board.play.RealGames
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.game.GameHud
import com.jesuslcorominas.mesademando.ui.game.hud.HudPanel
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseAdvance
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.layout
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.newgame.Seat
import com.jesuslcorominas.mesademando.ui.nodes
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A name that shrinks for its longest word to fit, down to no room at all: a window can get as narrow as it wants. */
class WholeWordsTextTest {
    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    /** Draws [content] at every width of [widths], in dp, in one scene. */
    private fun atEachWidth(
        widths: IntRange,
        scalePercent: Int,
        content: @Composable (widthDp: Int) -> Unit,
        read: (ImageComposeScene, widthDp: Int) -> Unit = { _, _ -> },
    ) {
        var width by mutableStateOf(widths.last)
        composed(AppLanguage.SPANISH, 400, 800, scalePercent, content = { content(width) }) { scene ->
            for (next in widths.reversed()) {
                width = next
                try {
                    repeat(2) { scene.render(it.toLong()).close() }
                } catch (e: IllegalStateException) {
                    throw AssertionError("$next dp, $scalePercent %: ${e.message}", e)
                }
                read(scene, next)
            }
        }
    }

    @Test
    fun theSizeFollowsTheRoomAndNeverIsZero() {
        val sizes = mutableMapOf<Int, Float>()
        atEachWidth(0..200, 100, { width ->
            Box(Modifier.width(width.dp)) { WholeWordsText(LONG, AppTheme.type.headlineMd, Color.White) }
        }) { scene, width ->
            val text = scene.nodes(merged = false).first { LONG in it.labels }
            sizes[width] =
                text
                    .layout()!!
                    .layoutInput.style.fontSize.value
        }

        val whole = sizes.getValue(200)
        assertEquals(whole, sizes.getValue(0), "with no room there is nothing to fit")
        assertTrue(sizes.values.all { it > 0f }, "$sizes")
        for (width in 2..200) assertTrue(sizes.getValue(width) >= sizes.getValue(width - 1), "$width dp: $sizes")
        assertTrue(sizes.getValue(40) < whole)
    }

    @Test
    fun aGameWithTheDetailOfAHexOpenFitsAnyWindow() {
        val initial = NewGameModel.initial(TestData.library())
        val session =
            initial.seats.keys
                .fold(initial) { model, side -> model.selectSeat(side, Seat.YOU) }
                .start(seed = 21)
        val context = session.context
        var log = PlayLog.of(context, session.initialState, AutoDeployment.actions(context, session.initialState))
        while (log.state.phase != StandardRuleset.MOVEMENT) {
            log = (PhaseAdvance.advance(log) as PhaseAdvance.Outcome.Advanced).log
        }
        val hex =
            context.map.hexes
                .first { it.city?.name == LONG }
                .coord
        val data = runBlocking { BoardData.forGame(context) { RealData.read(it) } }
        var shown = false

        atEachWidth(1..360, 100, { width ->
            Box(Modifier.size(width.dp, 800.dp)) {
                GameHud(data, session, log, HudPanel.Hex(hex), compute = Dispatchers.Unconfined) {}
            }
        }) { scene, width -> if (width == 360) shown = LONG in scene.labels() }

        assertTrue(shown, "the detail of the hex is not open")
    }

    @Test
    fun theCombatPanelFitsAnyWidth() {
        val log = RealGames.atCombat(RealGames.ADVANCED)
        val interaction = CombatInteraction(setOf(log.state.activeSide))
        val panel =
            CombatOptions
                .targets(log.context, log.state)
                .map { interaction.tap(log, CombatSelection.None, it, true).selection }
                .first()
                .let { CombatView.of(log.context, log.state, it).panel }

        for (scale in listOf(100, 130)) {
            atEachWidth(1..150, scale, { width ->
                Box(Modifier.width(width.dp)) {
                    CombatPanel(log.context, RealData.board.style, panel, AnimationLevel.NONE, {}, {}, {}, {}, {})
                }
            })
        }
    }

    private companion object {
        /** The longest word among the names of the data. */
        const val LONG = "Dnipropetrovsk"
    }
}

package com.jesuslcorominas.mesademando.ui.game.hud

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.board.play.AiGames
import com.jesuslcorominas.mesademando.ui.board.play.GameHistory
import com.jesuslcorominas.mesademando.ui.board.play.HistoryLine
import com.jesuslcorominas.mesademando.ui.board.play.HistoryTurn
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.board.play.historyLineText
import com.jesuslcorominas.mesademando.ui.brokenWords
import com.jesuslcorominas.mesademando.ui.click
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.cutTexts
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.node
import com.jesuslcorominas.mesademando.ui.nodes
import com.jesuslcorominas.mesademando.ui.save
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settle
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The history panel on a long game played by the AI: it fits a narrow phone, folds its turns and picks a line. */
class HistoryPanelTest {
    private val outputDir = File("build/reports/history")

    private fun sides(history: List<HistoryTurn>): List<Side> =
        history.flatMap { turn -> turn.blocks.map { it.side } }.distinct()

    @Test
    fun `a game of eighteen turns fits 360 dp in both languages and text sizes`() {
        for ((language, names) in listOf(AppLanguage.SPANISH to "", AppLanguage.ENGLISH to "en")) {
            val log = AiGames.played(LONG, names)
            val history = GameHistory.of(log)
            assertTrue(history.last().turn >= LONG || log.state.isOver, "the game reaches turn $LONG")
            for (scale in listOf(100, 130)) {
                val problems =
                    composed(language, widthDp = 360, heightDp = 800, textScalePercent = scale, content = {
                        Column(
                            Modifier.fillMaxSize(),
                        ) { HistoryPanel(log.context, history, sides(history), null, {}, {}) }
                    }) { scene ->
                        scene.save(outputDir.resolve("history-${language.name.lowercase()}-$scale.png"))
                        scene.cutTexts() + scene.brokenWords()
                    }
                assertEquals(emptyList(), problems, "$language at $scale %")
            }
        }
    }

    @Test
    fun `the last two turns are open and a tap folds or opens a turn`() {
        val log = AiGames.played(SHORT)
        val history = GameHistory.of(log)
        val turns = history.map { it.turn }
        assertTrue(turns.size >= 3, "at least three turns: $turns")
        val older = "Turno ${turns[turns.size - 3]}"
        composed(AppLanguage.SPANISH, widthDp = 360, heightDp = 4000, content = {
            Column(Modifier.fillMaxSize()) { HistoryPanel(log.context, history, sides(history), null, {}, {}) }
        }) { scene ->
            val states = { scene.foldStates() }
            // The two open turns take more than the screen: folded by hand, the older one comes into sight.
            for (open in listOf("Turno ${turns.last()}", "Turno ${turns[turns.size - 2]}")) {
                assertEquals("Desplegado", states()[open], open)
                assertNotNull(scene.node(open)).click()
                scene.settle()
                assertEquals("Plegado", states()[open], open)
            }
            assertEquals("Plegado", states()[older])
            val shown = scene.labels().size
            assertNotNull(scene.node(older)).click()
            scene.settle()
            assertEquals("Desplegado", states()[older])
            assertTrue(scene.labels().size > shown, "the turn shows its lines")
        }
    }

    @Test
    fun `tapping a line picks it and a chip leaves only its sort of line`() {
        val log = AiGames.played(SHORT)
        val history = GameHistory.of(log)
        val line =
            history
                .last()
                .blocks
                .first()
                .lines
                .first { it !is HistoryLine.Combat }
        val text = lineText(log, line)
        var picked: HistoryLine? = null
        composed(AppLanguage.SPANISH, widthDp = 360, heightDp = 1400, content = {
            Column(Modifier.fillMaxSize()) {
                HistoryPanel(log.context, history, sides(history), picked, { picked = it }, {})
            }
        }) { scene ->
            assertNotNull(scene.node(text), "the newest turn is open").click()
            scene.settle()
            assertEquals(line, picked)
            assertNotNull(scene.node("Combates")).click()
            scene.settle()
            assertTrue(text !in scene.labels(), "only combats are left")
        }
    }

    /** The turns on screen and whether each is unfolded, as a screen reader says it. */
    private fun ImageComposeScene.foldStates(): Map<String, String> =
        nodes()
            .mapNotNull { node ->
                val state = node.config.getOrNull(SemanticsProperties.StateDescription) ?: return@mapNotNull null
                node.labels.firstOrNull()?.let { it to state }
            }.toMap()

    /** The text the panel writes for [line]. */
    private fun lineText(
        log: PlayLog,
        line: HistoryLine,
    ): String =
        composed(AppLanguage.SPANISH, content = { Text(historyLineText(log.context, line)) }) { it.labels() }.single()

    private companion object {
        const val LONG = 18
        const val SHORT = 4
    }
}

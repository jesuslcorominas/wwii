package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.combat.BattleKind
import com.jesuslcorominas.mesademando.core.combat.CombatRound
import com.jesuslcorominas.mesademando.core.combat.CombatWinner
import com.jesuslcorominas.mesademando.ui.click
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.cutTexts
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.layoutBounds
import com.jesuslcorominas.mesademando.ui.node
import com.jesuslcorominas.mesademando.ui.nodes
import com.jesuslcorominas.mesademando.ui.onScene
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.AppSettings
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The popup of the roll (#203): what it says while the dice roll and at the end, how it closes and how it fits. */
class DicePopupTest {
    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    private fun outcome(
        rounds: List<CombatRound>,
        enemies: List<CounterId> = emptyList(),
    ): CombatPanelModel.Outcome =
        CombatPanelModel.Outcome(
            BattleKind.SURFACE,
            emptyList(),
            emptyList(),
            rounds,
            CombatWinner.ATTACKER,
            emptyList(),
            emptyList(),
            enemies,
            emptyList(),
            emptyList(),
        )

    private fun round(
        attackers: List<Int>,
        defenders: List<Int>,
    ) = CombatRound(attackers, defenders, attackers, defenders)

    /** A scene of 1 px a dp, with [content] in the theme and in Spanish. */
    private fun <T> scene(
        width: Int,
        height: Int,
        content: @androidx.compose.runtime.Composable () -> Unit,
        body: suspend (ImageComposeScene) -> T,
    ): T {
        applyAppLocale("es")
        return onScene(width, height, Density(1f), content = { AppTheme { content() } }, body = body)
    }

    private fun ImageComposeScene.tap(
        x: Float,
        y: Float,
        at: Long,
    ) {
        sendPointerEvent(PointerEventType.Press, Offset(x, y))
        sendPointerEvent(PointerEventType.Release, Offset(x, y))
        render(at)
    }

    @Test
    fun itSaysWhatTheDiceDoAndShowsTheResultAtTheEnd() {
        val context = RealGames.atCombat(RealGames.CLASSIC).context
        val faces = context.ruleset.config.combat.system.faces
        // A tie and then the round that decides.
        val played = outcome(listOf(round(listOf(4, 3), listOf(4)), round(listOf(5, 3), listOf(2))))
        val total = DiceRoll.totalMillis(AnimationLevel.FULL, 2).toLong()
        val timeline = DiceRoll.Timeline(2)
        // Halfway through the pause between the two rounds.
        val pause = (total * (1f + DiceRoll.PAUSE / 2) / timeline.length).toLong()
        var skipped = 0
        scene(360, 640, content = {
            var stage by remember {
                mutableStateOf<CombatPanelModel.Stage>(
                    CombatPanelModel.Stage.Rolling(faces, played),
                )
            }
            DicePopup(context, stage, AnimationLevel.FULL, wide = false, onSkip = {
                skipped++
                stage = CombatPanelModel.Stage.Played(played)
            }, onClose = {})
        }) { scene ->
            scene.render(0)
            scene.render(MILLIS)
            assertTrue("Tirando los dados…" in scene.labels(), "${scene.labels()}")
            assertFalse("Cerrar" in scene.labels(), "the foot is heard before the end")
            assertFalse("VICTORIA" in scene.labels(), "the result is heard before the end")
            scene.render(pause * MILLIS)
            assertTrue("Empate: se repite" in scene.labels(), "${scene.labels()}")
            scene.render((total + 50) * MILLIS)
            scene.render((total + 100) * MILLIS)
            assertEquals(1, skipped)
            assertTrue("Combate" in scene.labels(), "${scene.labels()}")
            assertTrue("VICTORIA" in scene.labels(), "${scene.labels()}")
            assertNotNull(scene.node("Cerrar"))
        }
    }

    @Test
    fun aTapSkipsTheRollAndTheNextOneCloses() {
        val context = RealGames.atCombat(RealGames.CLASSIC).context
        val faces = context.ruleset.config.combat.system.faces
        val played = outcome(listOf(round(listOf(5, 3, 4), listOf(2, 4))))
        var skipped = 0
        var closed = 0
        scene(360, 640, content = {
            var stage by remember {
                mutableStateOf<CombatPanelModel.Stage?>(
                    CombatPanelModel.Stage.Rolling(faces, played),
                )
            }
            DicePopup(context, stage, AnimationLevel.FULL, wide = false, onSkip = {
                skipped++
                stage = CombatPanelModel.Stage.Played(played)
            }, onClose = { closed++ })
        }) { scene ->
            scene.render(0)
            scene.render(MILLIS)
            // On the veil, away from the card: anywhere does.
            scene.tap(10f, 10f, 2 * MILLIS)
            scene.render(3 * MILLIS)
            assertEquals(1 to 0, skipped to closed)
            scene.tap(180f, 320f, 4 * MILLIS)
            assertEquals(1 to 1, skipped to closed)
            scene.node("Cerrar")!!.click()
            assertEquals(1 to 2, skipped to closed)
        }
    }

    @Test
    fun withNoAnimationTheFirstFrameShowsTheDiceStillAndTheResult() {
        val context = RealGames.atCombat(RealGames.CLASSIC).context
        val faces = context.ruleset.config.combat.system.faces
        val played = outcome(listOf(round(listOf(5, 3, 4), listOf(2, 4))))
        scene(360, 640, content = {
            DicePopup(context, CombatPanelModel.Stage.Rolling(faces, played), AnimationLevel.NONE, false, {}, {})
        }) { scene ->
            scene.render(0)
            assertTrue("VICTORIA" in scene.labels(), "${scene.labels()}")
            assertNotNull(scene.node("Cerrar"))
        }
    }

    /**
     * As many dice as a side may throw in the advanced rules, with a long result, on a phone in portrait and in
     * landscape, in both languages and with the largest text: nothing cut and everything inside the screen, the
     * dice over the result.
     */
    @Test
    fun eightAgainstEightFitAPhoneBothWays() {
        val log = RealGames.atCombat(RealGames.ADVANCED)
        val context = log.context
        val enemies =
            log.state.counters.keys
                .take(LONG_LIST)
        val played = outcome(listOf(round(listOf(7, 2, 9, 0, 5, 3, 8, 1), listOf(4, 6, 1, 9, 2, 7, 3, 5))), enemies)
        val wrong = mutableListOf<String>()
        for ((width, height) in listOf(360 to 640, 640 to 360)) {
            for (language in listOf(AppLanguage.SPANISH, AppLanguage.ENGLISH)) {
                for (scale in listOf(AppSettings.DEFAULT_TEXT_SCALE, AppSettings.TEXT_SCALE_RANGE.last)) {
                    val look = "$width x $height ${language.code} $scale %"
                    composed(language, width, height, scale, content = {
                        DicePopup(
                            context,
                            CombatPanelModel.Stage.Played(played),
                            AnimationLevel.NONE,
                            width > height,
                            {},
                            {},
                        )
                    }) { scene ->
                        scene.cutTexts().forEach { wrong += "$look: cut «$it»" }
                        val screen =
                            androidx.compose.ui.geometry
                                .Rect(0f, 0f, width * 2f, height * 2f)
                        val dice =
                            scene.nodes().single {
                                it.labels.any { label ->
                                    label.startsWith("Atacantes:") ||
                                        label.startsWith("Attackers:")
                                }
                            }
                        val verdict =
                            scene.nodes().first { node ->
                                node.labels.any { it in setOf("VICTORIA", "VICTORY") }
                            }
                        val close =
                            scene.nodes().first {
                                it.labels.size == 1 &&
                                    it.labels[0] in setOf("Cerrar", "Close")
                            }
                        for (node in listOf(dice, verdict, close)) {
                            val bounds = node.boundsInRoot
                            if (!screen.contains(bounds.topLeft) ||
                                bounds.right > screen.right + 1 ||
                                bounds.bottom > screen.bottom + 1
                            ) {
                                wrong += "$look: ${node.labels} out of the screen at $bounds"
                            }
                        }
                        if (dice.layoutBounds.bottom > verdict.boundsInRoot.top + 1) {
                            wrong +=
                                "$look: the dice go under the result (${dice.layoutBounds}, ${verdict.boundsInRoot})"
                        }
                    }
                }
            }
        }
        assertEquals(emptyList(), wrong)
    }

    private companion object {
        const val MILLIS = 1_000_000L
        const val LONG_LIST = 3
    }
}

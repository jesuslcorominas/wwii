package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.combat.CombatRound
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.cutTexts
import com.jesuslcorominas.mesademando.ui.labels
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
import kotlin.test.assertTrue

/** The dice of a combat in the panel: what the screen reader says, how they fit a phone and when the roll ends. */
class DiceGroupsTest {
    private val classic = listOf(2, 3, 3, 4, 4, 5)
    private val advanced = (0..9).toList()

    private fun round(
        attackers: List<Int>,
        defenders: List<Int>,
    ) = CombatRound(attackers, defenders, attackers, defenders)

    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    @Test
    fun theScreenReaderHearsTheFacesOfBothSides() {
        val round = round(listOf(4, 3), listOf(2))
        val said =
            mapOf(
                AppLanguage.SPANISH to "Atacantes: 4, 3. Defensores: 2",
                AppLanguage.ENGLISH to "Attackers: 4, 3. Defenders: 2",
            )
        for ((language, sentence) in said) {
            val labels = composed(language, content = { DiceGroups(classic, round, 0, 1f) }) { it.labels() }
            assertEquals(listOf(sentence), labels, language.code)
        }
    }

    /** As many dice as a side may throw in the advanced rules, on the narrowest phone, with the largest text. */
    @Test
    fun manyDiceFitANarrowPhoneAndCutNoText() {
        val many = round(List(8) { it }, List(8) { 9 - it })
        for (language in listOf(AppLanguage.SPANISH, AppLanguage.ENGLISH)) {
            for (scale in listOf(AppSettings.DEFAULT_TEXT_SCALE, AppSettings.TEXT_SCALE_RANGE.last)) {
                composed(language, NARROW_DP, 600, scale, content = {
                    Column(Modifier.fillMaxWidth().padding(horizontal = PANEL_PADDING_DP.dp)) {
                        DiceGroups(advanced, many, 0, 1f)
                    }
                }) { scene ->
                    assertEquals(emptyList(), scene.cutTexts(), "${language.code} $scale %")
                    val dice = scene.nodes().single { it.labels.isNotEmpty() }
                    // Inside the panel, wrapped in rows of smaller dice rather than out of it.
                    assertTrue(
                        dice.boundsInRoot.right <= (NARROW_DP - PANEL_PADDING_DP) * 2 + 1,
                        "${dice.boundsInRoot}",
                    )
                    assertTrue(dice.boundsInRoot.height > (2 * DIE_MIN_DP) * 2, "the dice did not wrap")
                }
            }
        }
    }

    @Test
    fun theRollEndsAfterAllItsRoundsAndAtOnceWithNoAnimation() {
        for ((level, rounds) in listOf(AnimationLevel.FULL to 1, AnimationLevel.FULL to 3, AnimationLevel.FAST to 2)) {
            var stopped = 0
            val total = DiceRoll.totalMillis(level, rounds).toLong()
            onScene(400, 200, Density(1f), content = {
                AppTheme {
                    RollingDice(
                        level,
                        { stopped++ },
                        rounds,
                    ) { DiceGroups(advanced, round(listOf(7), listOf(2)), 0, it) }
                }
            }) { scene ->
                scene.render(0)
                scene.render(MILLIS)
                scene.render((total - 50) * MILLIS)
                assertEquals(0, stopped, "$level, $rounds rounds: stopped before $total ms")
                scene.render((total + 50) * MILLIS)
                scene.render((total + 100) * MILLIS)
                assertEquals(1, stopped, "$level, $rounds rounds: not stopped after $total ms")
            }
        }
        var stopped = 0
        onScene(400, 200, Density(1f), content = {
            AppTheme {
                RollingDice(
                    AnimationLevel.NONE,
                    { stopped++ },
                    3,
                ) { DiceGroups(advanced, round(listOf(7), listOf(2)), 0, it) }
            }
        }) { scene ->
            scene.render(0)
            scene.render(MILLIS)
            assertEquals(1, stopped)
        }
    }

    private companion object {
        const val NARROW_DP = 360
        const val PANEL_PADDING_DP = 16
        const val MILLIS = 1_000_000L
    }
}

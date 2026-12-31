package com.jesuslcorominas.mesademando.ui.settings

import androidx.compose.ui.unit.Density
import com.jesuslcorominas.mesademando.ui.click
import com.jesuslcorominas.mesademando.ui.cutTexts
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.node
import com.jesuslcorominas.mesademando.ui.onScene
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The pace of the turn of the others in Settings: whole in both languages and kept when chosen. */
class SettingsPaceTest {
    private class Labels(
        val language: AppLanguage,
        val section: String,
        val paces: List<String>,
        val hint: String,
    )

    private val spanish =
        Labels(AppLanguage.SPANISH, "TURNO DE LOS DEMÁS", listOf("Normal", "Lento", "Paso a paso"), "Cuánto se queda")
    private val english =
        Labels(AppLanguage.ENGLISH, "OTHERS' TURN", listOf("Normal", "Slow", "Step by step"), "How long each play")

    @Test
    fun theThreePacesShowWholeAndTheChosenOneIsKept() {
        for (labels in listOf(spanish, english)) {
            for (scale in listOf(100, 130)) {
                val look = "${labels.language} at $scale %"
                val settings = SettingsRepository(InMemoryKeyValueStore())
                settings.update { it.copy(language = labels.language, textScalePercent = scale) }
                applyAppLocale(labels.language.effectiveCode(""))
                onScene(WIDTH_DP * DENSITY, HEIGHT_DP * DENSITY, Density(DENSITY.toFloat()), content = {
                    SettingsHost(
                        settings,
                    ) { AppTheme { SettingsScreen(onBack = {}, onCredits = {}, privacyPolicyUrl = null) } }
                }) { scene ->
                    repeat(FRAMES) { scene.render(it * FRAME_NANOS).close() }
                    val shown = scene.labels()
                    assertTrue(labels.section in shown, "$look: ${labels.section} in $shown")
                    assertTrue(shown.any { it.startsWith(labels.hint) }, "$look: the hint")
                    val mine = labels.paces + labels.section
                    assertEquals(
                        emptyList(),
                        scene.cutTexts().filter { it in mine || it.startsWith(labels.hint) },
                        look,
                    )
                    for (pace in labels.paces.drop(1)) {
                        // The animations have no option of these names: the pace is the only one.
                        val node = assertNotNull(scene.node(pace), "$look: $pace")
                        assertTrue(
                            node.boundsInRoot.height >= AppSpacing.touchTarget.value * DENSITY - 1f,
                            "$look: $pace big enough",
                        )
                    }
                    assertNotNull(scene.node(labels.paces[2])).click()
                    repeat(FRAMES) { scene.render((FRAMES + it) * FRAME_NANOS).close() }
                    assertEquals(OtherTurnPace.STEP, settings.settings.value.otherTurnPace, look)
                }
            }
        }
    }

    private companion object {
        const val DENSITY = 2
        const val WIDTH_DP = 360
        const val HEIGHT_DP = 1800
        const val FRAMES = 3
        const val FRAME_NANOS = 16_000_000L
    }
}

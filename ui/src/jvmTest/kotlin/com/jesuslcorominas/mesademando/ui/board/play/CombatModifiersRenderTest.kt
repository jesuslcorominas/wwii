package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.rulebook.LocalOpenRule
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * A combat whose counters have modifiers (mountain, river or a combined attack) on the real board, with each
 * preset: the panel lists them under each counter and offers «See rule». The images are kept in
 * `build/reports/combat/`.
 */
class CombatModifiersRenderTest {
    private val data = RealData.board

    /** A legal declaration of [log] where some counter has a modifier, or null. */
    private fun withModifiers(log: PlayLog): CombatSelection.Declaring? {
        val interaction = CombatInteraction(setOf(log.state.activeSide))
        return CombatOptions
            .targets(log.context, log.state)
            .map { interaction.tap(log, CombatSelection.None, it, true).selection as CombatSelection.Declaring }
            .firstOrNull { selection ->
                selection.legal?.battle?.let { (it.attackers + it.defenders).any { f -> f.modifiers.isNotEmpty() } } ==
                    true
            }
    }

    @Test
    fun theModifiersOfACombatAreListedWithEachPreset() {
        var drawn = 0
        for (ruleset in listOf(RealGames.CLASSIC, RealGames.ADVANCED)) {
            val log = RealGames.atCombat(ruleset)
            val selection = withModifiers(log) ?: continue
            val view = CombatView.of(log.context, log.state, selection)
            ImageComposeScene(700, 1400, Density(2f)) {
                CompositionLocalProvider(LocalOpenRule provides {}) {
                    MaterialTheme(colorScheme = darkColorScheme()) {
                        CombatPanel(
                            log.context,
                            data.style,
                            view.panel,
                            AnimationLevel.NONE,
                            {},
                            {},
                            {},
                            {},
                            {},
                            Modifier.fillMaxSize(),
                        )
                    }
                }
            }.use { scene ->
                val png = scene.render().encodeToData(EncodedImageFormat.PNG)!!
                File("build/reports/combat/modifiers-$ruleset.png").apply { parentFile.mkdirs() }.writeBytes(png.bytes)
            }
            drawn++
        }
        assertTrue(drawn > 0, "No combat with modifiers on the real board")
    }
}

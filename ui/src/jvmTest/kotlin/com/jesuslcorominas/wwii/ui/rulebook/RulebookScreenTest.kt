package com.jesuslcorominas.wwii.ui.rulebook

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.jesuslcorominas.wwii.ui.TestData
import com.jesuslcorominas.wwii.ui.navigation.BackDispatcher
import com.jesuslcorominas.wwii.ui.navigation.LocalBackDispatcher
import com.jesuslcorominas.wwii.ui.newgame.GameLibrary
import com.jesuslcorominas.wwii.ui.theme.WwiiTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Every chapter of the rulebook draws with every preset of the data (a text whose values do not fit its
 * placeholders would fail here), and «back» goes from a chapter to the list before leaving.
 */
class RulebookScreenTest {
    private val campaign = GameLibrary.of(TestData.documents()).setups.first()
    private val outputDir = File("build/reports/screenshots").apply { mkdirs() }

    private fun chapters(presetIndex: Int): List<RuleChapter> =
        Rulebook.chapters(
            RulebookSource(
                campaign.presets[presetIndex].config,
                campaign.presets.map { it.config },
                campaign.map,
                campaign.catalog,
                campaign.setup,
            ),
        )

    @Test
    fun everyChapterDrawsWithEveryPreset() {
        campaign.presets.indices.forEach { index ->
            val chapters = chapters(index)
            for (chapter in ChapterId.entries) {
                ImageComposeScene(WIDTH, HEIGHT, Density(2f)) {
                    WwiiTheme { Rulebook(chapters, onBack = {}, opened = chapter) }
                }.use { scene ->
                    val image = scene.render()
                    if (chapter == ChapterId.COMBAT) {
                        val png = image.encodeToData(EncodedImageFormat.PNG) ?: error("Could not encode")
                        outputDir.resolve("rulebook-combat-${campaign.presets[index].id}.png").writeBytes(png.bytes)
                    }
                }
            }
        }
    }

    @Test
    fun backClosesTheChapterBeforeLeaving() {
        val dispatcher = BackDispatcher()
        var left = false
        ImageComposeScene(WIDTH, HEIGHT, Density(2f)) {
            CompositionLocalProvider(LocalBackDispatcher provides dispatcher) {
                WwiiTheme { Rulebook(chapters(0), onBack = { left = true }, opened = ChapterId.MOVEMENT) }
            }
        }.use { scene ->
            scene.render()
            assertTrue(dispatcher.intercepts, "an open chapter takes «back»")

            assertTrue(dispatcher.dispatch())
            scene.render()

            assertFalse(dispatcher.intercepts, "the list does not take it")
            assertFalse(left)
        }
    }

    private companion object {
        const val WIDTH = 780
        const val HEIGHT = 1688
    }
}

package com.jesuslcorominas.mesademando.ui.rulebook

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.navigation.BackDispatcher
import com.jesuslcorominas.mesademando.ui.navigation.BackInterceptor
import com.jesuslcorominas.mesademando.ui.navigation.LocalBackDispatcher
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_factors
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.WwiiTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The rulebook over the board: it takes «back» before the game (closing the open chapter, then itself) and
 * leaves the game's own «back» untouched once closed.
 */
class RulebookOverlayTest {
    private val library = GameLibrary.of(TestData.documents())
    private val session = NewGameModel.initial(library).start(seed = 5)
    private val presets =
        library.setups
            .first()
            .presets
            .map { it.config }
    private val outputDir = File("build/reports/screenshots").apply { mkdirs() }

    @Test
    fun backClosesTheChapterThenTheRulebookAndNeverReachesTheGame() {
        val dispatcher = BackDispatcher()
        var closed = 0
        var gameBack = 0
        ImageComposeScene(WIDTH, HEIGHT, Density(1.5f)) {
            CompositionLocalProvider(LocalBackDispatcher provides dispatcher) {
                WwiiTheme {
                    // The game's own «back», registered first as GameScreen does.
                    BackInterceptor { gameBack++ }
                    Box(Modifier.fillMaxSize().background(AppColors.background)) {
                        RulebookOverlay(session, ChapterId.COMBAT, onClose = { closed++ }, presets = presets)
                    }
                }
            }
        }.use { scene ->
            val image = scene.render()
            val png = image.encodeToData(EncodedImageFormat.PNG) ?: error("Could not encode")
            outputDir.resolve("game-rulebook-combat.png").writeBytes(png.bytes)

            assertTrue(dispatcher.dispatch())
            scene.render()
            assertEquals(0, closed, "the first «back» closes the chapter")

            assertTrue(dispatcher.dispatch())
            scene.render()

            assertEquals(1, closed)
            assertEquals(0, gameBack)
        }
    }

    @Test
    fun theRulebookOfAGameReadsItsOwnRules() {
        val config = session.context.ruleset.config
        val source =
            RulebookSource(config, presets, session.context.map, session.context.catalog, session.context.setup)

        val chapters = Rulebook.chapters(source)

        val numbers =
            chapters
                .flatMap { it.sections }
                .first { it.text == Res.string.rb_combat_factors }
                .args
                .map { (it as RuleArg.Number).value }
        assertEquals(
            config.combat.factors.values
                .toList(),
            numbers,
        )
    }

    private companion object {
        const val WIDTH = 1920
        const val HEIGHT = 1200
    }
}

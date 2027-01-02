package com.jesuslcorominas.mesademando.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.ui.components.NavigationRow
import com.jesuslcorominas.mesademando.ui.components.RowGroup
import com.jesuslcorominas.mesademando.ui.components.Segmented
import com.jesuslcorominas.mesademando.ui.components.VictoryGoalsText
import com.jesuslcorominas.mesademando.ui.navigation.LocalWindowWidthClass
import com.jesuslcorominas.mesademando.ui.navigation.WindowWidthClass
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.newgame.NewGameScreen
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.AppSettings
import com.jesuslcorominas.mesademando.ui.settings.SettingsScreen
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.settings.effectiveCode
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** No line ends in the middle of a word in the smallest phone, at any text size of Settings. */
class BrokenWordsTest {
    private class Labels(
        val language: AppLanguage,
        val side: String,
        val difficulties: List<String>,
    ) {
        /** The real data, named as the app shows them in this language. */
        val library = NAMED.inLanguage(language.effectiveCode(""))
    }

    private val languages =
        listOf(
            Labels(AppLanguage.SPANISH, "Aliados occidentales", listOf("Fácil", "Normal", "Difícil")),
            Labels(AppLanguage.ENGLISH, "Western Allies", listOf("Easy", "Normal", "Hard")),
        )
    private val scales = AppSettings.TEXT_SCALE_RANGE step AppSettings.TEXT_SCALE_STEP

    @AfterTest
    fun restoreLanguage() {
        applyAppLocale(AppLanguage.SPANISH.effectiveCode(""))
    }

    @Test
    fun settingsBreaksNoWord() {
        val broken =
            everyLook { labels, scale ->
                composed(labels.language, PHONE_DP, TALL_DP, scale, content = {
                    SettingsScreen({}, {}, "https://example.org")
                }) { it.brokenWords() }
            }

        assertEquals(emptyList(), broken)
    }

    @Test
    fun newGameBreaksNoWordWhoeverPlaysEachSide() {
        val broken = everyLook { labels, scale -> newGame(labels, scale, PHONE_DP, WindowWidthClass.COMPACT) }

        assertEquals(emptyList(), broken)
    }

    /** The narrowest window with two panels: the sides are also in the summary on the left. */
    @Test
    fun newGameInTwoPanelsBreaksNoWord() {
        val broken =
            everyLook { labels, scale ->
                newGame(labels, scale, TWO_PANELS_DP, WindowWidthClass.EXPANDED)
            }

        assertEquals(emptyList(), broken)
    }

    @Test
    fun noSetupNorRulesetBreaksAWord() {
        val broken =
            WIDTHS_DP.flatMap { width ->
                everyLook { labels, scale -> everySetup(labels, scale, width, WindowWidthClass.of(width.dp)) }
                    .map { "$width dp, $it" }
            }

        assertEquals(emptyList(), broken)
    }

    /** The name of the setup over its summary: as large as the design asks if it fits, and never like the text below. */
    @Test
    fun theHeadlineOnlyShrinksWhenAWordDoesNotFit() {
        everyLook { labels, scale ->
            listOf(TWO_PANELS_DP, WIDTHS_DP.last()).forEach { width ->
                composed(labels.language, width, TALL_DP, scale, content = {
                    CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.EXPANDED) {
                        NewGameScreen(labels.library, {}, {})
                    }
                }) { scene ->
                    labels.library.setups.forEach { setup ->
                        scene.press(setup.setup.name)
                        val size = scene.headlineSp(setup.setup.name)
                        val look = "${setup.setup.name}, $width dp, $scale %: $size sp"
                        assertTrue(size > BODY_SP && size <= HEADLINE_SP, look)
                        if (width == WIDTHS_DP.last()) assertEquals(HEADLINE_SP, size, look)
                    }
                }
            }
            emptyList()
        }
    }

    private fun ImageComposeScene.headlineSp(name: String): Float =
        nodes(merged = false)
            .filter { name in it.labels }
            .mapNotNull { it.layout() }
            .maxOf {
                it.layoutInput.style.fontSize.value
            }

    /** The same text in the objectives panel of a game, beside the board and below it. */
    @Test
    fun howToWinBreaksNoWordInTheObjectivesPanel() {
        val broken =
            NAMED.setups.flatMap { setup ->
                setup.presets.flatMap { preset ->
                    listOf(SIDE_PANEL_TEXT_DP, PHONE_DP - 2 * PANEL_PADDING_DP).flatMap { width ->
                        everyLook { labels, scale ->
                            val initial = NewGameModel.initial(labels.library)
                            val model = initial.selectSetup(setup.setup.id).selectPreset(preset.id)
                            composed(labels.language, width, TALL_DP, scale, content = {
                                VictoryGoalsText(model.victoryGoals(), model.setup.map, model.setup.catalog)
                            }) { it.brokenWords() }
                        }
                    }
                }
            }

        assertEquals(emptyList(), broken)
    }

    @Test
    fun aValueThatLeavesNoRoomForTheTitleGoesBelowIt() {
        rows({ RowGroup { NavigationRow(LONG_WORDS, {}, value = "Un valor bastante largo") } }) { scene ->
            val row = assertNotNull(scene.node(LONG_WORDS))
            val title = scene.text(LONG_WORDS)
            val value = scene.text("Un valor bastante largo")

            assertEquals(emptyList(), scene.brokenWords())
            assertTrue(value.layoutBounds.top >= title.layoutBounds.bottom)
            // Still one button, read in the same order and pressed anywhere in its width.
            assertEquals(listOf(LONG_WORDS, "Un valor bastante largo"), row.labels)
            assertNotNull(row.config.getOrNull(SemanticsActions.OnClick))
            assertEquals(PHONE_DP * 2f, row.layoutBounds.width)
            assertTrue(row.layoutBounds.bottom >= value.layoutBounds.bottom)
        }
    }

    @Test
    fun aValueThatFitsStaysBesideTheTitle() {
        rows({ RowGroup { NavigationRow("Título", {}, value = "Valor") } }) { scene ->
            assertEquals(
                scene
                    .text("Título")
                    .layoutBounds.center.y,
                scene
                    .text("Valor")
                    .layoutBounds.center.y,
                1f,
            )
        }
    }

    @Test
    fun theOptionsShareTheWidthEquallyWhileTheirWordsFit() {
        options("Uno", "Dos", "Tres") { cells ->
            assertTrue(cells.maxOf { it.layoutBounds.width } - cells.minOf { it.layoutBounds.width } <= 1f)
            assertEquals(1, cells.map { it.layoutBounds.top }.distinct().size)
        }
    }

    @Test
    fun anOptionWithALongWordTakesRoomFromTheOthers() {
        options("Uno", "Extraordinariamente", "Tres") { cells ->
            assertEquals(1, cells.map { it.layoutBounds.top }.distinct().size)
            assertTrue(cells[1].layoutBounds.width > cells[0].layoutBounds.width)
        }
    }

    @Test
    fun optionsThatDoNotFitSideBySideAreStackedInTheSameOrder() {
        options("Extraordinariamente", "Desproporcionadamente", "Tres") { cells ->
            cells.zipWithNext { above, below ->
                assertTrue(below.layoutBounds.top >= above.layoutBounds.bottom)
                assertEquals(above.layoutBounds.width, below.layoutBounds.width)
            }
            assertTrue(cells.all { it.layoutBounds.width > PHONE_DP * 2f * 0.9f })
        }
    }

    /** The cells of a selector with [labels], in reading order: each one can be pressed and breaks no word. */
    private fun options(
        vararg labels: String,
        check: (List<SemanticsNode>) -> Unit,
    ) {
        val pressed = mutableListOf<String>()
        rows({ Segmented(labels.map { it to it }, labels.first(), { pressed += it }) }) { scene ->
            val cells = scene.nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null }

            assertEquals(labels.toList(), cells.flatMap { it.labels })
            assertEquals(emptyList(), scene.brokenWords())
            cells.forEach { it.click() }
            assertEquals(labels.toList(), pressed)
            assertTrue(cells.all { it.layoutBounds.height >= CELL_DP * 2 }, "${cells.map { it.layoutBounds }}")
            check(cells)
        }
    }

    private fun rows(
        content: @Composable () -> Unit,
        read: (ImageComposeScene) -> Unit,
    ) = composed(AppLanguage.SPANISH, PHONE_DP, 600, AppSettings.TEXT_SCALE_RANGE.last, { Column { content() } }, read)

    /** What breaks in «Nueva partida» with every difficulty and with every player for a side. */
    private fun newGame(
        labels: Labels,
        scale: Int,
        widthDp: Int,
        widthClass: WindowWidthClass,
    ): List<String> =
        composed(labels.language, widthDp, TALL_DP, scale, content = {
            CompositionLocalProvider(
                LocalWindowWidthClass provides widthClass,
            ) { NewGameScreen(labels.library, {}, {}) }
        }) { scene ->
            val steps = labels.difficulties + List(SEATS) { labels.side }
            scene.brokenWords() +
                steps.flatMap { label ->
                    scene.press(label)
                    scene.brokenWords()
                }
        }

    /** What breaks in «Nueva partida» with every campaign and scenario, and each of its rulesets. */
    private fun everySetup(
        labels: Labels,
        scale: Int,
        widthDp: Int,
        widthClass: WindowWidthClass,
    ): List<String> =
        composed(labels.language, widthDp, TALL_DP, scale, content = {
            CompositionLocalProvider(
                LocalWindowWidthClass provides widthClass,
            ) { NewGameScreen(labels.library, {}, {}) }
        }) { scene ->
            labels.library.setups.flatMap { setup ->
                scene.press(setup.setup.name)
                setup.presets.flatMap { preset ->
                    scene.press(preset.name)
                    scene.brokenWords()
                }
            }
        }

    /** Presses the button of [label], which can also be a plain text elsewhere on screen. */
    private fun ImageComposeScene.press(label: String) {
        nodes()
            .first { label in it.labels && it.config.getOrNull(SemanticsActions.OnClick) != null }
            .click()
        settle()
    }

    private fun everyLook(broken: (Labels, Int) -> List<String>): List<String> =
        languages.flatMap { labels ->
            scales.flatMap { scale -> broken(labels, scale).distinct().map { "${labels.language.code} $scale %: $it" } }
        }

    private fun ImageComposeScene.text(text: String): SemanticsNode =
        nodes(merged = false).first { text in it.labels && it.layout() != null }

    private companion object {
        val NAMED = TestData.library()
        const val PHONE_DP = 360
        const val TWO_PANELS_DP = 840

        /** A phone and the windows around each change of layout, up to a tablet. */
        val WIDTHS_DP = listOf(PHONE_DP, 599, 600, 839, TWO_PANELS_DP, 880, 1280)

        /** `headline-lg` and `body-lg` of the design. */
        const val HEADLINE_SP = 42f
        const val BODY_SP = 16f

        /** The panel beside the board is this wide, less its padding. */
        const val PANEL_PADDING_DP = 16
        const val SIDE_PANEL_TEXT_DP = 300 - 2 * PANEL_PADDING_DP
        const val TALL_DP = 3000
        const val CELL_DP = 44
        const val SEATS = 4
        const val LONG_WORDS = "Extraordinariamente largo"
    }
}

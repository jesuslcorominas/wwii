package com.jesuslcorominas.mesademando.ui.rulebook

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.navigation.BackDispatcher
import com.jesuslcorominas.mesademando.ui.navigation.LocalBackDispatcher
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.onScene
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.AppSettings
import com.jesuslcorominas.mesademando.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.mesademando.ui.settings.SettingsHost
import com.jesuslcorominas.mesademando.ui.settings.SettingsRepository
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.settings.effectiveCode
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import com.jesuslcorominas.mesademando.ui.tutorial.Tutorial
import com.jesuslcorominas.mesademando.ui.tutorial.TutorialDefinition
import com.jesuslcorominas.mesademando.ui.tutorial.TutorialFiles
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Every chapter of the rulebook draws with every preset of the data (a text whose values do not fit its
 * placeholders would fail here), and «back» goes from a chapter to the list before leaving.
 */
class RulebookScreenTest {
    private val campaign = GameLibrary.of(TestData.documents()).setups.first()
    private val outputDir = File("build/reports/screenshots").apply { mkdirs() }
    private val tutorial =
        TutorialDefinition.decode(TutorialFiles.real()).resolve(GameLibrary.of(TestData.documents()))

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
                onScene(WIDTH, HEIGHT, Density(2f), content = {
                    AppTheme { Rulebook(chapters, onBack = {}, opened = chapter) }
                }) { scene ->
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
        onScene(WIDTH, HEIGHT, Density(2f), content = {
            CompositionLocalProvider(LocalBackDispatcher provides dispatcher) {
                AppTheme { Rulebook(chapters(0), onBack = { left = true }, opened = ChapterId.MOVEMENT) }
            }
        }) { scene ->
            scene.render()
            assertTrue(dispatcher.intercepts, "an open chapter takes «back»")

            assertTrue(dispatcher.dispatch())
            scene.render()

            assertFalse(dispatcher.intercepts, "the list does not take it")
            assertFalse(left)
        }
    }

    @Test
    fun theCardNamesTheScenarioAndTellsHowFarTheTutorialWent() {
        val name = tutorial.setup.setup.name
        val cases =
            listOf(
                AppSettings() to "9 pasos",
                AppSettings(tutorialFurthestStep = 4) to "Paso 4 de 9",
                AppSettings(tutorialFurthestStep = 9, tutorialCompleted = true) to "Completado",
            )
        cases.forEach { (saved, progress) ->
            screen(tutorial, saved) { scene, _ ->
                val texts = texts(scene)
                assertTrue("Tutorial guiado · $name" in texts, "$texts")
                assertTrue(progress in texts, "$progress not in $texts")
                assertTrue("Reglamento y tutorial" in texts)
            }
        }
    }

    @Test
    fun pressingTheCardStartsTheTutorial() {
        screen(tutorial) { scene, started ->
            click(scene, "Tutorial guiado · ${tutorial.setup.setup.name}")

            assertEquals(listOf(tutorial), started)
        }
    }

    @Test
    fun onlyATutorialLeftHalfWayOffersToStartAgain() {
        val cases =
            listOf(
                AppSettings() to false,
                AppSettings(tutorialFurthestStep = 1) to false,
                AppSettings(tutorialFurthestStep = 4) to true,
                AppSettings(tutorialFurthestStep = 9, tutorialCompleted = true) to false,
            )
        cases.forEach { (saved, offered) ->
            screen(tutorial, saved) { scene, _ ->
                assertEquals(offered, RESTART in texts(scene), "$saved")
            }
        }
    }

    @Test
    fun startingAgainRestartsTheTutorialAndNotWhereItWasLeft() {
        val restarted = mutableListOf<Tutorial>()
        screen(tutorial, AppSettings(tutorialFurthestStep = 4), onRestart = { restarted += it }) { scene, started ->
            // The deepest control with the text: the button, not the card around it.
            val button =
                nodes(scene).last { it.config.getOrNull(SemanticsActions.OnClick) != null && RESTART in texts(it) }
            assertTrue(button.boundsInRoot.height >= MIN_TOUCH_DP * DENSITY - 1, "the button is ${button.boundsInRoot}")

            button.config[SemanticsActions.OnClick].action!!.invoke()

            assertEquals(listOf(tutorial), restarted)
            assertTrue(started.isEmpty())
        }
    }

    @Test
    fun withoutATutorialThereIsNoCardAndTheChaptersStillOpen() {
        val dispatcher = BackDispatcher()
        screen(null, dispatcher = dispatcher) { scene, _ ->
            assertFalse("APRENDER JUGANDO" in texts(scene))
            assertTrue("Reglamento y tutorial" in texts(scene))

            click(scene, "Combate")
            scene.render()

            assertTrue(dispatcher.intercepts, "the chapter is open")
        }
    }

    private fun screen(
        tutorial: Tutorial?,
        saved: AppSettings = AppSettings(),
        dispatcher: BackDispatcher = BackDispatcher(),
        onRestart: (Tutorial) -> Unit = {},
        check: (ImageComposeScene, started: List<Tutorial>) -> Unit,
    ) {
        val settings = SettingsRepository(InMemoryKeyValueStore())
        settings.update { saved.copy(language = AppLanguage.SPANISH) }
        applyAppLocale(AppLanguage.SPANISH.effectiveCode(""))
        val started = mutableListOf<Tutorial>()
        onScene(WIDTH, HEIGHT, Density(DENSITY), content = {
            CompositionLocalProvider(LocalBackDispatcher provides dispatcher) {
                SettingsHost(settings) {
                    AppTheme {
                        RulebookScreen(
                            campaign,
                            onBack = {},
                            tutorial,
                            onStartTutorial = { started += it },
                            onRestartTutorial = onRestart,
                        )
                    }
                }
            }
        }) { scene ->
            scene.render()
            check(scene, started)
        }
    }

    private fun nodes(scene: ImageComposeScene): List<SemanticsNode> {
        fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }
        return scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.all() }
    }

    private fun texts(node: SemanticsNode): List<String> =
        node.config
            .getOrNull(SemanticsProperties.Text)
            .orEmpty()
            .map { it.text } + node.children.flatMap { texts(it) }

    private fun texts(scene: ImageComposeScene): List<String> =
        scene.semanticsOwners.flatMap { texts(it.unmergedRootSemanticsNode) }

    /** Clicks the control that shows [text]. */
    private fun click(
        scene: ImageComposeScene,
        text: String,
    ) {
        val control =
            nodes(scene).first { it.config.getOrNull(SemanticsActions.OnClick) != null && text in texts(it) }
        control.config[SemanticsActions.OnClick].action!!.invoke()
    }

    private companion object {
        const val WIDTH = 780
        const val HEIGHT = 1688
        const val DENSITY = 2f

        // The touch target of the design tokens.
        const val MIN_TOUCH_DP = 44
        const val RESTART = "Empezar desde el principio"
    }
}

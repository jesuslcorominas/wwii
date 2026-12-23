package com.jesuslcorominas.mesademando.ui.tutorial

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.click
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.node
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.tut_collapse
import com.jesuslcorominas.mesademando.ui.resources.tut_expand
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.mesademando.ui.settings.SettingsHost
import com.jesuslcorominas.mesademando.ui.settings.SettingsRepository
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.settings.effectiveCode
import com.jesuslcorominas.mesademando.ui.theme.WwiiTheme
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Folding the card of the step over the map. */
class TutorialCardTest {
    private val tutorial by lazy {
        TutorialDefinition.decode(TutorialFiles.real()).resolve(GameLibrary.of(TestData.documents()))
    }

    @Test
    fun aFoldedCardOpensAgainOnTheNextStep() {
        val settings = SettingsRepository(InMemoryKeyValueStore())
        settings.update { it.copy(language = AppLanguage.SPANISH) }
        applyAppLocale(AppLanguage.SPANISH.effectiveCode(""))
        val (collapse, expand) =
            runBlocking { getString(Res.string.tut_collapse) to getString(Res.string.tut_expand) }
        var run by mutableStateOf(TutorialRun(tutorial.session().yourSides))
        ImageComposeScene(WIDTH, HEIGHT, Density(1f)) {
            SettingsHost(settings) {
                WwiiTheme {
                    Box(Modifier.fillMaxSize()) {
                        TutorialCard(run, "Escenario", tutorial.side, 3, onNext = { run = run.next() }, onExit = {})
                    }
                }
            }
        }.use { scene ->
            scene.render(0)
            assertEquals("Desplegada", scene.node(collapse)!!.config.getOrNull(SemanticsProperties.StateDescription))
            scene.node(collapse)!!.click()
            scene.render(FRAME)
            assertNotNull(scene.node(expand), "the card is folded")
            assertEquals("Plegada", scene.node(expand)!!.config.getOrNull(SemanticsProperties.StateDescription))
            assertNull(scene.node(collapse))

            run = run.next()
            scene.render(2 * FRAME)

            assertNotNull(scene.node(collapse), "the card of the next step is open")
            assertNull(scene.node(expand))
        }
    }

    private companion object {
        const val WIDTH = 400
        const val HEIGHT = 700
        const val FRAME = 100_000_000L
    }
}

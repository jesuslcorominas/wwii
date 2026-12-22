package com.jesuslcorominas.mesademando.ui.tutorial

import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** The real `tutorial.json` of the repo, for the tests. */
object TutorialFiles {
    fun real(): String =
        File(System.getProperty("wwii.dataDir") ?: error("wwii.dataDir is not set"))
            .resolve("tutorial/tutorial.json")
            .readText()
}

/** `data/tutorial/tutorial.json` matches the rest of the data. */
class TutorialDataTest {
    @Test
    fun theRealDefinitionFitsTheData() {
        val library = GameLibrary.of(TestData.documents())
        val definition = TutorialDefinition.decode(TutorialFiles.real())

        val tutorial = definition.resolve(library)

        assertEquals(definition.setup, tutorial.setup.setup.id)
        assertContains(tutorial.setup.sides, tutorial.side)
        assertContains(tutorial.setup.presets, tutorial.preset)
    }
}

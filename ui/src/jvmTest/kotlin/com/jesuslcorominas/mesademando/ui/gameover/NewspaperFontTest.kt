package com.jesuslcorominas.mesademando.ui.gameover

import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import java.awt.Font
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The font of the headlines only has some letters (`tools/fonts/`): these are the texts it has to write. */
class NewspaperFontTest {
    private val resources =
        File(System.getProperty("wwii.uiResourcesDir") ?: error("wwii.uiResourcesDir is not set"))
    private val file = resources.resolve("font/newspaper_headline.ttf")
    private val font = Font.createFont(Font.TRUETYPE_FONT, file)
    private val library = GameLibrary.of(TestData.documents())

    /** The name of the newspaper and the general headlines, in both languages. */
    private fun interfaceTexts(): List<String> =
        listOf("values", "values-en").flatMap { folder ->
            Regex("<string name=\"(?:newspaper_name|ending_\\w+_headline)\">(.*?)</string>")
                .findAll(resources.resolve("$folder/strings.xml").readText())
                .map { it.groupValues[1] }
                .toList()
                .also { assertTrue(it.size > 1, "No texts in $folder") }
        }

    private fun headlines(): List<String> =
        TestData
            .endings(library)
            .values
            .flatMap { endings -> endings.cases.flatMap { listOf(it.won, it.lost) } + listOfNotNull(endings.draw) }
            .flatMap { texts -> texts.values.map { it.headline } }

    /** A headline can name any city, so those of the maps count too. */
    private fun cities(): List<String> =
        library.setups.flatMap { setup ->
            setup.map.hexes.mapNotNull { it.city?.name }
        }

    @Test
    fun itHasEveryLetterItWrites() {
        for (text in (interfaceTexts() + headlines() + cities()).distinct()) {
            val missing = text.filterNot(font::canDisplay)
            assertEquals("", missing, "The font of the headlines cannot write «$text»; see tools/fonts/README.md")
        }
        // What a new headline is likely to bring.
        assertEquals("", "¿¡ÁÉÍÓÚÜÑáéíóúüñșțłőž«»“”‘’–—…?!".filterNot(font::canDisplay))
        // And it does tell when a letter is missing.
        assertFalse(font.canDisplay('Ж'))
    }

    /** The license of the original keeps its name for itself. */
    @Test
    fun itDoesNotCarryTheReservedName() {
        for (name in listOf(font.family, font.name, font.psName, font.fontName, file.name)) {
            assertFalse("playfair" in name.lowercase(), name)
        }
        assertTrue("Reserved Font Name" in resources.resolve("files/licenses/newspaper-headline-OFL.txt").readText())
    }
}

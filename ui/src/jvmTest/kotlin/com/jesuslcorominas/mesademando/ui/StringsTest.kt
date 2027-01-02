package com.jesuslcorominas.mesademando.ui

import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every text of the interface exists in Spanish (default) and English, with the same placeholders, in each of
 * the resource files.
 */
class StringsTest {
    private val resourcesDir =
        File(System.getProperty("wwii.uiResourcesDir") ?: error("wwii.uiResourcesDir is not set"))

    private val files = listOf("strings.xml", "rulebook.xml", "tutorial.xml")

    /** Name → texts (one for a string, one per quantity for plurals) of every resource file of [folder]. */
    private fun texts(folder: String): Map<String, List<String>> =
        files.fold(emptyMap()) { all, file ->
            all +
                texts(folder, file)
        }

    private fun texts(
        folder: String,
        file: String,
    ): Map<String, List<String>> {
        val document =
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(
                resourcesDir.resolve("$folder/$file"),
            )
        val root = document.documentElement
        val result = mutableMapOf<String, List<String>>()
        val children = root.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            val name = node.getAttribute("name")
            result[name] =
                when (node.tagName) {
                    "plurals" -> {
                        val items = node.getElementsByTagName("item")
                        (0 until items.length).map { items.item(it).textContent }
                    }
                    else -> listOf(node.textContent)
                }
        }
        return result
    }

    private val placeholder = Regex("%\\d+\\$[ds]")

    @Test
    fun bothLanguagesHaveTheSameKeys() {
        val spanish = texts("values")
        val english = texts("values-en")
        assertTrue(spanish.isNotEmpty())
        assertEquals(spanish.keys, english.keys)
    }

    @Test
    fun bothLanguagesHaveTheSamePlaceholders() {
        val spanish = texts("values")
        val english = texts("values-en")
        spanish.forEach { (name, texts) ->
            val expected = texts.flatMap { placeholder.findAll(it).map { m -> m.value } }.toSet()
            val actual = english.getValue(name).flatMap { placeholder.findAll(it).map { m -> m.value } }.toSet()
            assertEquals(expected, actual, "Placeholders of $name")
        }
    }
}

package com.jesuslcorominas.mesademando.ui.theme

import androidx.compose.ui.graphics.toArgb
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The theme mirrors `docs/diseno/tokens/tokens.json`: every value it uses must match the file. */
class ThemeTokensTest {
    private val tokens: JsonObject by lazy {
        val path = System.getProperty("wwii.tokensFile") ?: error("wwii.tokensFile is not set")
        Json.parseToJsonElement(File(path).readText()).jsonObject
    }

    private fun group(name: String) = tokens.getValue(name).jsonObject

    private fun JsonObject.obj(name: String) = getValue(name).jsonObject

    /** The Compose unit kept in the extension: `"10dp"` or, for typography, an object. */
    private fun JsonObject.composeExtension() = obj("\$extensions").getValue("com.wwii.compose")

    private fun dpOf(token: JsonObject): Float {
        val text = (token.composeExtension() as JsonPrimitive).content
        assertTrue(text.endsWith("dp"), "Expected a dp value, got $text")
        return text.removeSuffix("dp").toFloat()
    }

    @Test
    fun colorsMatchTokens() {
        val colors = group("colors")
        val paper =
            mapOf(
                "newspaper-paper" to PaperColors.paper,
                "newspaper-ink" to PaperColors.ink,
                "newspaper-faded-ink" to PaperColors.fadedInk,
            )
        (AppColors.tokens + paper).forEach { (name, color) ->
            val hex =
                colors
                    .obj(name)
                    .obj("\$value")
                    .getValue("hex")
                    .jsonPrimitive.content
            val expected = ("FF" + hex.removePrefix("#")).toLong(16).toInt()
            assertEquals(expected, color.toArgb(), "Color $name")
        }
    }

    @Test
    fun radiiAndSpacingMatchTokens() {
        AppRadii.tokens.forEach { (name, value) ->
            assertEquals(dpOf(group("rounded").obj(name)), value.value, "Radius $name")
        }
        AppSpacing.tokens.forEach { (name, value) ->
            assertEquals(dpOf(group("spacing").obj(name)), value.value, "Spacing $name")
        }
    }

    @Test
    fun componentSizesMatchTokens() {
        AppComponentSizes.tokens.forEach { (key, value) ->
            val (component, property) = key.split('.')
            val token = group("components").obj(component).obj(property)
            assertEquals(dpOf(token), value.value, "Component $key")
        }
    }

    @Test
    fun typographyMatchesTokens() {
        val typography = group("typography")
        AppType.tokens.forEach { (name, style) ->
            val token = typography.obj(name)
            val value = token.obj("\$value")
            val extension = token.composeExtension().jsonObject
            assertEquals(value.getValue("fontFamily").jsonPrimitive.content, style.font.tokenName, "Family of $name")
            assertEquals(
                extension.getValue("fontSize").jsonPrimitive.content,
                "${style.sizeSp.toCompactString()}sp",
                "Size of $name",
            )
            assertEquals(value.getValue("fontWeight").jsonPrimitive.int, style.weight, "Weight of $name")
            assertEquals(
                value.getValue("lineHeight").jsonPrimitive.double,
                style.lineHeight.toDouble(),
                1e-6,
                "Line height of $name",
            )
            val letterSpacing =
                extension["letterSpacing"]
                    ?.jsonPrimitive
                    ?.content
                    ?.removeSuffix("em")
                    ?.toFloat() ?: 0f
            assertEquals(letterSpacing, style.letterSpacingEm, "Letter spacing of $name")
            val uppercase = extension["textTransform"]?.jsonPrimitive?.content == "uppercase"
            assertEquals(uppercase, style.uppercase, "Text transform of $name")
        }
    }

    private fun Float.toCompactString(): String = if (this % 1f == 0f) toInt().toString() else toString()
}

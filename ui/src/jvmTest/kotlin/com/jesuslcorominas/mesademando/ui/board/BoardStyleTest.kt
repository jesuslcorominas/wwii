package com.jesuslcorominas.mesademando.ui.board

import androidx.compose.ui.graphics.Color
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class BoardStyleTest {
    private val style = RealData.board.style
    private val tokensJson = Json.parseToJsonElement(RealData.read(BoardResources.TOKENS)).jsonObject

    private fun tokenHex(name: String): Color =
        parseHex(
            tokensJson
                .getValue("colors")
                .jsonObject
                .getValue(name)
                .jsonObject
                .getValue("\$value")
                .jsonObject
                .getValue("hex")
                .jsonPrimitive.content,
        )

    @Test
    fun everySideAndCounterTypeOfCoreHasAStyle() {
        for (side in Side.entries) style.side(side)
        for (type in CounterType.entries) style.silhouette(type)
        assertTrue(style.silhouettes.values.all { it.name in Silhouette.NAMES })
    }

    @Test
    fun sideColoursAreTheTokensOfTheStyleFile() {
        val file =
            Json
                .parseToJsonElement(RealData.read(BoardResources.STYLE))
                .jsonObject
                .getValue("sides")
                .jsonObject
        for ((key, element) in file) {
            val entry = element.jsonObject
            val side = style.sides.getValue(key)
            assertEquals(tokenHex(entry.getValue("body").jsonPrimitive.content), side.body, "$key body")
            assertEquals(tokenHex(entry.getValue("border").jsonPrimitive.content), side.border, "$key border")
            assertEquals(tokenHex(entry.getValue("ink").jsonPrimitive.content), side.ink, "$key ink")
            val tint = entry.getValue("tint").jsonPrimitive.content
            val tintColour = if (tint.startsWith("#")) parseHex(tint) else tokenHex(tint)
            assertEquals(
                tintColour.copy(
                    alpha =
                        entry
                            .getValue("tintOpacity")
                            .jsonPrimitive.content
                            .toFloat(),
                ),
                side.tint,
                "$key tint",
            )
        }
    }

    @Test
    fun mapColoursAndMeasuresComeFromTheTokens() {
        assertEquals(tokenHex("map-sea"), style.lake)
        assertEquals(tokenHex("map-land"), style.paper)
        assertEquals(tokenHex("map-ink"), style.ink)
        assertEquals(tokenHex("map-mountain"), style.mountain)
        assertEquals(tokenHex("map-objective"), style.objective)
        assertEquals(tokenHex("map-offplay"), style.offPlayBackground)
        assertEquals(tokenHex("map-offplay-hatch"), style.offPlayHatch)
        assertEquals(tokenHex("map-out-of-scenario").copy(alpha = 0.72f), style.scenarioOutside)
        assertEquals(tokenHex("primary"), style.scenarioBoundary.color)
        assertEquals(3f, style.scenarioBoundary.width)
        assertEquals(tokenHex("map-coast"), style.coast.color)
        assertEquals(tokenHex("map-river"), style.river.color)
        assertEquals(tokenHex("primary"), style.selectionRing)
        assertEquals(tokenHex("primary").copy(alpha = 0.28f), style.reach.fill)
        assertEquals(tokenHex("map-objective"), style.reach.border)
        assertEquals(tokenHex("map-ink").copy(alpha = 0.10f), style.zoc.fill)
        assertEquals(listOf(4f, 3f), style.zoc.dash)
        assertEquals(3f, style.selected.borderWidth)
        assertEquals(64f, style.counterGrid)
        assertEquals(3f, style.counterBorder)
        assertEquals(11.5f, style.counterCode)
        assertEquals(48f, style.hexPlay)
        assertEquals(14f, style.labelCapital.sizeSp)
        assertTrue(style.labelCapital.uppercase)
        assertEquals(12f, style.labelCity.sizeSp)
    }

    @Test
    fun aStyleThatNamesAMissingTokenIsRejected() {
        val broken = RealData.read(BoardResources.STYLE).replace("\"side-axis\"", "\"side-nowhere\"")
        assertFailsWith<IllegalArgumentException> { BoardStyle.parse(broken, RealData.tokens) }
    }
}

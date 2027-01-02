package com.jesuslcorominas.mesademando.ui.board

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The design tokens of `docs/diseno/tokens/tokens.json` (DTCG), read as they are: the board takes its
 * colours and measures from here, never from literals in the code.
 */
class DesignTokens(
    private val root: JsonObject,
) {
    /** The colour `colors.<name>`. */
    fun color(name: String): Color = colorValue(resolve(group("colors")[name] ?: missing("colors.$name")))

    /** A plain number such as `rounded.counter-axis` or `components.counter.size`. */
    fun number(path: String): Float = value(path).jsonPrimitive.float

    /** A dimension such as `spacing.hex-play`, in its unit of reference (dp or sp). */
    fun dimension(path: String): Float =
        value(path)
            .jsonObject
            .getValue("value")
            .jsonPrimitive.float

    /** The colour of a component property, following its alias: `components.map-hex-reach.fillColor`. */
    fun componentColor(path: String): Color = colorValue(resolve(node(path)))

    /** A dash array in dp, such as `components.map-hex-zoc.borderDash`. */
    fun dashArray(path: String): List<Float> =
        value(path).jsonObject.getValue("dashArray").jsonArray.map {
            it.jsonObject
                .getValue("value")
                .jsonPrimitive.float
        }

    fun has(path: String): Boolean = runCatching { node(path) }.isSuccess

    /** Size (sp), weight and case of a typography token. */
    fun text(name: String): TextToken {
        val token = group("typography")[name]?.jsonObject ?: missing("typography.$name")
        val value = token.getValue("\$value").jsonObject
        val extension = token["\$extensions"]?.jsonObject?.get(COMPOSE_EXTENSION)?.jsonObject
        return TextToken(
            sizeSp =
                value
                    .getValue("fontSize")
                    .jsonObject
                    .getValue("value")
                    .jsonPrimitive.float,
            weight = FontWeight(value.getValue("fontWeight").jsonPrimitive.int),
            uppercase = extension?.get("textTransform")?.jsonPrimitive?.contentOrNull == "uppercase",
        )
    }

    private fun group(name: String): JsonObject = root[name]?.jsonObject ?: missing(name)

    private fun node(path: String): JsonElement =
        path.split('.').fold(root as JsonElement) { element, key ->
            element.jsonObject[key] ?: missing(path)
        }

    private fun value(path: String): JsonElement = node(path).jsonObject["\$value"] ?: missing("$path.\$value")

    /** Follows `{group.name}` aliases down to the token that holds the value. */
    private fun resolve(token: JsonElement): JsonObject {
        var current = token.jsonObject
        repeat(MAX_ALIAS_DEPTH) {
            val v = current["\$value"] ?: missing("\$value")
            val alias = (v as? JsonPrimitive)?.contentOrNull
            if (alias == null || !alias.startsWith("{")) return current
            current = node(alias.removePrefix("{").removeSuffix("}")).jsonObject
        }
        error("Alias chain too long")
    }

    private fun colorValue(token: JsonObject): Color {
        val value = token.getValue("\$value").jsonObject
        val alpha = value["alpha"]?.jsonPrimitive?.float ?: 1f
        return parseHex(value.getValue("hex").jsonPrimitive.content).copy(alpha = alpha)
    }

    private fun missing(path: String): Nothing = throw IllegalArgumentException("Design token $path is missing")

    companion object {
        private const val COMPOSE_EXTENSION = "com.wwii.compose"
        private const val MAX_ALIAS_DEPTH = 8

        fun parse(text: String): DesignTokens = DesignTokens(Json.parseToJsonElement(text).jsonObject)
    }
}

/** Size in sp, weight and case of a text style from the tokens. */
data class TextToken(
    val sizeSp: Float,
    val weight: FontWeight,
    val uppercase: Boolean,
)

/** `#rrggbb` or `#rrggbbaa` to a colour. */
fun parseHex(hex: String): Color {
    val digits = hex.removePrefix("#")
    require(digits.length == 6 || digits.length == 8) { "Bad colour $hex" }
    val rgb = digits.substring(0, 6).toLong(16)
    val alpha = if (digits.length == 8) digits.substring(6, 8).toInt(16) else 0xFF
    return Color(
        red = ((rgb shr 16) and 0xFF).toInt(),
        green = ((rgb shr 8) and 0xFF).toInt(),
        blue = (rgb and 0xFF).toInt(),
        alpha = alpha,
    )
}

/** How a counter body is shaped. Radii on the 64-unit design grid of a counter. */
enum class CounterShape {
    ROUNDED,
    CHAMFERED,
    DASHED_INNER,
}

/** Look of one side: counter body, border, ink and shape, and the tint of the hexes it controls. */
data class SideStyle(
    val body: Color,
    val border: Color,
    val ink: Color,
    val tint: Color,
    val shape: CounterShape,
    /** Corner radius or chamfer, in units of the 64-unit counter grid. */
    val radius: Float,
)

/** A stroke in dp. */
data class StrokeStyle(
    val color: Color,
    val width: Float,
    val dash: List<Float> = emptyList(),
)

/** Fill and border of a hex highlight (`components.map-hex-*`). */
data class HexHighlightStyle(
    val fill: Color,
    val border: Color,
    val borderWidth: Float,
    val dash: List<Float>,
)

/**
 * Everything the board needs to look as designed, resolved from the tokens and from
 * `files/board/board-style.json`. Sides and counter types are looked up by their id in the game's
 * JSON files (`axis`, `land`…), so nothing here branches on them.
 */
class BoardStyle(
    val sides: Map<String, SideStyle>,
    val silhouettes: Map<String, Silhouette>,
    val seaGrid: StrokeStyle,
    val landGrid: StrokeStyle,
    val coast: StrokeStyle,
    val river: StrokeStyle,
    val riverWide: StrokeStyle,
    val nationBorder: StrokeStyle,
    val front: StrokeStyle,
    val labelHalo: StrokeStyle,
    /** Arrow of a planned move (DESIGN, «flechas de orden»). */
    val route: StrokeStyle,
    val lake: Color,
    val offPlayBackground: Color,
    val offPlayHatch: Color,
    val offPlaySpacing: Float,
    val offPlayWidth: Float,
    /** Veil over the map outside the playable area of a scenario (DESIGN, «Escenarios»). */
    val scenarioOutside: Color,
    /** Line along the limit of the playable area of a scenario. */
    val scenarioBoundary: StrokeStyle,
    val attackTintOpacity: Float,
    val ink: Color,
    val mountain: Color,
    val mountainSize: Pair<Float, Float>,
    val mountainStroke: Float,
    val straitDiameter: Float,
    val straitBackground: Color,
    val straitArrow: Color,
    val nationalCapitalSize: Float,
    val territoryCapitalSize: Float,
    val citySize: Float,
    val paper: Color,
    val objective: Color,
    val objectiveRingRadius: Float,
    val objectiveRingWidth: Float,
    val reach: HexHighlightStyle,
    val zoc: HexHighlightStyle,
    val selected: HexHighlightStyle,
    val deploy: HexHighlightStyle,
    val counterGrid: Float,
    val counterBorder: Float,
    val counterHexRatio: Float,
    val counterMaxSize: Float,
    val counterDotRadius: Float,
    val counterCode: Float,
    val selectionRing: Color,
    val selectionRingWidth: Float,
    /** Opacity of a counter that has moved this turn. */
    val movedOpacity: Float,
    /** Opacity of the counter drawn at the end of a previewed move. */
    val ghostOpacity: Float,
    /** Badge of a carrier with cargo: body and number. */
    val loadedBadge: Pair<Color, Color>,
    /** Badge of a counter that must fight: body and arrow. */
    val mustFightBadge: Pair<Color, Color>,
    val labelCapital: TextToken,
    val labelCity: TextToken,
    /** Hex width in dp at the play zoom, from `spacing.hex-play`. */
    val hexPlay: Float,
    /** Floating controls over the map (DESIGN, «Elevation»). */
    val floatingSurface: Color,
    val floatingBorder: Color,
    val floatingContent: Color,
) {
    fun side(side: Side): SideStyle =
        sides[keyOf(side)] ?: throw IllegalArgumentException("No style for side ${keyOf(side)}")

    fun silhouette(type: CounterType): Silhouette =
        silhouettes[keyOf(type)] ?: throw IllegalArgumentException("No silhouette for counter type ${keyOf(type)}")

    companion object {
        const val FORMAT_VERSION = 1

        /** The id a side has in the game's JSON files: `axis`, `western_allies`… */
        fun keyOf(side: Side): String = side.name.lowercase()

        /** The id a counter type has in the game's JSON files: `land`, `naval`, `air`. */
        fun keyOf(type: CounterType): String = type.name.lowercase()

        fun parse(
            styleText: String,
            tokens: DesignTokens,
        ): BoardStyle {
            val style = Json.parseToJsonElement(styleText).jsonObject
            val version = style.getValue("formatVersion").jsonPrimitive.int
            require(version == FORMAT_VERSION) { "Unsupported board style formatVersion $version" }

            fun colorOf(reference: String): Color =
                if (reference.startsWith("#")) parseHex(reference) else tokens.color(reference)

            fun obj(
                parent: JsonObject,
                key: String,
            ): JsonObject = parent[key]?.jsonObject ?: throw IllegalArgumentException("Board style: $key is missing")

            fun num(
                parent: JsonObject,
                key: String,
            ): Float =
                parent[key]?.jsonPrimitive?.float ?: throw IllegalArgumentException("Board style: $key is missing")

            fun str(
                parent: JsonObject,
                key: String,
            ): String =
                parent[key]?.jsonPrimitive?.content ?: throw IllegalArgumentException("Board style: $key is missing")

            fun stroke(key: String): StrokeStyle {
                val s = obj(obj(style, "strokes"), key)
                return StrokeStyle(
                    color = colorOf(str(s, "color")).copy(alpha = num(s, "opacity")),
                    width = num(s, "width"),
                    dash = s["dash"]?.jsonArray?.map { it.jsonPrimitive.float }.orEmpty(),
                )
            }

            fun highlight(component: String): HexHighlightStyle {
                val base = "components.$component"
                val fill = tokens.componentColor("$base.fillColor").copy(alpha = tokens.number("$base.fillOpacity"))
                return HexHighlightStyle(
                    fill = fill,
                    border = tokens.componentColor("$base.borderColor"),
                    borderWidth =
                        if (tokens.has(
                                "$base.borderWidth",
                            )
                        ) {
                            tokens.dimension("$base.borderWidth")
                        } else {
                            num(style, "highlightBorder")
                        },
                    dash =
                        if (tokens.has(
                                "$base.borderDash",
                            )
                        ) {
                            tokens.dashArray("$base.borderDash")
                        } else {
                            emptyList()
                        },
                )
            }

            val sides =
                obj(style, "sides").mapValues { (_, element) ->
                    val s = element.jsonObject
                    val shape = obj(s, "shape")
                    SideStyle(
                        body = colorOf(str(s, "body")),
                        border = colorOf(str(s, "border")),
                        ink = colorOf(str(s, "ink")),
                        tint = colorOf(str(s, "tint")).copy(alpha = num(s, "tintOpacity")),
                        shape = CounterShape.valueOf(str(shape, "kind").uppercase().replace('-', '_')),
                        radius = tokens.number("rounded.${str(shape, "radius")}"),
                    )
                }
            val silhouettes =
                obj(style, "counterTypes").mapValues { (_, v) ->
                    Silhouette.named(v.jsonPrimitive.content)
                }
            val offPlay = obj(style, "offPlay")
            val scenario = obj(style, "scenario")
            val glyphs = obj(style, "glyphs")
            val mountain = obj(glyphs, "mountain")
            val strait = obj(glyphs, "strait")
            val ring = obj(glyphs, "objectiveRing")
            val counter = obj(style, "counter")

            fun badge(key: String): Pair<Color, Color> {
                val b = obj(obj(counter, "badges"), key)
                return colorOf(str(b, "body")) to colorOf(str(b, "content"))
            }
            return BoardStyle(
                sides = sides,
                silhouettes = silhouettes,
                seaGrid = stroke("seaGrid"),
                landGrid = stroke("landGrid"),
                coast = stroke("coast"),
                river = stroke("river"),
                riverWide = stroke("riverWide"),
                nationBorder = stroke("nationBorder"),
                front = stroke("front"),
                labelHalo = stroke("labelHalo"),
                route = stroke("route"),
                lake = tokens.color("map-sea"),
                offPlayBackground = colorOf(str(offPlay, "background")),
                offPlayHatch = colorOf(str(offPlay, "hatch")),
                offPlaySpacing = num(offPlay, "spacing"),
                offPlayWidth = num(offPlay, "width"),
                scenarioOutside = colorOf(str(scenario, "outside")).copy(alpha = num(scenario, "outsideOpacity")),
                scenarioBoundary = stroke("scenarioBoundary"),
                attackTintOpacity = num(style, "attackTintOpacity"),
                ink = tokens.color("map-ink"),
                mountain = tokens.color("map-mountain"),
                mountainSize = num(mountain, "width") to num(mountain, "height"),
                mountainStroke = num(mountain, "stroke"),
                straitDiameter = num(strait, "diameter"),
                straitBackground = colorOf(str(strait, "background")),
                straitArrow = colorOf(str(strait, "arrow")),
                nationalCapitalSize = num(glyphs, "nationalCapital"),
                territoryCapitalSize = num(glyphs, "territoryCapital"),
                citySize = num(glyphs, "city"),
                paper = tokens.color("map-land"),
                objective = tokens.color("map-objective"),
                objectiveRingRadius = num(ring, "radius"),
                objectiveRingWidth = num(ring, "width"),
                reach = highlight("map-hex-reach"),
                zoc = highlight("map-hex-zoc"),
                selected = highlight("map-hex-selected"),
                deploy = highlight("map-hex-deploy"),
                counterGrid = tokens.number("components.counter.size"),
                counterBorder = tokens.number("components.counter.borderWidth"),
                counterHexRatio = num(counter, "hexRatio"),
                counterMaxSize = num(counter, "maxSize"),
                counterDotRadius = num(counter, "dotRadius"),
                counterCode = tokens.text("counter-code").sizeSp,
                selectionRing = tokens.componentColor("components.counter.selectionRing"),
                selectionRingWidth = num(counter, "selectionRingWidth"),
                movedOpacity = tokens.number("components.counter.movedOpacity"),
                ghostOpacity = num(counter, "ghostOpacity"),
                loadedBadge = badge("loaded"),
                mustFightBadge = badge("mustFight"),
                labelCapital = tokens.text("map-label-capital"),
                labelCity = tokens.text("map-label-city"),
                hexPlay = tokens.dimension("spacing.hex-play"),
                floatingSurface = tokens.color("background").copy(alpha = FLOATING_OPACITY),
                floatingBorder = tokens.color("outline-variant"),
                floatingContent = tokens.color("on-surface"),
            )
        }

        private const val FLOATING_OPACITY = 0.88f
    }
}

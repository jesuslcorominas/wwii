package com.jesuslcorominas.mesademando.mapeditor.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Editor settings for one map: the local reference image and how the grid sits on it. They are not
 * map data: they live in a sidecar file next to the map, `<map>.editor.json`, which git ignores
 * because it holds local paths.
 *
 * Every value is finite, and the grid stays within a sane range of image pixels: hex sizes between
 * [MIN_HEX_SIZE] and [MAX_HEX_SIZE], and the origin within ±[MAX_ORIGIN]. Values outside it are typos,
 * and they would break the view and the pixel ↔ hex conversion (hex coordinates past `Int.MAX_VALUE`).
 */
@Serializable
data class Calibration(
    val imagePath: String? = null,
    val originX: Double = DEFAULT_ORIGIN,
    val originY: Double = DEFAULT_ORIGIN,
    val hexWidth: Double = DEFAULT_WIDTH,
    val hexHeight: Double = DEFAULT_WIDTH * 2 / HexLayout.SQRT3,
    val imageOpacity: Float = 1f,
    val dataOpacity: Float = DEFAULT_DATA_OPACITY,
) {
    init {
        // JSON cannot hold Infinity or NaN; huge values break the view. NaN fails every range check.
        require(isOrigin(originX) && isOrigin(originY)) { "grid origin must be within ±$MAX_ORIGIN" }
        require(isHexSize(hexWidth) && isHexSize(hexHeight)) { "hex size must be in [$MIN_HEX_SIZE, $MAX_HEX_SIZE]" }
        require(imageOpacity.isFinite() && dataOpacity.isFinite()) { "opacities must be finite" }
    }

    val layout: HexLayout get() = HexLayout(originX, originY, hexWidth, hexHeight)

    /** The grid origin moved to ([x], [y]); null if it falls outside ±[MAX_ORIGIN]. */
    fun withOrigin(
        x: Double,
        y: Double,
    ): Calibration? = if (isOrigin(x) && isOrigin(y)) copy(originX = x, originY = y) else null

    /** A new hex width (and height, if [keepRatio]); null if either side is out of range. */
    fun withHexWidth(
        width: Double,
        keepRatio: Boolean,
    ): Calibration? = resized(width, if (keepRatio) width * hexHeight / hexWidth else hexHeight)

    /** A new hex height (and width, if [keepRatio]); null if either side is out of range. */
    fun withHexHeight(
        height: Double,
        keepRatio: Boolean,
    ): Calibration? = resized(if (keepRatio) height * hexWidth / hexHeight else hexWidth, height)

    private fun resized(
        width: Double,
        height: Double,
    ): Calibration? =
        if (isHexSize(width) && isHexSize(height)) {
            copy(hexWidth = width, hexHeight = height)
        } else {
            null
        }

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        /** Smallest hex width or height, in image pixels. */
        const val MIN_HEX_SIZE = 1.0

        /** Largest hex width or height, in image pixels. */
        const val MAX_HEX_SIZE = 10_000.0

        /** Largest distance of the grid origin from the image corner on each axis, in image pixels. */
        const val MAX_ORIGIN = 1_000_000.0

        fun isHexSize(value: Double): Boolean = value >= MIN_HEX_SIZE && value <= MAX_HEX_SIZE

        fun isOrigin(value: Double): Boolean = value >= -MAX_ORIGIN && value <= MAX_ORIGIN

        private const val DEFAULT_ORIGIN = 40.0
        private const val DEFAULT_WIDTH = 40.0
        private const val DEFAULT_DATA_OPACITY = 0.6f
        private const val SUFFIX = ".editor.json"

        private val json =
            Json {
                prettyPrint = true
                ignoreUnknownKeys = true
            }

        /** Throws if the text is not a calibration or holds impossible values (a hex size of zero, a value out of range). */
        fun decode(text: String): Calibration = json.decodeFromString(serializer(), text)

        /** The sidecar file of [mapFile]: `europe.json` → `europe.editor.json`. */
        fun sidecarOf(mapFile: File): File = File(mapFile.parentFile, mapFile.name.removeSuffix(".json") + SUFFIX)
    }
}

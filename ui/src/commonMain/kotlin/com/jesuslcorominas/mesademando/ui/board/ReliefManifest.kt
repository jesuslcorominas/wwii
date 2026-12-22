package com.jesuslcorominas.mesademando.ui.board

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The `manifest.json` of a relief: levels, grid calibration and source (format in
 * `docs/formato-relieve.md`). Only the fields the board uses are read.
 */
@Serializable
data class ReliefManifest(
    val formatVersion: Int,
    val map: String,
    val source: ReliefSource,
    val tileSize: Int,
    val tilePath: String,
    val levels: List<ReliefLevel>,
) {
    init {
        require(formatVersion == FORMAT_VERSION) { "Unsupported relief formatVersion $formatVersion" }
        require(levels.isNotEmpty()) { "A relief needs at least one level" }
        require(tileSize > 0) { "tileSize must be positive" }
    }

    /** The level with the most pixels per hex: the board draws in its pixels ("world" space). */
    val finest: ReliefLevel get() = levels.maxBy { it.hexWidth }

    /** Path of the tile ([x], [y]) of level [z], relative to the manifest's folder. */
    fun tilePath(
        z: Int,
        x: Int,
        y: Int,
    ): String =
        tilePath
            .replace("{z}", z.toString())
            .replace("{x}", x.toString())
            .replace("{y}", y.toString())

    companion object {
        const val FORMAT_VERSION = 1

        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): ReliefManifest = json.decodeFromString(serializer(), text)
    }
}

/** Where the relief comes from, for the credits. */
@Serializable
data class ReliefSource(
    val name: String,
    val title: String,
    val version: String,
    val license: String,
    val credit: String,
)

/** One zoom level of the relief. Sizes in pixels of the level. */
@Serializable
data class ReliefLevel(
    val z: Int,
    val hexWidth: Double,
    val hexHeight: Double,
    val originX: Double,
    val originY: Double,
    val width: Int,
    val height: Int,
    val columns: Int,
    val rows: Int,
)

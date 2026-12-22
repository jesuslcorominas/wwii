package com.jesuslcorominas.mesademando.mapeditor.model

import com.jesuslcorominas.mesademando.core.map.CityKind

/**
 * What the map canvas shows at a zoom level, given the width of a hex on screen in dp (so it looks the
 * same on any screen density). Zoomed out, the map keeps only what helps to find one's way: capitals
 * first, then nothing.
 */
data class LevelOfDetail(
    /** City kinds whose names are drawn. */
    val labelledCities: Set<CityKind>,
    /** Whether the dots of plain cities are drawn (capitals always are). */
    val plainCityDots: Boolean,
    /** Whether mountain and airport symbols are drawn. */
    val smallSymbols: Boolean,
) {
    companion object {
        private val ALL = CityKind.entries.toSet()
        private val CAPITALS = setOf(CityKind.NATIONAL_CAPITAL, CityKind.TERRITORY_CAPITAL)
        private val NATIONAL = setOf(CityKind.NATIONAL_CAPITAL)

        /** Hex widths on screen (dp) at which each level starts. */
        const val ALL_LABELS_DP = 60.0
        const val CAPITAL_LABELS_DP = 30.0
        const val NATIONAL_LABELS_DP = 15.0
        const val SYMBOLS_DP = 7.0

        /** Smallest and largest size of city names (sp), and their share of the hex width. */
        const val MIN_LABEL_SP = 13f
        const val MAX_LABEL_SP = 30f
        private const val LABEL_SHARE_OF_HEX = 0.4f

        /**
         * Size of city names (sp) for a hex [hexDp] wide on screen: it grows with the zoom, never under
         * [MIN_LABEL_SP] so it can be read from afar, and stops at [MAX_LABEL_SP] when hexes are huge.
         */
        fun labelSize(hexDp: Double): Float =
            (hexDp.toFloat() * LABEL_SHARE_OF_HEX).coerceIn(MIN_LABEL_SP, MAX_LABEL_SP)

        /** Hex width (dp) from which the grid is drawn at full strength. */
        const val FULL_GRID_DP = 30.0
        private const val GRID_FADE_FROM_DP = 4.0
        const val MIN_GRID_ALPHA = 0.15f

        /**
         * Opacity of the grid lines: zoomed out they turn into a dense mesh that hides everything
         * else, so they fade down to [MIN_GRID_ALPHA] as hexes shrink.
         */
        fun gridAlpha(hexDp: Double): Float =
            ((hexDp - GRID_FADE_FROM_DP) / (FULL_GRID_DP - GRID_FADE_FROM_DP)).toFloat().coerceIn(MIN_GRID_ALPHA, 1f)

        fun forHexWidth(hexDp: Double): LevelOfDetail =
            LevelOfDetail(
                labelledCities =
                    when {
                        hexDp >= ALL_LABELS_DP -> ALL
                        hexDp >= CAPITAL_LABELS_DP -> CAPITALS
                        hexDp >= NATIONAL_LABELS_DP -> NATIONAL
                        else -> emptySet()
                    },
                plainCityDots = hexDp >= SYMBOLS_DP,
                smallSymbols = hexDp >= SYMBOLS_DP,
            )
    }
}

/** A label candidate: its rectangle on screen ([left], [top], [width], [height]) and its city kind. */
data class LabelBox(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val kind: CityKind,
) {
    fun overlaps(other: LabelBox): Boolean =
        left < other.left + other.width &&
            other.left < left + width &&
            top < other.top + other.height &&
            other.top < top + height
}

/**
 * The labels to draw, without overlaps: national capitals first, then territory capitals, then the
 * rest, each kept only if it does not cover one already kept. Returns the indexes into [boxes] in
 * drawing order; ties keep the input order, so the result is stable.
 */
fun placeLabels(boxes: List<LabelBox>): List<Int> {
    val priority = listOf(CityKind.NATIONAL_CAPITAL, CityKind.TERRITORY_CAPITAL, CityKind.CITY)
    val kept = mutableListOf<Int>()
    boxes.indices
        .sortedBy { priority.indexOf(boxes[it].kind) }
        .forEach { i -> if (kept.none { boxes[it].overlaps(boxes[i]) }) kept += i }
    return kept
}

package com.jesuslcorominas.mesademando.ui.board

/**
 * Zoom levels of the board, by the width of a hex in dp (`docs/diseno/DESIGN.md`, «Niveles de zoom»).
 * The strategic view is not another screen: it is the farthest of these levels.
 */
enum class DetailLevel(
    /** Land grid, objective cities and counters as pieces (not dots). */
    val showsGrid: Boolean,
    /** Game rivers on hex sides and borders between nations. */
    val showsRivers: Boolean,
    /** Mountain and strait glyphs. */
    val showsGlyphs: Boolean,
    /** Labels and markers of every city, not only capitals and objectives. */
    val showsAllCities: Boolean,
    /** Counters as pieces; otherwise as dots of their side's colour. */
    val showsCounters: Boolean,
    /** River sides drawn wide. */
    val widensRivers: Boolean,
) {
    STRATEGIC(false, false, false, false, false, false),
    OPERATIONAL(true, true, true, false, true, false),
    PLAY(true, true, true, true, true, false),
    DETAIL(true, true, true, true, true, true),
    ;

    companion object {
        const val OPERATIONAL_FROM_DP = 20f
        const val PLAY_FROM_DP = 44f
        const val DETAIL_ABOVE_DP = 56f

        fun of(hexDp: Float): DetailLevel =
            when {
                hexDp < OPERATIONAL_FROM_DP -> STRATEGIC
                hexDp < PLAY_FROM_DP -> OPERATIONAL
                hexDp <= DETAIL_ABOVE_DP -> PLAY
                else -> DETAIL
            }
    }
}

/** How much of a counter fits at a counter size in dp (DESIGN, «Fichas», «Tamaños en pantalla»). */
enum class CounterDetail {
    /** Body and type symbol. */
    SYMBOL,

    /** Body, symbol and nation code. */
    FULL,
    ;

    companion object {
        const val FULL_FROM_DP = 36f

        fun of(counterDp: Float): CounterDetail = if (counterDp >= FULL_FROM_DP) FULL else SYMBOL
    }
}

package com.jesuslcorominas.mesademando.core.catalog

import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side

/** Weight of a nation in the game. */
enum class NationRole {
    /** Main power of a side (it has a player behind it). */
    MAJOR,

    /** Smaller nation fighting for a side from the start. */
    MINOR,

    /** Nation outside the war until something brings it in. */
    NEUTRAL,
}

/**
 * A nation of the catalog.
 *
 * @property initialSide side at the start of a game. It can change during play (neutrals entering the
 *   war), which is the game state's business, not the catalog's.
 * @property lateEntry the nation is not in play when the game starts; when it enters is decided by
 *   the ruleset and the reinforcement table.
 * @property offMap the nation owns no territory on the map (it enters through its allies').
 * @property joinsWhenAttacked only for neutral nations: the side the nation joins when a nation of each
 *   belligerent side attacks it or enters its territory. Every neutral has one row per belligerent
 *   side; it is data of the theatre, the same for every ruleset.
 */
data class Nation(
    val id: NationId,
    val name: String,
    val role: NationRole,
    val initialSide: Side,
    val lateEntry: Boolean = false,
    val offMap: Boolean = false,
    val joinsWhenAttacked: Map<Side, Side> = emptyMap(),
)

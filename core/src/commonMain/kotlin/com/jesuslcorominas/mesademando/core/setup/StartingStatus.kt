package com.jesuslcorominas.mesademando.core.setup

import com.jesuslcorominas.mesademando.core.nation.Side

/**
 * How a nation starts a scenario when it is not as the catalog says: the [side] it fights for and whether
 * it is [atWar]. A neutral is never at war.
 */
data class StartingStatus(
    val side: Side,
    val atWar: Boolean,
)

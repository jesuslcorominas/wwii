package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class PlayerSeatsTest {
    private val axis = PlayerId("axis-player")
    private val allies = PlayerId("allies-player")
    private val twoPlayers =
        PlayerSeats(mapOf(axis to setOf(Side.AXIS), allies to setOf(Side.WESTERN_ALLIES, Side.USSR)))

    @Test
    fun eachSideHasItsPlayer() {
        assertEquals(axis, twoPlayers.playerOf(Side.AXIS))
        assertEquals(allies, twoPlayers.playerOf(Side.USSR))
        assertEquals(allies, twoPlayers.playerOf(Side.WESTERN_ALLIES))
        assertNull(twoPlayers.playerOf(Side.NEUTRAL))
        assertEquals(setOf(Side.WESTERN_ALLIES, Side.USSR), twoPlayers.sidesOf(allies))
        assertEquals(emptySet(), twoPlayers.sidesOf(PlayerId("nobody")))
    }

    @Test
    fun aSideHasOnePlayerAtMost() {
        assertFailsWith<IllegalArgumentException> {
            PlayerSeats(
                mapOf(
                    axis to setOf(Side.AXIS),
                    allies to setOf(Side.AXIS),
                ),
            )
        }
        assertFailsWith<IllegalArgumentException> { PlayerSeats(mapOf(axis to emptySet())) }
        assertFailsWith<IllegalArgumentException> { PlayerSeats(mapOf(axis to setOf(Side.NEUTRAL))) }
        assertFailsWith<IllegalArgumentException> { PlayerId(" ") }
    }
}

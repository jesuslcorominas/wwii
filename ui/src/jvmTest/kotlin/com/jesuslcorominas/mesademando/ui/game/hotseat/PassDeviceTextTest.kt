package com.jesuslcorominas.mesademando.ui.game.hotseat

import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import kotlin.test.Test
import kotlin.test.assertEquals

class PassDeviceTextTest {
    @Test
    fun playersOfTheDeviceAreNamedByTheirNumber() {
        assertEquals(PassDeviceText.Numbered(1), PassDeviceText.of(GameSession.YOU))
        assertEquals(PassDeviceText.Numbered(3), PassDeviceText.of(GameSession.playerId(3)))
    }

    @Test
    fun anIdThatIsNotAPlayerOfTheDeviceGetsNoNumber() {
        // Never «player 1» by default: an id from elsewhere is just the next player.
        listOf(PlayerId("guest"), PlayerId("local-x"), PlayerId("local-1"), PlayerId("local-0")).forEach {
            assertEquals(PassDeviceText.Next, PassDeviceText.of(it), it.value)
        }
    }
}

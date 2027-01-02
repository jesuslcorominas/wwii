package com.jesuslcorominas.mesademando.ui.components

import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import kotlin.test.Test
import kotlin.test.assertEquals

class SortKeyTest {
    @Test
    fun marksDoNotCountAndTheEnyeGoesAfterTheN() {
        val names = listOf("Varsovia", "Ámsterdam", "Oslo", "Amberes", "Óbidos", "Ankara", "Añover", "Anzio")

        assertEquals(
            listOf("Amberes", "Ámsterdam", "Ankara", "Anzio", "Añover", "Óbidos", "Oslo", "Varsovia"),
            names.sortedBy(::sortKey),
        )
    }

    @Test
    fun noCityOfTheMapsKeepsAMark() {
        for (setup in GameLibrary.of(TestData.documents()).setups) {
            val marked =
                setup.map.hexes
                    .mapNotNull { it.city?.name }
                    .filter { name -> sortKey(name).any { it.code > 127 } }
            assertEquals(emptyList(), marked, setup.setup.id)
        }
    }
}

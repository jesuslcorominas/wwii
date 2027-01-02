package com.jesuslcorominas.mesademando.ui.board

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DetailLevelTest {
    @Test
    fun levelsFollowTheZoomTableOfTheDesign() {
        assertEquals(DetailLevel.STRATEGIC, DetailLevel.of(8f))
        assertEquals(DetailLevel.STRATEGIC, DetailLevel.of(19.9f))
        assertEquals(DetailLevel.OPERATIONAL, DetailLevel.of(20f))
        assertEquals(DetailLevel.OPERATIONAL, DetailLevel.of(43.9f))
        assertEquals(DetailLevel.PLAY, DetailLevel.of(44f))
        assertEquals(DetailLevel.PLAY, DetailLevel.of(56f))
        assertEquals(DetailLevel.DETAIL, DetailLevel.of(56.1f))
    }

    @Test
    fun theHexOfThePlayTokenIsAtThePlayLevel() {
        assertEquals(DetailLevel.PLAY, DetailLevel.of(RealData.board.style.hexPlay))
    }

    @Test
    fun eachLevelShowsWhatTheTableSays() {
        with(DetailLevel.STRATEGIC) {
            assertFalse(showsGrid)
            assertFalse(showsRivers)
            assertFalse(showsAllCities)
            assertFalse(showsCounters)
        }
        with(DetailLevel.OPERATIONAL) {
            assertTrue(showsGrid)
            assertTrue(showsCounters)
            assertFalse(showsAllCities)
        }
        with(DetailLevel.PLAY) {
            assertTrue(showsAllCities)
            assertFalse(widensRivers)
        }
        assertTrue(DetailLevel.DETAIL.widensRivers)
    }

    @Test
    fun countersShowTheirCodeFrom36dp() {
        assertEquals(CounterDetail.SYMBOL, CounterDetail.of(24f))
        assertEquals(CounterDetail.SYMBOL, CounterDetail.of(35.9f))
        assertEquals(CounterDetail.FULL, CounterDetail.of(36f))
    }
}

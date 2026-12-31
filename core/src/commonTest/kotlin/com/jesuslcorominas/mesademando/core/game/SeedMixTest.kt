package com.jesuslcorominas.mesademando.core.game

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

/** Literal seeds, worked out outside with Python's `hashlib`: every platform must give these. */
class SeedMixTest {
    private val first = "000102030405060708090a0b0c0d0e0f"
    private val second = "f0e1d2c3b4a5968778695a4b3c2d1e0f"
    private val third = "ffffffffffffffffffffffffffffffff"

    @Test
    fun seedOfTwoHalves() {
        assertEquals(-7358304452368072116L, SeedMix.seedOf(listOf(first, second)))
    }

    @Test
    fun seedOfOneAndOfThreeHalves() {
        assertEquals(-2999968413093270440L, SeedMix.seedOf(listOf(first)))
        assertEquals(-8878219965818958495L, SeedMix.seedOf(listOf(first, second, third)))
    }

    @Test
    fun theOrderOfTheHalvesMatters() {
        assertEquals(1409831721561891773L, SeedMix.seedOf(listOf(second, first)))
        assertNotEquals(SeedMix.seedOf(listOf(first, second)), SeedMix.seedOf(listOf(second, first)))
    }

    @Test
    fun whatIsNotAHalfIsRejected() {
        val wrong = listOf("", first.dropLast(1), first + "0", first.uppercase(), first.dropLast(1) + "g", "$first\n")

        for (half in wrong) assertFailsWith<IllegalArgumentException>(half) { SeedMix.seedOf(listOf(second, half)) }
        assertFailsWith<IllegalArgumentException> { SeedMix.seedOf(emptyList()) }
    }
}

package com.jesuslcorominas.mesademando.core.game

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class GameRngTest {
    @Test
    fun matchesTheReferenceSplitMix64Sequence() {
        var state = RngState.seeded(0)
        val values =
            List(3) {
                val (value, next) = GameRng.nextLong(state)
                state = next
                value
            }

        // Reference values of SplitMix64 for seed 0: 0xE220A8397B1DCDAF, 0x6E789E6AA1B965F4, 0x06C45D188009454F.
        assertEquals(listOf(-2152535657050944081L, 7960286522194355700L, 487617019471545679L), values)
    }

    @Test
    fun sameSeedGivesSameNumbers() {
        val first = Dice(RngState.seeded(1234))
        val second = Dice(RngState.seeded(1234))

        val a = List(50) { first.nextInt(1000) }
        val b = List(50) { second.nextInt(1000) }

        assertEquals(a, b)
        assertEquals(first.state, second.state)
    }

    @Test
    fun differentSeedsGiveDifferentNumbers() {
        val a = Dice(RngState.seeded(1)).let { d -> List(20) { d.roll() } }
        val b = Dice(RngState.seeded(2)).let { d -> List(20) { d.roll() } }

        assertNotEquals(a, b)
    }

    @Test
    fun nextIntStaysInRangeAndUsesEveryValue() {
        val dice = Dice(RngState.seeded(-99))

        val values = List(6000) { dice.nextInt(6) }

        assertTrue(values.all { it in 0..5 })
        val counts = values.groupingBy { it }.eachCount()
        assertEquals(6, counts.size)
        assertTrue(counts.values.all { it in 850..1150 }, "counts too uneven: $counts")
    }

    @Test
    fun nextIntWithBoundOneIsAlwaysZero() {
        val (value, _) = GameRng.nextInt(RngState.seeded(7), 1)

        assertEquals(0, value)
    }

    @Test
    fun nextIntRejectsNonPositiveBound() {
        assertFailsWith<IllegalArgumentException> { GameRng.nextInt(RngState.seeded(7), 0) }
    }

    @Test
    fun nextIntIsPureAndAdvancesTheState() {
        val start = RngState.seeded(42)

        val first = GameRng.nextInt(start, 6)
        val again = GameRng.nextInt(start, 6)

        assertEquals(first, again)
        assertNotEquals(start, first.second)
    }

    @Test
    fun diceRecordsOnlyRolls() {
        val dice = Dice(RngState.seeded(5))

        dice.nextInt(10)
        val roll = dice.roll(10)

        assertEquals(listOf(DieRoll(10, roll)), dice.rolls)
        assertTrue(roll in 1..10)
    }
}

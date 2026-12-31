package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals

/** [AutoPlacement] picks the hexes from what the ruleset offers, always the same ones. */
class AutoPlacementTest {
    private val near = HexCoord(0, 0)
    private val middle = HexCoord(1, 0)
    private val far = HexCoord(2, 0)

    /** The test ruleset offering [offered], and taking every placement but the ones of [refused]. */
    private class Offering(
        private val offered: Map<CounterId, List<HexCoord>>,
        private val refused: Set<CounterId> = emptySet(),
    ) : Ruleset by TestRuleset {
        override fun placements(
            context: GameContext,
            state: GameState,
        ) = offered

        override fun resolve(
            context: GameContext,
            state: GameState,
            action: GameAction,
            dice: Dice,
        ): ActionResult {
            val place = action as GameAction.PlaceCounter
            if (place.counter in refused) return ActionResult.Rejected(TestRejection("refused"))
            return ActionResult.Applied(state.withCounter(place.counter, CounterLocation.OnMap(place.hex)))
        }
    }

    private fun place(
        ruleset: Ruleset,
        change: (GameState) -> GameState = { it },
    ): List<Pair<CounterId, HexCoord>> {
        val context = TestGames.context(ruleset)
        val placements = AutoPlacement.placeActive(context, change(GameEngine(context).start(seed = 1)))
        assertEquals(placements.map { Side.AXIS }, placements.map { it.side })
        return placements.map { it.counter to it.hex }
    }

    @Test
    fun aTieGoesToTheFirstHexOffered() {
        val offered = mapOf(TestGames.AA_L1 to listOf(middle, near))

        assertEquals(listOf(TestGames.AA_L1 to middle), place(Offering(offered)))
    }

    @Test
    fun theCountersSpreadOverTheHexesWithTheFewest() {
        val hexes = listOf(near, middle, far)
        val offered = listOf(TestGames.AA_A1, TestGames.AA_L2, TestGames.AA_L3).associateWith { hexes }

        val placed = place(Offering(offered)) { it.withCounter(TestGames.AA_L1, CounterLocation.OnMap(near)) }

        assertEquals(
            listOf(TestGames.AA_A1 to middle, TestGames.AA_L2 to far, TestGames.AA_L3 to near),
            placed,
        )
    }

    @Test
    fun theOrderOfTheMapsDoesNotMatter() {
        val hexes = listOf(near, middle)
        val ids = listOf(TestGames.AA_L3, TestGames.AA_A1, TestGames.AA_L2, TestGames.AA_L1)

        val placed = place(Offering(ids.associateWith { hexes }))
        val reversed =
            place(Offering(ids.reversed().associateWith { hexes })) { state ->
                state.copy(
                    counters =
                        state.counters
                            .toList()
                            .reversed()
                            .toMap(),
                )
            }

        assertEquals(ids.sortedBy { it.value }, placed.map { it.first })
        assertEquals(placed, reversed)
    }

    @Test
    fun aRefusedPlacementOrOneWithoutHexesIsSkippedAndTakesNoRoom() {
        val offered =
            mapOf(
                TestGames.AA_L1 to listOf(near, middle),
                TestGames.AA_L2 to listOf(near, middle),
                TestGames.AA_L3 to emptyList(),
            )

        val placed = place(Offering(offered, refused = setOf(TestGames.AA_L1)))

        assertEquals(listOf(TestGames.AA_L2 to near), placed)
    }

    @Test
    fun aRulesetThatOffersNothingPlacesNothing() {
        assertEquals(emptyList(), place(TestRuleset))
    }
}

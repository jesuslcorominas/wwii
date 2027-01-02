package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** [Ruleset.placements]: what the players are offered to place, and that the engine accepts it. */
class PlacementsTest {
    @Test
    fun aRulesetOffersNothingByDefault() {
        val context = TestGames.context()

        assertEquals(emptyMap(), context.ruleset.placements(context, GameEngine(context).start(seed = 1)))
    }

    @Test
    fun theStandardRulesetOffersThePendingDeploymentOfTheActiveSide() {
        val context = TestGames.context(StandardRuleset(TestRulesets.scaled().config))
        val engine = GameEngine(context)
        val start = engine.start(seed = 1)

        val offered = context.ruleset.placements(context, start)

        assertTrue(offered.isNotEmpty())
        for ((counter, hexes) in offered) {
            assertEquals(start.activeSide, start.sideOf(context.counter(counter)!!.nation))
            assertIs<CounterLocation.PendingDeployment>(start.locationOf(counter))
            for (hex in hexes) {
                assertIs<ActionResult.Applied>(
                    engine.apply(start, GameAction.PlaceCounter(start.activeSide, counter, hex)),
                )
            }
        }
    }

    @Test
    fun aCounterPlacedIsNoLongerOffered() {
        val context = TestGames.context(StandardRuleset(TestRulesets.scaled().config))
        val engine = GameEngine(context)
        val start = engine.start(seed = 1)
        val (counter, hexes) =
            context.ruleset
                .placements(context, start)
                .entries
                .first()

        val placed =
            assertIs<ActionResult.Applied>(
                engine.apply(start, GameAction.PlaceCounter(start.activeSide, counter, hexes.first())),
            ).state

        assertTrue(counter !in context.ruleset.placements(context, placed))
    }
}

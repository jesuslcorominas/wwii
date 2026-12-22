package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.NationCatalog
import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.game.json.SavedGameReading
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.mesademando.core.setup.GameSetup
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Replay of a deployment of the real Europe 1939 campaign, compared byte by byte through JSON. Placement
 * uses the rule of `TestRuleset` (any hex of the counter's territory), not the real one of #15.
 */
class Europe1939ReplayTest {
    private val dataDir = File(requireNotNull(System.getProperty("wwii.dataDir")) { "wwii.dataDir is not set" })
    private val map = MapJson.decode(File(dataDir, "maps/europe-1939.json").readText())
    private val catalog = CatalogJson.decode(File(dataDir, "catalogs/europe-1939.json").readText())
    private val setup = SetupJson.decode(File(dataDir, "setup/europe-1939.json").readText(), catalog)

    private val sides = listOf(Side.AXIS, Side.WESTERN_ALLIES, Side.USSR)

    private val ruleset =
        object : Ruleset by TestRuleset {
            override val id = RulesetId("europe-test")
            override val config = Europe1939Rulesets.classic.config
            override val turnSequence =
                FixedTurnSequence(sides, listOf(TestRuleset.MOVEMENT, TestRuleset.COMBAT), TestRuleset.DEPLOYMENT)

            // Delegation would answer with the sequence of TestRuleset, not the one above.
            override fun turnSequenceFor(
                setup: GameSetup,
                catalog: NationCatalog,
            ): TurnSequence = turnSequence
        }

    private val engine = GameEngine(GameContext(map, catalog, setup, ruleset))
    private val start = engine.start(seed = 1939)

    /** Each side places every pending counter on the hexes of its territory, in turn, and ends its phase. */
    private val actions: List<GameAction> =
        sides.flatMap { side ->
            val places =
                start.counters.entries
                    .sortedBy { it.key.value }
                    .mapNotNull { (id, location) ->
                        val pending = location as? CounterLocation.PendingDeployment ?: return@mapNotNull null
                        if (start.sideOf(catalog.counters.first { it.id == id }.nation) != side) return@mapNotNull null
                        val hexes = map.hexesOf(pending.territory)
                        GameAction.PlaceCounter(side, id, hexes[id.value.hashCode().mod(hexes.size)])
                    }
            places + GameAction.EndPhase(side)
        }

    @Test
    fun replayIsIdenticalByteByByte() {
        val first = assertIs<ReplayResult.Completed>(engine.replay(start, actions)).state
        val seats = PlayerSeats(mapOf(PlayerId("local") to setOf(Side.AXIS), PlayerId("ai") to setOf(Side.USSR)))
        val saved = GameJson.encodeSavedGame(SavedGame(start, actions, seats, aiProfile = "normal"))

        val loaded = assertIs<SavedGameReading.Read>(GameJson.readSavedGame(saved)).game
        val second = assertIs<ReplayResult.Completed>(engine.replay(loaded)).state

        assertEquals(saved, GameJson.encodeSavedGame(loaded))
        assertEquals(GameJson.encodeState(first), GameJson.encodeState(second))
        assertEquals(first, second)
        assertEquals(seats, loaded.seats)
        assertEquals("normal", loaded.aiProfile)
    }

    @Test
    fun deploymentLeavesTheFightingSidesOnTheBoard() {
        val state = assertIs<ReplayResult.Completed>(engine.replay(start, actions)).state

        assertEquals(TurnPosition(1, Side.AXIS, TestRuleset.MOVEMENT), state.position)
        val stillPending = state.counters.filterValues { it is CounterLocation.PendingDeployment }.keys
        // Only the neutrals, who have no turn in this sequence, keep counters waiting.
        assertTrue(stillPending.all { start.sideOf(catalog.counters.first { c -> c.id == it }.nation) == Side.NEUTRAL })
        assertTrue(actions.count { it is GameAction.PlaceCounter } > 0)
    }
}

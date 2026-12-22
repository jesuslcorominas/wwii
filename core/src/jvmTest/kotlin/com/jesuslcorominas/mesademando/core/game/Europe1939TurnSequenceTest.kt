package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.mesademando.core.ruleset.InitiativeOrder
import com.jesuslcorominas.mesademando.core.ruleset.InitiativeTieBreak
import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import com.jesuslcorominas.mesademando.core.setup.TurnPeriod
import com.jesuslcorominas.mesademando.core.setup.YearMonth
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The whole 18-turn campaign of the real data, walked with both presets by ending every phase. */
class Europe1939TurnSequenceTest {
    private val dataDir = File(requireNotNull(System.getProperty("wwii.dataDir")) { "wwii.dataDir is not set" })
    private val map = MapJson.decode(File(dataDir, "maps/europe-1939.json").readText())
    private val catalog = CatalogJson.decode(File(dataDir, "catalogs/europe-1939.json").readText())
    private val setup = SetupJson.decode(File(dataDir, "setup/europe-1939.json").readText(), catalog)

    private fun engine(preset: RulesPreset) =
        GameEngine(GameContext(map, catalog, setup, StandardRuleset(preset.config)))

    private class Played(
        val start: GameState,
        val actions: List<GameAction>,
        val positions: List<TurnPosition>,
        val turnStarts: List<EngineEvent.TurnStarted>,
        val end: GameState,
    )

    private fun play(
        preset: RulesPreset,
        seed: Long,
    ): Played {
        val engine = engine(preset)
        val start = engine.startPlaced(seed)
        val actions = mutableListOf<GameAction>()
        val positions = mutableListOf(start.position)
        val starts = mutableListOf<EngineEvent.TurnStarted>()
        var state = start
        while (true) {
            val action = GameAction.EndPhase(state.activeSide)
            val result = assertIs<ActionResult.Applied>(engine.apply(state, action), "${state.position}")
            actions += action
            starts += result.events.filterIsInstance<EngineEvent.TurnStarted>()
            state = result.state
            // The last end phase closes the game; nothing is accepted after it.
            val over = state.result
            if (over != null) {
                val after = assertIs<ActionResult.Rejected>(engine.apply(state, GameAction.EndPhase(state.activeSide)))
                assertEquals(EngineRejection.GameOver(over), after.reason)
                return Played(start, actions, positions, starts, state)
            }
            positions += state.position
        }
    }

    @Test
    fun theClassicPresetPlaysAxisUssrWesternAlliesEveryTurn() {
        val played = play(Europe1939Rulesets.classic, seed = 1939)

        assertEquals((1..18).toList(), played.turnStarts.map { it.turn })
        assertTrue(played.turnStarts.all { it.order == AXIS_FIRST && it.initiative.isEmpty() })
        assertEquals(3 + 18 * 3 * StandardRuleset.PHASES.size, played.positions.size)
        assertEquals(TurnPosition(18, Side.WESTERN_ALLIES, StandardRuleset.END), played.end.position)
        // Nobody moves, so the allies keep the capitals they start with, at least 10 of the 22.
        assertEquals(
            GameResult.Won(listOf(Side.WESTERN_ALLIES, Side.USSR), VictoryReason.HOLD_CITIES_AT_END, 18),
            played.end.result,
        )
    }

    @Test
    fun theAdvancedPresetPlaysItsThreeBlocks() {
        val initiativeOrders = mutableSetOf<List<Side>>()
        for (seed in 1L..10L) {
            val starts = play(Europe1939Rulesets.advanced, seed).turnStarts.associateBy { it.turn }
            initiativeOrders += (8..12).map { starts.getValue(it).order }

            for (turn in 1..7) assertEquals(AXIS_FIRST, starts.getValue(turn).order, "turn $turn, seed $seed")
            for (turn in 13..18) assertEquals(USSR_FIRST, starts.getValue(turn).order, "turn $turn, seed $seed")
            for (turn in 8..12) {
                val start = starts.getValue(turn)
                val previous = starts.getValue(turn - 1).order
                assertEquals(AXIS_FIRST, start.initiative.map { it.side }, "turn $turn, seed $seed")
                assertTrue(start.initiative.all { it.value in 1..6 }, "turn $turn, seed $seed")
                assertEquals(
                    InitiativeOrder.resolve(start.initiative, previous, InitiativeTieBreak.REVERSE_PREVIOUS_ORDER),
                    start.order,
                    "turn $turn, seed $seed",
                )
            }
            assertTrue((1..18).filter { it !in 8..12 }.all { starts.getValue(it).initiative.isEmpty() })
        }
        assertTrue(initiativeOrders.size > 1, "the initiative always gave the same order: $initiativeOrders")
    }

    @Test
    fun theWholeCampaignReplaysIdenticallyFromJsonWithBothPresets() {
        for (preset in Europe1939Rulesets.all) {
            val played = play(preset, seed = 1944)
            val text = GameJson.encodeSavedGame(SavedGame(played.start, played.actions))

            val replayed = assertIs<ReplayResult.Completed>(engine(preset).replay(GameJson.decodeSavedGame(text))).state

            assertEquals(played.end, replayed, preset.id)
            assertEquals(GameJson.encodeState(played.end), GameJson.encodeState(replayed), preset.id)
        }
    }

    @Test
    fun thePlayerOfTheAlliesAndTheUssrPlaysEachSideInItsMoment() {
        val axisPlayer = PlayerId("axis")
        val alliedPlayer = PlayerId("allies")
        val seats =
            PlayerSeats(
                mapOf(
                    axisPlayer to setOf(Side.AXIS),
                    alliedPlayer to setOf(Side.WESTERN_ALLIES, Side.USSR),
                ),
            )
        val phases = StandardRuleset.PHASES

        for (preset in Europe1939Rulesets.all) {
            val turns = play(preset, seed = 7).positions.filter { it.turn >= 1 }.groupBy { it.turn }
            for ((turn, positions) in turns) {
                // Each side plays all its phases in a row: the USSR and the Western Allies never mix, even
                // when they follow each other and have the same player.
                val bySide = positions.map { it.side }.distinct()
                assertEquals(
                    bySide.flatMap { side ->
                        phases.map { TurnPosition(turn, side, it) }
                    },
                    positions,
                    "${preset.id} turn $turn",
                )
            }
            val turn13 = turns.getValue(13).map { seats.playerOf(it.side) }
            val expected13 =
                if (preset == Europe1939Rulesets.advanced) {
                    List(8) { alliedPlayer } + List(4) { axisPlayer }
                } else {
                    List(4) { axisPlayer } + List(8) { alliedPlayer }
                }
            assertEquals(expected13, turn13, preset.id)
        }
    }

    @Test
    fun theCalendarGoesFromTheEndOf1939ToTheMiddleOf1945() {
        val calendar = requireNotNull(setup.calendar)

        assertEquals(TurnPeriod(YearMonth(1939, 9), YearMonth(1939, 12)), calendar.periodOf(1))
        assertEquals(TurnPeriod(YearMonth(1942, 1), YearMonth(1942, 4)), calendar.periodOf(8))
        assertEquals(TurnPeriod(YearMonth(1945, 5), YearMonth(1945, 8)), calendar.periodOf(setup.lastTurn))
        assertEquals(18, setup.lastTurn)
    }

    private companion object {
        val AXIS_FIRST = listOf(Side.AXIS, Side.USSR, Side.WESTERN_ALLIES)
        val USSR_FIRST = listOf(Side.USSR, Side.WESTERN_ALLIES, Side.AXIS)
    }
}

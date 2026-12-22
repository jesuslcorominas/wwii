package com.jesuslcorominas.mesademando.core.diplomacy

import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.NationStatus
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.startPlaced
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** War entry with the real Europe 1939 data in `data/`, with both presets. */
class Europe1939DiplomacyTest {
    private val dataDir = File(requireNotNull(System.getProperty("wwii.dataDir")) { "wwii.dataDir is not set" })
    private val map = MapJson.decode(File(dataDir, "maps/europe-1939.json").readText())
    private val catalog = CatalogJson.decode(File(dataDir, "catalogs/europe-1939.json").readText())
    private val setup = SetupJson.decode(File(dataDir, "setup/europe-1939.json").readText(), catalog)

    private val sun = NationId("SUN")
    private val usa = NationId("USA")

    private fun context(preset: RulesPreset) = GameContext(map, catalog, setup, StandardRuleset(preset.config))

    private fun start(preset: RulesPreset) = GameEngine(context(preset)).start(seed = 1939)

    /** Ends phases until [turn] starts; returns the state and the war entries on the way. */
    private fun playUntil(
        preset: RulesPreset,
        turn: Int,
    ): Pair<GameState, List<DiplomacyEvent.NationEnteredWar>> {
        val engine = GameEngine(context(preset))
        var state = engine.startPlaced(seed = 1939)
        val events = mutableListOf<GameEvent>()
        while (state.turn < turn) {
            val result = assertIs<ActionResult.Applied>(engine.apply(state, GameAction.EndPhase(state.activeSide)))
            state = result.state
            events += result.events
        }
        return state to events.filterIsInstance<DiplomacyEvent.NationEnteredWar>()
    }

    /** The major of each belligerent side; the USSR is put at war for these tests. */
    private val aggressors =
        mapOf(
            Side.AXIS to NationId("DEU"),
            Side.WESTERN_ALLIES to NationId("GBR"),
            Side.USSR to NationId("SUN"),
        )

    @Test
    fun everyNeutralAttackedByEverySideJoinsTheExpectedSide() {
        val expected =
            mapOf(
                "ESP" to listOf(Side.WESTERN_ALLIES, Side.AXIS, Side.AXIS),
                "SWE" to listOf(Side.USSR, Side.AXIS, Side.AXIS),
                "CHE" to listOf(Side.WESTERN_ALLIES, Side.AXIS, Side.AXIS),
                "TUR" to listOf(Side.USSR, Side.AXIS, Side.AXIS),
                "PRT" to listOf(Side.WESTERN_ALLIES, Side.AXIS, Side.AXIS),
                "IRL" to listOf(Side.WESTERN_ALLIES, Side.AXIS, Side.AXIS),
            )
        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            val sun = aggressors.getValue(Side.USSR)
            val state = start(preset).withNation(sun, NationStatus(Side.USSR, atWar = true))
            for ((code, joins) in expected) {
                val neutral = NationId(code)
                for ((side, joinedSide) in listOf(Side.AXIS, Side.WESTERN_ALLIES, Side.USSR).zip(joins)) {
                    val aggressor = aggressors.getValue(side)
                    val hex = map.hexesOf(map.territoriesOf(neutral).first().id).first()

                    val result = assertIs<ActionResult.Applied>(Diplomacy.entry(context, state, aggressor, hex))

                    val what = "${preset.id}: $aggressor into $code"
                    assertEquals(NationStatus(joinedSide, atWar = true), result.state.nations[neutral], what)
                    assertEquals(
                        listOf(DiplomacyEvent.NationEnteredWar(neutral, joinedSide, WarEntryCause.Attacked(aggressor))),
                        result.events,
                        what,
                    )
                }
            }
        }
    }

    @Test
    fun theSovietUnionEntersInItsTurnWithEachPreset() {
        for ((preset, turn) in listOf(Europe1939Rulesets.classic to 5, Europe1939Rulesets.advanced to 6)) {
            val (before, _) = playUntil(preset, turn - 1)
            val (after, events) = playUntil(preset, turn)

            assertFalse(before.isAtWar(sun), preset.id)
            assertTrue(after.isAtWar(sun), preset.id)
            assertEquals(
                listOf(DiplomacyEvent.NationEnteredWar(sun, Side.USSR, WarEntryCause.Scheduled(turn))),
                events,
                preset.id,
            )
        }
    }

    @Test
    fun theUnitedStatesEntersInTurnEightWithEachPreset() {
        for (preset in Europe1939Rulesets.all) {
            val (before, _) = playUntil(preset, 7)
            val (after, events) = playUntil(preset, 8)

            assertFalse(before.isAtWar(usa), preset.id)
            assertTrue(after.isAtWar(usa), preset.id)
            assertEquals(Side.WESTERN_ALLIES, after.sideOf(usa), preset.id)
            assertEquals(
                DiplomacyEvent.NationEnteredWar(usa, Side.WESTERN_ALLIES, WarEntryCause.Scheduled(8)),
                events.last(),
                preset.id,
            )
        }
    }

    @Test
    fun theSovietUnionInvadedBeforeItsTurnEntersAtOnce() {
        for (preset in Europe1939Rulesets.all) {
            val state = start(preset)
            val hex = map.hexesOf(map.territoriesOf(sun).first().id).first()

            val result = assertIs<ActionResult.Applied>(Diplomacy.entry(context(preset), state, NationId("DEU"), hex))

            assertTrue(result.state.isAtWar(sun), preset.id)
            assertEquals(
                listOf(DiplomacyEvent.NationEnteredWar(sun, Side.USSR, WarEntryCause.Attacked(NationId("DEU")))),
                result.events,
            )
        }
    }

    @Test
    fun theSovietUnionCannotAttackBeforeItsTurn() {
        for (preset in Europe1939Rulesets.all) {
            val result = Diplomacy.aggression(context(preset), start(preset), sun, NationId("FIN"))

            assertEquals(
                DiplomacyRejection.AggressorNotAtWar(sun),
                assertIs<ActionResult.Rejected>(result).reason,
                preset.id,
            )
        }
    }

    @Test
    fun attackingPolandOrYugoslaviaLeavesTheSovietUnionOut() {
        for (preset in Europe1939Rulesets.all) {
            for (code in listOf("POL", "YUG")) {
                val hex = map.hexesOf(map.territoriesOf(NationId(code)).first().id).first()

                val result =
                    assertIs<ActionResult.Applied>(
                        Diplomacy.entry(context(preset), start(preset), NationId("DEU"), hex),
                    )

                assertFalse(result.state.isAtWar(sun), "${preset.id} $code")
                assertEquals(emptyList(), result.events)
            }
        }
    }

    @Test
    fun aNeutralJoinsTheSovietSideWhileTheSovietUnionStaysOut() {
        for (preset in Europe1939Rulesets.all) {
            for (code in listOf("SWE", "TUR")) {
                val neutral = NationId(code)
                val hex = map.hexesOf(map.territoriesOf(neutral).first().id).first()

                val result =
                    assertIs<ActionResult.Applied>(
                        Diplomacy.entry(context(preset), start(preset), NationId("DEU"), hex),
                    )

                assertEquals(NationStatus(Side.USSR, atWar = true), result.state.nations[neutral], "${preset.id} $code")
                assertFalse(result.state.isAtWar(sun), "${preset.id} $code")
                assertTrue(Diplomacy.canAttack(result.state, neutral), "${preset.id} $code")
            }
        }
    }

    @Test
    fun denmarkIsAWesternMinorAtWarFromTheStart() {
        for (preset in Europe1939Rulesets.all) {
            val dnk = NationId("DNK")
            val hex = map.hexesOf(map.territoriesOf(dnk).first().id).first()

            val result =
                assertIs<ActionResult.Applied>(Diplomacy.entry(context(preset), start(preset), NationId("DEU"), hex))

            assertEquals(NationStatus(Side.WESTERN_ALLIES, atWar = true), result.state.nations[dnk], preset.id)
            assertEquals(emptyList(), result.events, preset.id)
        }
    }

    @Test
    fun theUnitedStatesCannotBeAttackedAndReinforcesInWesternTerritories() {
        val preset = Europe1939Rulesets.classic
        val state = start(preset)

        val attack = Diplomacy.aggression(context(preset), state, NationId("DEU"), usa)
        val territories = Diplomacy.alliedTerritories(context(preset), state, usa).map { it.nation.value }.toSet()

        assertEquals(DiplomacyRejection.CannotBeAttacked(usa), assertIs<ActionResult.Rejected>(attack).reason)
        assertEquals(setOf("GBR", "FRA", "NOR", "NLD", "BEL", "GRC", "DNK"), territories)
    }
}

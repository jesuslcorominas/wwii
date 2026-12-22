package com.jesuslcorominas.mesademando.core.combat

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.RngState
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.TurnPosition
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.mesademando.core.ruleset.LoserOutcome
import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import com.jesuslcorominas.mesademando.core.transport.TransportEvent
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Retreat and advance on the real Europe 1939 board with the real advanced preset: a corner of the map,
 * coasts, an encirclement, a carrier, chained stand checks, a neutral border and an advance into an enemy
 * city. The classic preset keeps eliminating every loser.
 */
class Europe1939RetreatTest {
    private val dataDir = File(requireNotNull(System.getProperty("wwii.dataDir")) { "wwii.dataDir is not set" })
    private val map = MapJson.decode(File(dataDir, "maps/europe-1939.json").readText())
    private val catalog = CatalogJson.decode(File(dataDir, "catalogs/europe-1939.json").readText())
    private val setup = SetupJson.decode(File(dataDir, "setup/europe-1939.json").readText(), catalog)

    private val advanced = Europe1939Rulesets.advanced
    private val retreat = advanced.config.combat.loser as LoserOutcome.Retreat

    private fun german(n: Int) = CounterId("DEU-L" + n.toString().padStart(2, '0'))

    private fun french(n: Int) = CounterId("FRA-L" + n.toString().padStart(2, '0'))

    private val frenchFleet = CounterId("FRA-N01")
    private val germanFleet = CounterId("DEU-N01")

    private fun hex(
        q: Int,
        r: Int,
    ) = HexCoord(q, r)

    private fun context(preset: RulesPreset) = GameContext(map, catalog, setup, StandardRuleset(preset.config))

    /** Turn 1, combat phase of the Axis, with only [placed] on the board. */
    private fun state(
        context: GameContext,
        placed: Map<CounterId, HexCoord>,
        seed: Long = 1939,
    ): GameState {
        val start = GameEngine(context).start(seed = 1939)
        return start.copy(
            position = TurnPosition(1, Side.AXIS, StandardRuleset.COMBAT),
            turnOrder = listOf(Side.AXIS, Side.USSR, Side.WESTERN_ALLIES),
            rng = RngState.seeded(seed),
            counters =
                start.counters.mapValues { (id, _) ->
                    placed[id]?.let { CounterLocation.OnMap(it) }
                        ?: CounterLocation.Reserve
                },
        )
    }

    private fun retreat(
        placed: Map<CounterId, HexCoord>,
        losers: List<CounterId>,
        threats: List<HexCoord>,
        faces: ScriptedFaces = ScriptedFaces(),
        prepare: (GameState) -> GameState = { it },
    ): ActionResult.Applied {
        val context = context(advanced)
        val state = prepare(state(context, placed))
        val result = Retreat.apply(context, state, losers, threats, retreat, faces, Combat::eliminate)
        assertTrue(faces.allUsed, "every scripted stand check was thrown")
        return result
    }

    private fun terrain(coord: HexCoord) = map.hex(coord)?.terrain

    @Test
    fun theBoardIsWhatTheTestsExpect() {
        // Morocco's south-west corner: only two neighbours on the board.
        assertEquals(2, hex(-21, 42).neighbors().count { it in map })
        // The tip of Brittany: sea all around but for (-4,25).
        assertEquals(listOf(hex(-4, 25)), hex(-4, 24).neighbors().filter { terrain(it) == Terrain.LAND })
        assertEquals(CityId("paris"), map.hex(hex(-1, 25))?.city?.id)
        assertEquals(NationId("CHE"), map.territoryAt(hex(2, 27))?.nation)
        assertEquals(NationId("CHE"), map.territoryAt(hex(1, 28))?.nation)
    }

    @Test
    fun inTheCornerOfTheMapTheLoserTakesTheOnlySideLeftOrFalls() {
        val corner = hex(-21, 42)
        val open =
            retreat(mapOf(french(1) to corner, german(1) to hex(-20, 42)), listOf(french(1)), listOf(hex(-20, 42)))
        assertEquals(CounterLocation.OnMap(hex(-20, 41)), open.state.locationOf(french(1)))

        val closed =
            retreat(
                mapOf(french(1) to corner, german(1) to hex(-20, 42), german(2) to hex(-20, 41)),
                listOf(french(1)),
                listOf(hex(-20, 42)),
            )
        assertEquals(CounterLocation.Eliminated, closed.state.locationOf(french(1)))
    }

    @Test
    fun onTheCoastALandCounterNeverRetreatsIntoTheSea() {
        // Straight away from (-3,25) is the sea: the army goes up to the tip of Brittany.
        val coast =
            retreat(mapOf(french(1) to hex(-4, 25), german(1) to hex(-3, 25)), listOf(french(1)), listOf(hex(-3, 25)))
        assertEquals(CounterLocation.OnMap(hex(-4, 24)), coast.state.locationOf(french(1)))

        // At the tip, with the enemy on its only land side, there is nowhere to go.
        val tip =
            retreat(mapOf(french(1) to hex(-4, 24), german(1) to hex(-4, 25)), listOf(french(1)), listOf(hex(-4, 25)))
        assertEquals(CounterLocation.Eliminated, tip.state.locationOf(french(1)))
    }

    @Test
    fun aFleetRetreatsBySeaAlongTheCoastWithItsCargo() {
        val result =
            retreat(
                mapOf(frenchFleet to hex(-3, 24), germanFleet to hex(-2, 23)),
                listOf(frenchFleet),
                listOf(hex(-2, 23)),
            ) { it.withCounter(french(1), CounterLocation.Aboard(frenchFleet)) }

        // The best neighbours away from (-2,23) are the coast of Brittany: the fleet takes the open sea.
        assertEquals(CounterLocation.OnMap(hex(-3, 23)), result.state.locationOf(frenchFleet))
        assertEquals(CounterLocation.Aboard(frenchFleet), result.state.locationOf(french(1)))
    }

    @Test
    fun aFleetWithNoSeaLeftSinksWithItsCargo() {
        val result =
            retreat(
                mapOf(frenchFleet to hex(-3, 24), germanFleet to hex(-2, 23), CounterId("DEU-N02") to hex(-3, 23)),
                listOf(frenchFleet),
                listOf(hex(-2, 23)),
            ) { it.withCounter(french(1), CounterLocation.Aboard(frenchFleet)) }

        assertEquals(CounterLocation.Eliminated, result.state.locationOf(french(1)))
        assertTrue(TransportEvent.CargoLost(frenchFleet, listOf(french(1))) in result.events)
    }

    @Test
    fun anEncircledArmyIsEliminated() {
        val centre = hex(0, 26)
        val ring = centre.neighbors().mapIndexed { i, at -> german(i + 1) to at }.toMap()
        val result = retreat(ring + (french(1) to centre), listOf(french(1)), listOf(hex(1, 26)))

        assertEquals(CounterLocation.Eliminated, result.state.locationOf(french(1)))
        assertEquals(listOf(CombatEvent.CounterEliminated(french(1), centre)), result.events)
    }

    @Test
    fun chainedStandChecksThatFailAgainstTheCoastEliminateTheFriends() {
        // (1,24) is boxed in by Germans but for the west: two French armies, then (-2,24) and the sea.
        val placed =
            mapOf(
                french(1) to hex(1, 24),
                french(2) to hex(0, 24),
                french(3) to hex(-1, 24),
                german(1) to hex(2, 24),
                german(2) to hex(2, 23),
                german(3) to hex(1, 23),
                german(4) to hex(0, 25),
                german(5) to hex(1, 25),
            )
        val result = retreat(placed, listOf(french(1)), listOf(hex(2, 24)), ScriptedFaces(9, 9))

        assertEquals(CounterLocation.OnMap(hex(-2, 24)), result.state.locationOf(french(1)))
        assertEquals(CounterLocation.Eliminated, result.state.locationOf(french(2)))
        assertEquals(CounterLocation.Eliminated, result.state.locationOf(french(3)))
        assertEquals(
            listOf(
                CombatEvent.CounterRetreated(french(1), hex(1, 24), hex(-2, 24)),
                CombatEvent.StandCheck(french(2), 9, held = false),
                CombatEvent.CounterEliminated(french(2), hex(0, 24)),
                CombatEvent.StandCheck(french(3), 9, held = false),
                CombatEvent.CounterEliminated(french(3), hex(-1, 24)),
            ),
            result.events,
        )
    }

    @Test
    fun anArmyWhoseOnlyWayOutIsNeutralIsEliminatedAndTheNeutralStaysOut() {
        // (1,27) by the Swiss border: Germans on every French side, Switzerland on the other two.
        val placed =
            mapOf(
                french(1) to hex(1, 27),
                german(1) to hex(0, 27),
                german(2) to hex(2, 26),
                german(3) to hex(1, 26),
                german(4) to hex(0, 28),
            )
        val result = retreat(placed, listOf(french(1)), listOf(hex(0, 27)))

        assertEquals(CounterLocation.Eliminated, result.state.locationOf(french(1)))
        assertEquals(Side.NEUTRAL, result.state.sideOf(NationId("CHE")))
        assertEquals(false, result.state.isAtWar(NationId("CHE")))
    }

    @Test
    fun anAdvanceIntoParisTakesItWhenTheTurnCloses() {
        val context = context(advanced)
        val engine = GameEngine(context)
        val placed = mapOf(german(1) to hex(-1, 24), french(1) to hex(-1, 25))
        val action = GameAction.DeclareCombat(Side.AXIS, listOf(hex(-1, 25)), listOf(german(1)))
        val won =
            (1L..500L).firstNotNullOfOrNull { seed ->
                val result = assertIs<ActionResult.Applied>(engine.apply(state(context, placed, seed), action))
                result.takeIf { result.state.combat.pendingAdvance != null }
            } ?: fail("No seed up to 500 empties Paris")

        var state = won.state
        for (step in listOf(
            GameAction.AdvanceAfterCombat(Side.AXIS, german(1), hex(-1, 25)),
            GameAction.EndPhase(Side.AXIS),
        )) {
            state = assertIs<ActionResult.Applied>(engine.apply(state, step)).state
        }
        // Still French in the end phase: the city changes hands when the side closes its turn.
        assertEquals(NationId("FRA"), state.ownerOf(CityId("paris")))
        state = assertIs<ActionResult.Applied>(engine.apply(state, GameAction.EndPhase(Side.AXIS))).state
        assertEquals(NationId("DEU"), state.ownerOf(CityId("paris")))
    }

    @Test
    fun theClassicPresetStillEliminatesEveryLoserAndNeverRetreats() {
        val context = context(Europe1939Rulesets.classic)
        val engine = GameEngine(context)
        val placed = mapOf(german(1) to hex(-1, 24), french(1) to hex(-1, 25))
        val action = GameAction.DeclareCombat(Side.AXIS, listOf(hex(-1, 25)), listOf(german(1)))
        for (seed in 1L..50L) {
            val result = assertIs<ActionResult.Applied>(engine.apply(state(context, placed, seed), action))
            val winner =
                result.events
                    .filterIsInstance<CombatEvent.CombatResolved>()
                    .single()
                    .winner
            val loser = if (winner == CombatWinner.ATTACKER) french(1) else german(1)

            assertEquals(CounterLocation.Eliminated, result.state.locationOf(loser))
            assertTrue(result.events.none { it is CombatEvent.CounterRetreated || it is CombatEvent.StandCheck })
            assertNull(result.state.combat.pendingAdvance)
            assertIs<ActionResult.Rejected>(
                engine.apply(result.state, GameAction.AdvanceAfterCombat(Side.AXIS, german(1), hex(-1, 25))),
            )
        }
    }
}

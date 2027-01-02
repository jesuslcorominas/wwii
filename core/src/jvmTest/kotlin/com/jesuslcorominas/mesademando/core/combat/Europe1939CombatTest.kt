package com.jesuslcorominas.mesademando.core.combat

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyEvent
import com.jesuslcorominas.mesademando.core.diplomacy.WarEntryCause
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.TurnPosition
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Combat on the real Europe 1939 board with both real presets: one combat of each kind, a mountain, a
 * neutral brought into the war and the preview of the real systems.
 */
class Europe1939CombatTest {
    private val dataDir = File(requireNotNull(System.getProperty("wwii.dataDir")) { "wwii.dataDir is not set" })
    private val map = MapJson.decode(File(dataDir, "maps/europe-1939.json").readText())
    private val catalog = CatalogJson.decode(File(dataDir, "catalogs/europe-1939.json").readText())
    private val setup = SetupJson.decode(File(dataDir, "setup/europe-1939.json").readText(), catalog)

    private val germanArmy = CounterId("DEU-L01")
    private val germanFleet = CounterId("DEU-N01")
    private val germanPlane = CounterId("DEU-A01")
    private val frenchArmy = CounterId("FRA-L01")
    private val frenchPlane = CounterId("FRA-A01")
    private val swissArmy = CounterId("CHE-L01")

    private fun context(preset: RulesPreset) = GameContext(map, catalog, setup, StandardRuleset(preset.config))

    /** Turn 1, combat phase of the Axis, with only [placed] on the board. */
    private fun state(
        context: GameContext,
        placed: Map<CounterId, HexCoord>,
    ): GameState {
        val start = GameEngine(context).start(seed = 1939)
        return start.copy(
            position = TurnPosition(1, Side.AXIS, StandardRuleset.COMBAT),
            turnOrder = listOf(Side.AXIS, Side.USSR, Side.WESTERN_ALLIES),
            counters =
                start.counters.mapValues { (id, _) ->
                    placed[id]?.let { CounterLocation.OnMap(it) }
                        ?: CounterLocation.Reserve
                },
        )
    }

    private fun isClearLand(coord: HexCoord) =
        map.hex(coord)?.let { it.terrain == Terrain.LAND && !it.mountain } == true

    private fun neighbours(coord: HexCoord) = coord.neighbors().filter { it in map }

    /** Two clear land hexes side by side with no river between them. */
    private val landPair: Pair<HexCoord, HexCoord> by lazy {
        map.hexes
            .map { it.coord }
            .filter(::isClearLand)
            .sortedWith(compareBy({ it.q }, { it.r }))
            .firstNotNullOf { a ->
                neighbours(a).firstOrNull { isClearLand(it) && !map.hasRiver(a, it) }?.let { a to it }
            }
    }

    private fun declare(
        targets: List<HexCoord>,
        vararg attackers: String,
    ) = GameAction.DeclareCombat(Side.AXIS, targets, attackers.map(::CounterId))

    private fun play(
        preset: RulesPreset,
        placed: Map<CounterId, HexCoord>,
        action: GameAction.DeclareCombat,
    ): ActionResult.Applied {
        val context = context(preset)
        val state = state(context, placed)
        val preview = assertIs<CombatPreview.Legal>(Combat.preview(context, state, action), preset.id)
        val result = assertIs<ActionResult.Applied>(GameEngine(context).apply(state, action), preset.id)
        val resolved = result.events.filterIsInstance<CombatEvent.CombatResolved>().single()
        assertEquals(preview.battle.kind, resolved.kind, preset.id)
        val total = preview.odds.attackerWins + preview.odds.defenderWins + preview.odds.noEffect
        assertEquals(1.0, total, 1e-9, preset.id)
        return result
    }

    @Test
    fun landAgainstLandOnTheRealBoard() {
        val (from, to) = landPair
        for (preset in Europe1939Rulesets.all) {
            val result = play(preset, mapOf(germanArmy to from, frenchArmy to to), declare(listOf(to), "DEU-L01"))
            assertEquals(setOf(germanArmy, frenchArmy), result.state.combat.fought, preset.id)
        }
    }

    @Test
    fun aFleetAttacksAnArmyOnARealCoast() {
        val (sea, coast) =
            map.hexes
                .filter { it.terrain == Terrain.SEA }
                .sortedWith(compareBy({ it.coord.q }, { it.coord.r }))
                .firstNotNullOf { sea -> neighbours(sea.coord).firstOrNull(::isClearLand)?.let { sea.coord to it } }
        for (preset in Europe1939Rulesets.all) {
            val result = play(preset, mapOf(germanFleet to sea, frenchArmy to coast), declare(listOf(coast), "DEU-N01"))
            assertEquals(
                BattleKind.SURFACE,
                result.events
                    .filterIsInstance<CombatEvent.CombatResolved>()
                    .single()
                    .kind,
            )
        }
    }

    @Test
    fun aircraftFightAircraftAndCombinedAttacksUseTheirFixedFactors() {
        val (from, to) = landPair
        val beside = neighbours(to).first { it != from && it in map }
        for (preset in Europe1939Rulesets.all) {
            play(preset, mapOf(germanPlane to from, frenchPlane to to), declare(listOf(to), "DEU-A01"))

            val combined =
                play(
                    preset,
                    mapOf(germanArmy to from, germanPlane to beside, frenchArmy to to),
                    declare(listOf(to), "DEU-L01", "DEU-A01"),
                )
            assertEquals(
                BattleKind.COMBINED,
                combined.events
                    .filterIsInstance<CombatEvent.CombatResolved>()
                    .single()
                    .kind,
            )
        }
    }

    @Test
    fun aRealMountainHelpsItsDefender() {
        val (peak, foot) =
            map.hexes
                .filter { it.terrain == Terrain.LAND && it.mountain }
                .sortedWith(compareBy({ it.coord.q }, { it.coord.r }))
                .firstNotNullOf { hex ->
                    neighbours(hex.coord).firstOrNull { isClearLand(it) && !map.hasRiver(hex.coord, it) }?.let {
                        hex.coord to
                            it
                    }
                }
        val action = declare(listOf(peak), "DEU-L01")
        val placed = mapOf(germanArmy to foot, frenchArmy to peak)

        val classic = context(Europe1939Rulesets.classic)
        val classicBattle =
            assertIs<CombatPreview.Legal>(
                Combat.preview(classic, state(classic, placed), action),
            ).battle
        assertEquals(2, classicBattle.defenders.single().factor)

        val advanced = context(Europe1939Rulesets.advanced)
        val advancedBattle =
            assertIs<CombatPreview.Legal>(
                Combat.preview(advanced, state(advanced, placed), action),
            ).battle
        assertEquals(5, advancedBattle.defenders.single().factor)
        assertEquals(1, advancedBattle.defenders.single().rollBonus)
    }

    @Test
    fun attackingASwissArmyBringsSwitzerlandIntoTheWar() {
        val (from, to) = landPair
        for (preset in Europe1939Rulesets.all) {
            val result = play(preset, mapOf(germanArmy to from, swissArmy to to), declare(listOf(to), "DEU-L01"))
            val entered = assertIs<DiplomacyEvent.NationEnteredWar>(result.events.first())
            assertEquals(NationId("CHE"), entered.nation)
            assertEquals(WarEntryCause.Attacked(NationId("DEU")), entered.cause)
            assertTrue(result.state.isAtWar(NationId("CHE")), preset.id)
        }
    }
}

package com.jesuslcorominas.mesademando.core.victory

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.NationRole
import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.DrawReason
import com.jesuslcorominas.mesademando.core.game.EngineEvent
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.TurnPosition
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.AfterLastTurn
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrderRule
import com.jesuslcorominas.mesademando.core.setup.TurnPeriod
import com.jesuslcorominas.mesademando.core.setup.YearMonth
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Victory on the real Europe 1939 map, catalog, setup and presets of `data/`. */
class Europe1939VictoryTest {
    private val dataDir = File(requireNotNull(System.getProperty("wwii.dataDir")) { "wwii.dataDir is not set" })
    private val map = MapJson.decode(File(dataDir, "maps/europe-1939.json").readText())
    private val catalog = CatalogJson.decode(File(dataDir, "catalogs/europe-1939.json").readText())
    private val setup = SetupJson.decode(File(dataDir, "setup/europe-1939.json").readText(), catalog)

    private val axis = listOf(Side.AXIS)
    private val allies = listOf(Side.WESTERN_ALLIES, Side.USSR)

    private val deu = NationId("DEU")
    private val gbr = NationId("GBR")
    private val esp = NationId("ESP")

    private val advancedConditions = Europe1939Rulesets.advanced.config.cityVictory.conditions
    private val keyCities = advancedConditions.filterIsInstance<CityVictoryCondition.HoldAll>().single().cities
    private val advancedGoals = advancedConditions.filterIsInstance<CityVictoryCondition.HoldAtLeastAtEnd>()

    private fun context(
        preset: RulesPreset,
        afterLastTurn: AfterLastTurn = AfterLastTurn.DRAW,
    ) = GameContext(map, catalog, setup, StandardRuleset(preset.build(afterLastTurn = afterLastTurn)))

    /** Every city of every territory of [nations]. */
    private fun citiesOf(nations: List<NationId>): List<CityId> =
        nations.flatMap { nation -> map.territoriesOf(nation) }.flatMap { territory ->
            map.hexesOf(territory.id).mapNotNull { map.hex(it)?.city?.id }
        }

    /** [count] land hexes without a city of [territory]. */
    private fun plainHexes(
        territory: String,
        count: Int,
    ): List<HexCoord> = map.hexesOf(TerritoryId(territory)).filter { map.hex(it)?.city == null }.take(count)

    private fun land(
        nation: NationId,
        number: Int,
    ) = CounterId("${nation.value}-L${number.toString().padStart(2, '0')}")

    /** One German and one British counter at home: no side has three times the other. */
    private val balanced: Map<CounterId, HexCoord> =
        mapOf(land(deu, 1) to plainHexes("DEU", 1).single(), land(gbr, 1) to plainHexes("GBR", 1).single())

    /** The end phase of the last side of [turn] (a fixed-order turn), with [placed] and [owners]. */
    private fun lastSideOf(
        context: GameContext,
        turn: Int,
        placed: Map<CounterId, HexCoord> = balanced,
        owners: Map<CityId, NationId> = emptyMap(),
    ): GameState {
        val order =
            assertIs<TurnOrderRule.Fixed>(
                context.ruleset.config.turnOrder
                    .ruleFor(turn),
            ).sides
        val start = GameEngine(context).start(seed = 1945)
        return start.copy(
            position = TurnPosition(turn, order.last(), StandardRuleset.END),
            turnOrder = order,
            counters =
                start.counters.mapValues { (id, _) ->
                    placed[id]?.let { CounterLocation.OnMap(it) }
                        ?: CounterLocation.Reserve
                },
            cityOwners = start.cityOwners + owners,
        )
    }

    /**
     * The objectives of the majority condition of [preset] (if it has one) in neutral hands, but for the
     * German and Italian ones: the majority gives nobody the game and no major is conquered.
     */
    private fun neutralMajority(preset: RulesPreset): Map<CityId, NationId> {
        val axisCities = citiesOf(listOf(deu, NationId("ITA")))
        return preset.config.cityVictory.conditions
            .filterIsInstance<CityVictoryCondition.HoldAtLeastAtEnd>()
            .flatMap { it.cities }
            .filter { it !in axisCities }
            .associateWith { esp }
    }

    private fun endPhase(
        context: GameContext,
        state: GameState,
    ): ActionResult.Applied = assertIs(GameEngine(context).apply(state, GameAction.EndPhase(state.activeSide)))

    @Test
    fun theMajorsOfEachCoalitionComeFromTheCatalogFile() {
        val majors = catalog.nations.filter { it.role == NationRole.MAJOR }.map { it.id.value }

        assertEquals(listOf("DEU", "ITA", "GBR", "FRA", "USA", "SUN"), majors)
        // The United States has no territory on the map: it never has to be conquered.
        assertEquals(emptyList(), map.territoriesOf(NationId("USA")))
    }

    @Test
    fun theAxisSurrendersWhenGermanyAndItalyAreConquered() {
        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            val germanyOnly = lastSideOf(context, 5, owners = citiesOf(listOf(deu)).associateWith { gbr })
            val both = lastSideOf(context, 5, owners = citiesOf(listOf(deu, NationId("ITA"))).associateWith { gbr })

            assertFalse(Victory.hasSurrendered(context, germanyOnly, axis), preset.id)
            assertTrue(Victory.hasSurrendered(context, both, axis), preset.id)
            assertEquals(
                GameResult.Won(allies, VictoryReason.SURRENDER, 5),
                endPhase(context, both).state.result,
                preset.id,
            )
        }
    }

    @Test
    fun theAlliesSurrenderWithoutTheUnitedStates() {
        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            val majors = listOf(gbr, NationId("FRA"), NationId("SUN"))
            val westOnly = lastSideOf(context, 5, owners = citiesOf(listOf(gbr, NationId("FRA"))).associateWith { deu })
            val all = lastSideOf(context, 5, owners = citiesOf(majors).associateWith { deu })

            assertFalse(Victory.hasSurrendered(context, westOnly, allies), preset.id)
            assertTrue(Victory.hasSurrendered(context, all, allies), preset.id)
            assertEquals(
                GameResult.Won(axis, VictoryReason.SURRENDER, 5),
                endPhase(context, all).state.result,
                preset.id,
            )
        }
    }

    @Test
    fun theInitialDeploymentGivesNobodyTheForceRatio() {
        val context = context(Europe1939Rulesets.classic)
        val start = GameEngine(context).start(seed = 1)
        // As if every counter of the initial deployment were already on the board.
        val deployed =
            start.copy(
                counters =
                    start.counters.mapValues { (_, at) ->
                        if (at is CounterLocation.PendingDeployment) CounterLocation.OnMap(HexCoord(0, 0)) else at
                    },
            )
        val axisCounters = Victory.countersInPlay(context, deployed, axis)
        val alliedCounters = Victory.countersInPlay(context, deployed, allies)

        assertTrue(axisCounters > 0 && alliedCounters > 0)
        assertTrue(
            alliedCounters < 3 * axisCounters && axisCounters < 3 * alliedCounters,
            "$axisCounters vs $alliedCounters",
        )
        assertNull(
            Victory.judge(context, deployed.copy(position = TurnPosition(1, Side.WESTERN_ALLIES, StandardRuleset.END))),
        )
    }

    @Test
    fun threeTimesTheCountersWinsWithBothPresets() {
        val placed =
            plainHexes("DEU", 3).mapIndexed { i, hex -> land(deu, i + 1) to hex }.toMap() +
                (land(gbr, 1) to plainHexes("GBR", 1).single())

        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            assertEquals(
                GameResult.Won(axis, VictoryReason.FORCE_RATIO, 5),
                endPhase(context, lastSideOf(context, 5, placed)).state.result,
                preset.id,
            )
        }
    }

    @Test
    fun theKeyCitiesOfTheAdvancedPresetAreObjectivesOnTheMap() {
        for (goal in advancedGoals) {
            assertTrue(goal.cities.containsAll(keyCities))
            assertTrue(goal.cities.all { map.cityHex(it) != null })
        }
    }

    @Test
    fun eachCoalitionWinsTheAdvancedCampaignWithItsGoalAndNotWithOneCityFewer() {
        val context = context(Europe1939Rulesets.advanced)
        val start = lastSideOf(context, 18)
        for ((coalition, taker) in listOf(axis to deu, allies to gbr)) {
            val goal = advancedGoals.single { it.appliesTo(coalition) }
            val (own, others) = goal.cities.partition { start.controllerOf(it) in coalition }
            // The coalition takes objectives of the others that are no key cities until it meets its goal.
            val taken = others.filter { it !in keyCities }.take(goal.minimum - own.size)
            assertTrue(taken.isNotEmpty(), "$coalition starts with its goal met")

            assertEquals(
                GameResult.Won(coalition, VictoryReason.HOLD_CITIES_AT_END, 18),
                endPhase(context, lastSideOf(context, 18, owners = taken.associateWith { taker })).state.result,
            )
            assertEquals(
                GameResult.Drawn(18, DrawReason.CAMPAIGN_OVER),
                endPhase(context, lastSideOf(context, 18, owners = taken.drop(1).associateWith { taker })).state.result,
            )
        }
    }

    @Test
    fun aCoalitionWithNineCapitalsWinsTheClassicCampaign() {
        val context = context(Europe1939Rulesets.classic)
        val capitals =
            Europe1939Rulesets.classic.config.cityVictory.conditions
                .filterIsInstance<CityVictoryCondition.HoldAtLeastAtEnd>()
                .single()
                .cities
        val start = lastSideOf(context, 18)
        val axisNow = capitals.count { start.controllerOf(it) == Side.AXIS }
        val taken =
            capitals
                .filter { start.controllerOf(it) != Side.AXIS && it != CityId("london") }
                .take(9 - axisNow)
                .associateWith { deu }

        // Before the last turn the capitals give nothing.
        assertNull(endPhase(context, lastSideOf(context, 17, owners = taken)).state.result)
        assertEquals(
            GameResult.Won(axis, VictoryReason.HOLD_CITIES_AT_END, 18),
            endPhase(context, lastSideOf(context, 18, owners = taken)).state.result,
        )
    }

    @Test
    fun holdingTheKeyCitiesWinsOnlyWithTheAdvancedPreset() {
        val owners = keyCities.associateWith { deu }

        val advanced = context(Europe1939Rulesets.advanced)
        assertEquals(
            GameResult.Won(axis, VictoryReason.HOLD_ALL_CITIES, 5),
            endPhase(advanced, lastSideOf(advanced, 5, owners = owners)).state.result,
        )
        // Without one of them, in the hands of its owner, nobody wins.
        val start = lastSideOf(advanced, 5)
        val missing = keyCities.first { start.controllerOf(it) in allies }
        assertNull(endPhase(advanced, lastSideOf(advanced, 5, owners = owners - missing)).state.result)

        val classic = context(Europe1939Rulesets.classic)
        assertNull(endPhase(classic, lastSideOf(classic, 5, owners = owners)).state.result)
    }

    @Test
    fun theInitialObjectivesGiveADrawAndTheGoalsOnlyCountInTheLastTurn() {
        val context = context(Europe1939Rulesets.advanced)
        val start = lastSideOf(context, 18)
        assertEquals(GameResult.Drawn(18, DrawReason.CAMPAIGN_OVER), endPhase(context, start).state.result)

        // The allies take one objective: nothing in turn 17, the game in turn 18.
        val objectives = Victory.objectiveCities(context, start)
        val taken = objectives.first { start.controllerOf(it) == Side.AXIS && it !in keyCities }
        val owners = mapOf(taken to gbr)
        assertNull(endPhase(context, lastSideOf(context, 17, owners = owners)).state.result)
        val turn18 = endPhase(context, lastSideOf(context, 18, owners = owners)).state
        assertEquals(GameResult.Won(allies, VictoryReason.HOLD_CITIES_AT_END, 18), turn18.result)

        // The breakdown: each allied side with its objectives (by the nation of their territory) and counters.
        fun initialSideOf(city: CityId) = catalog.nation(map.territoryAt(map.cityHex(city)!!)!!.nation)!!.initialSide
        assertEquals(
            listOf(
                SideShare(Side.WESTERN_ALLIES, objectives.count { initialSideOf(it) == Side.WESTERN_ALLIES } + 1, 1),
                SideShare(Side.USSR, objectives.count { initialSideOf(it) == Side.USSR }, 0),
            ),
            Victory.breakdown(context, turn18),
        )
    }

    @Test
    fun byDefaultBothPresetsEndTheCampaignInADraw() {
        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            assertEquals(AfterLastTurn.DRAW, preset.config.victory.afterLastTurn, preset.id)
            // Neutral hands for the objectives, so the majority gives nobody the game.
            val owners = neutralMajority(preset)

            val result = endPhase(context, lastSideOf(context, 18, owners = owners))

            val draw = GameResult.Drawn(18, DrawReason.CAMPAIGN_OVER)
            assertEquals(draw, result.state.result, preset.id)
            assertEquals(EngineEvent.GameEnded(draw), result.events.last(), preset.id)
        }
    }

    @Test
    fun keepPlayingGoesBeyondTurnEighteenWithBothPresets() {
        val calendar = requireNotNull(setup.calendar)
        assertEquals(TurnPeriod(YearMonth(1945, 9), YearMonth(1945, 12)), calendar.periodOf(19))
        assertEquals(TurnPeriod(YearMonth(1946, 1), YearMonth(1946, 4)), calendar.periodOf(20))

        for (preset in Europe1939Rulesets.all) {
            val context = context(preset, AfterLastTurn.KEEP_PLAYING)
            val engine = GameEngine(context)
            val owners = neutralMajority(preset)

            val first = endPhase(context, lastSideOf(context, 18, owners = owners))
            val lastOrder = assertIs<TurnOrderRule.Fixed>(preset.config.turnOrder.ruleFor(18)).sides
            assertEquals(
                EngineEvent.TurnStarted(19, lastOrder),
                first.events.filterIsInstance<EngineEvent.TurnStarted>().single(),
                preset.id,
            )

            // Turn 19 is played whole and turn 20 starts with the same order, without a result.
            var state = first.state
            while (state.turn ==
                19
            ) {
                state =
                    assertIs<ActionResult.Applied>(engine.apply(state, GameAction.EndPhase(state.activeSide))).state
            }
            assertEquals(TurnPosition(20, lastOrder.first(), StandardRuleset.REINFORCEMENTS), state.position, preset.id)
            assertNull(state.result, preset.id)
            assertTrue(state.nations.getValue(NationId("USA")).atWar, preset.id)
        }
    }
}

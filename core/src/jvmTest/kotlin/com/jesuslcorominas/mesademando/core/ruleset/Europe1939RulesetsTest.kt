package com.jesuslcorominas.mesademando.core.ruleset

import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.catalog.NationRole
import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.CityKind
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.json.RulesJson
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * The real presets in `data/rulesets/`: every value that differs between them, checked preset by preset
 * against the table of docs/reglamento.md, and their fit with the real map, catalog and setup.
 */
class Europe1939RulesetsTest {
    private data class Expected(
        val name: String,
        val combatFactors: List<Int>,
        val system: CombatSystem,
        val combined: List<Int?>,
        val riverDefenseBonus: Int,
        val multipleZones: MultipleZonesRule,
        val loser: LoserOutcome,
        val mountain: MountainRules,
        val passOver: PassOverRule,
        val navalCapacity: Int,
        val embarkCost: EmbarkCost,
        val straitBridge: StraitBridge?,
        val ordersByTurn: Map<Int, List<Side>>,
        val initiativeTurns: Set<Int>,
        val cityCapture: CityCaptureRule,
        val cityConditions: Int,
        val specials: SpecialSelection,
        val ussrEntry: Int,
    )

    private val expected =
        mapOf(
            Europe1939Rulesets.CLASSIC to
                Expected(
                    name = "Clásico",
                    combatFactors = listOf(1, 1, 1),
                    system = CombatSystem.ScaledDie(listOf(2, 3, 3, 4, 4, 5), 2),
                    combined = listOf(3, 2, 2, null),
                    riverDefenseBonus = 0,
                    multipleZones = MultipleZonesRule.CHOOSE_ONE,
                    loser = LoserOutcome.Eliminated,
                    mountain = MountainRules(MountainMovement.PenaltyWhenCrossed(1), MountainDefense.MultiplyFactor(2)),
                    passOver = PassOverRule.Never,
                    navalCapacity = 1,
                    embarkCost = EmbarkCost.Points(1, 1),
                    straitBridge = null,
                    ordersByTurn = (1..18).associateWith { AXIS_FIRST },
                    initiativeTurns = emptySet(),
                    cityCapture = CityCaptureRule.OCCUPIED_OR_ENCIRCLED,
                    cityConditions = 1,
                    specials = SpecialSelection.None,
                    ussrEntry = 5,
                ),
            Europe1939Rulesets.ADVANCED to
                Expected(
                    name = "Avanzado",
                    combatFactors = listOf(5, 6, 5),
                    system = CombatSystem.UnitRolls((0..9).toList()),
                    combined = listOf(7, 5, 6, 8),
                    riverDefenseBonus = 1,
                    multipleZones = MultipleZonesRule.ALL_ENGAGED,
                    loser = LoserOutcome.Retreat(winnerMayAdvance = true, friendlyStandCheck = true),
                    mountain = MountainRules(MountainMovement.CostPerHex(2), MountainDefense.AddToRoll(1)),
                    passOver = PassOverRule.OwnSurface(1),
                    navalCapacity = 2,
                    embarkCost = EmbarkCost.WholeMovement,
                    straitBridge = StraitBridge(2, 1),
                    ordersByTurn = (1..18).associateWith { if (it >= 13) USSR_FIRST else AXIS_FIRST },
                    initiativeTurns = (8..12).toSet(),
                    cityCapture = CityCaptureRule.OCCUPIED_AT_END_OF_TURN,
                    cityConditions = 3,
                    specials = SpecialSelection.All,
                    ussrEntry = 6,
                ),
        )

    @Test
    fun everyPresetHasItsExpectedValues() {
        assertEquals(expected.keys, Europe1939Rulesets.all.map { it.id }.toSet())
        for (preset in Europe1939Rulesets.all) {
            val e = expected.getValue(preset.id)
            val config = preset.config
            val c = config.combat
            assertEquals(e.name, preset.name)
            assertEquals(e.combatFactors, CounterType.entries.map(c::factorOf), "${preset.id} combat factors")
            assertEquals(e.system, c.system, "${preset.id} combat system")
            val combined = c.combinedAttack
            assertEquals(
                e.combined,
                listOf(
                    combined.attackerFactor,
                    combined.defenderFactor,
                    combined.navalDefenderFactor,
                    combined.bothAttackersLostFrom,
                ),
                "${preset.id} combined attack",
            )
            assertFalse(combined.allowedAgainstMountain, "${preset.id} combined attack against mountain")
            assertEquals(e.riverDefenseBonus, c.riverDefenseBonus, "${preset.id} river bonus")
            assertEquals(e.multipleZones, c.multipleZones, "${preset.id} multiple zones")
            assertEquals(e.loser, c.loser, "${preset.id} loser")
            assertEquals(e.mountain, config.mountain, "${preset.id} mountain")
            assertEquals(e.passOver, config.passOver, "${preset.id} pass over")
            assertEquals(e.navalCapacity, config.transport.navalCapacity, "${preset.id} naval capacity")
            assertEquals(1, config.transport.airCapacity, "${preset.id} air capacity")
            assertEquals(e.embarkCost, config.transport.embarkCost, "${preset.id} embark cost")
            assertEquals(e.straitBridge, config.transport.straitBridge, "${preset.id} strait bridge")
            for ((turn, order) in e.ordersByTurn) {
                val rule = config.turnOrder.ruleFor(turn)
                assertEquals(order, rule.sides, "${preset.id} order of turn $turn")
                assertEquals(
                    turn in e.initiativeTurns,
                    rule is TurnOrderRule.Initiative,
                    "${preset.id} initiative in $turn",
                )
                if (rule is TurnOrderRule.Initiative) {
                    assertEquals((1..6).toList(), rule.faces, "${preset.id} initiative die")
                    assertEquals(InitiativeTieBreak.REVERSE_PREVIOUS_ORDER, rule.tieBreak)
                }
            }
            assertEquals(e.cityCapture, config.cityCapture, "${preset.id} city capture")
            assertEquals(e.cityConditions, config.cityVictory.conditions.size, "${preset.id} city conditions")
            assertEquals(e.specials, config.specials, "${preset.id} specials")
            assertEquals(e.ussrEntry, config.warEntry.earliestTurnOf(NationId("SUN")), "${preset.id} USSR entry")
            assertEquals(
                listOf(DelayedEntry(NationId("SUN"), e.ussrEntry, true), DelayedEntry(NationId("USA"), 8, false)),
                config.warEntry.delayed,
                "${preset.id} war entry",
            )
        }
    }

    @Test
    fun onlyTheClassicCombatEliminatesTheLoser() {
        assertTrue(Europe1939Rulesets.classic.config.combat.eliminatesLoser)
        assertFalse(Europe1939Rulesets.advanced.config.combat.eliminatesLoser)
    }

    @Test
    fun presetsShareMovementAndVictory() {
        for (preset in Europe1939Rulesets.all) {
            val config = preset.config
            assertEquals(listOf(5, 8, 12), CounterType.entries.map(config.movement::factorOf), "${preset.id} movement")
            assertEquals(1, config.movement.riverCrossingCost)
            assertEquals(VictoryRules(3, AfterLastTurn.DRAW), config.victory, "${preset.id} draws by default")
        }
    }

    @Test
    fun everyBlockDiffersBetweenThePresets() {
        val (classic, advanced) = Europe1939Rulesets.all
        for (block in RuleBlock.entries) {
            assertNotEquals(block.valueIn(classic.config), block.valueIn(advanced.config), "$block")
        }
    }

    @Test
    fun advancedCityVictoryUsesTheObjectiveCities() {
        val (holdAll, alliedGoal, axisGoal) = Europe1939Rulesets.advanced.config.cityVictory.conditions
        assertEquals(8, (holdAll as CityVictoryCondition.HoldAll).cities.size)
        alliedGoal as CityVictoryCondition.HoldAtLeastAtEnd
        axisGoal as CityVictoryCondition.HoldAtLeastAtEnd
        assertEquals(33, alliedGoal.cities.size)
        assertTrue(alliedGoal.cities.containsAll(holdAll.cities))
        // One goal for each coalition over the same objectives.
        assertEquals(alliedGoal.cities, axisGoal.cities)
        assertEquals(23, alliedGoal.minimum)
        assertEquals(setOf(Side.WESTERN_ALLIES, Side.USSR), alliedGoal.sides)
        assertEquals(12, axisGoal.minimum)
        assertEquals(setOf(Side.AXIS), axisGoal.sides)
    }

    /** The rules of docs/diseno-ciudades-objetivo.md that the data can tell. */
    @Test
    fun advancedObjectiveCitiesFollowTheirDesign() {
        val dataDir = File(requireNotNull(System.getProperty("wwii.dataDir")))
        val map = MapJson.decode(File(dataDir, "maps/europe-1939.json").readText())
        val catalog = CatalogJson.decode(File(dataDir, "catalogs/europe-1939.json").readText())
        val (holdAll, alliedGoal, axisGoal) = Europe1939Rulesets.advanced.config.cityVictory.conditions
        val cities = alliedGoal.cities
        val hexes = cities.associateWith { requireNotNull(map.cityHex(it)) { "$it is not on the map" } }

        fun nationOf(city: CityId) =
            requireNotNull(catalog.nation(requireNotNull(map.territoryAt(hexes.getValue(city))).nation))

        fun startsAxis(city: CityId) = nationOf(city).initialSide == Side.AXIS

        assertEquals(emptyList(), cities.filter { nationOf(it).initialSide == Side.NEUTRAL }, "neutral cities")
        val neighbours =
            cities.flatMap { a -> cities.filter { b -> hexes.getValue(a).distanceTo(hexes.getValue(b)) == 1 } }
        assertEquals(emptyList(), neighbours, "objectives next to each other")
        val minors = cities.map(::nationOf).filter { it.role == NationRole.MINOR }.map { it.id }
        assertEquals(minors.distinct(), minors, "more than one city of a minor nation")

        // Each coalition needs one more than it starts with, and both start with as many key cities.
        val axisStart = cities.count(::startsAxis)
        assertEquals(axisStart + 1, (axisGoal as CityVictoryCondition.HoldAtLeastAtEnd).minimum)
        assertEquals(cities.size - axisStart + 1, (alliedGoal as CityVictoryCondition.HoldAtLeastAtEnd).minimum)
        assertEquals(holdAll.cities.size, 2 * holdAll.cities.count(::startsAxis))
    }

    @Test
    fun classicCityVictoryIsTheMajorityOfTheNationalCapitals() {
        val dataDir = File(requireNotNull(System.getProperty("wwii.dataDir")))
        val map = MapJson.decode(File(dataDir, "maps/europe-1939.json").readText())
        val capitals =
            map.hexes
                .mapNotNull { hex -> hex.city?.takeIf { it.kind == CityKind.NATIONAL_CAPITAL }?.id }
                .toSet()

        val majority =
            Europe1939Rulesets.classic.config.cityVictory.conditions
                .single() as CityVictoryCondition.HoldAtLeastAtEnd
        // The same cities the AI takes as objectives when the rules name none: its play does not change.
        assertEquals(capitals, majority.cities.toSet())
        assertEquals(22, majority.cities.size)
        assertEquals(9, majority.minimum)
        assertEquals(null, majority.sides)
    }

    @Test
    fun presetsFitTheRealMapCatalogAndSetup() {
        val dataDir = File(requireNotNull(System.getProperty("wwii.dataDir")))
        val map = MapJson.decode(File(dataDir, "maps/europe-1939.json").readText())
        val catalog = CatalogJson.decode(File(dataDir, "catalogs/europe-1939.json").readText())
        val setup = SetupJson.decode(File(dataDir, "setup/europe-1939.json").readText(), catalog)

        for (preset in Europe1939Rulesets.all) {
            assertEquals(emptyList(), RulesContextValidator.validate(preset.config, catalog, map, setup), preset.id)
        }
    }

    @Test
    fun theFilesRoundTrip() {
        for (preset in Europe1939Rulesets.all) {
            assertEquals(preset, RulesJson.decode(RulesJson.encode(preset, prettyPrint = true)), preset.id)
        }
    }

    @Test
    fun describeTellsThePresetsApart() {
        val presets = Europe1939Rulesets.all
        for (preset in presets) {
            assertEquals(preset.id, RulesDescription.of(preset.config, presets).label)
        }
        val mixed = Europe1939Rulesets.classic.build(mapOf(RuleBlock.TRANSPORT to Europe1939Rulesets.advanced))
        assertEquals("europe-1939-classic+transport:europe-1939-advanced", RulesDescription.of(mixed, presets).label)
    }

    private companion object {
        val AXIS_FIRST = listOf(Side.AXIS, Side.USSR, Side.WESTERN_ALLIES)
        val USSR_FIRST = listOf(Side.USSR, Side.WESTERN_ALLIES, Side.AXIS)
    }
}

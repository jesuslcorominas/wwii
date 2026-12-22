package com.jesuslcorominas.mesademando.core.combat

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyEvent
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyRejection
import com.jesuslcorominas.mesademando.core.diplomacy.WarEntryCause
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.EngineEvent
import com.jesuslcorominas.mesademando.core.game.EngineRejection
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.ReplayResult
import com.jesuslcorominas.mesademando.core.game.RngState
import com.jesuslcorominas.mesademando.core.game.SavedGame
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.TurnPosition
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.MovementLog
import com.jesuslcorominas.mesademando.core.movement.MovementWorld
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.AA
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.BB
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.NN
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.RR
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.MultipleZonesRule
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import com.jesuslcorominas.mesademando.core.transport.TransportEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Combat through the engine on the movement test board (see [MovementWorld]): `classic` rules throw a
 * scaled die (two against two, losers eliminated, choose one zone), `unit` rules throw one die per counter
 * (no limit, river and mountain bonus, losers stay in place for now, every zone engaged).
 */
class CombatTest {
    private val classic = MovementWorld.classic
    private val unit: RulesConfig =
        classic.copy(
            combat = TestRulesets.unitRolls().config.combat,
            mountain = TestRulesets.unitRolls().config.mountain,
        )

    private val aaLand1 = MovementWorld.counter(AA, 'L', 1)
    private val aaLand2 = MovementWorld.counter(AA, 'L', 2)
    private val aaLand3 = MovementWorld.counter(AA, 'L', 3)
    private val aaNaval = MovementWorld.counter(AA, 'N', 1)
    private val aaAir = MovementWorld.counter(AA, 'A', 1)
    private val bbLand1 = MovementWorld.counter(BB, 'L', 1)
    private val bbLand2 = MovementWorld.counter(BB, 'L', 2)
    private val bbLand3 = MovementWorld.counter(BB, 'L', 3)
    private val bbNaval = MovementWorld.counter(BB, 'N', 1)
    private val bbAir = MovementWorld.counter(BB, 'A', 1)
    private val rrLand = MovementWorld.counter(RR, 'L', 1)
    private val nnLand = MovementWorld.counter(NN, 'L', 1)

    private fun hex(
        q: Int,
        r: Int,
    ) = HexCoord(q, r)

    private class World(
        val context: GameContext,
        val state: GameState,
    ) {
        val engine = GameEngine(context)

        fun apply(action: GameAction) = engine.apply(state, action)
    }

    private fun world(
        placed: Map<CounterId, HexCoord>,
        rules: RulesConfig = classic,
        side: Side = Side.AXIS,
        seed: Long = 1,
        mustAttack: Map<CounterId, List<HexCoord>> = emptyMap(),
    ): World {
        val context = MovementWorld.context(rules)
        val state =
            MovementWorld.state(context, placed, side).copy(
                position = TurnPosition(1, side, StandardRuleset.COMBAT),
                rng = RngState.seeded(seed),
                movement = MovementLog(moved = mustAttack.keys, mustAttack = mustAttack),
            )
        return World(context, state)
    }

    private fun attack(
        targets: List<HexCoord>,
        first: CounterId,
        second: CounterId? = null,
        third: CounterId? = null,
        side: Side = Side.AXIS,
    ) = GameAction.DeclareCombat(side, targets, listOfNotNull(first, second, third))

    private fun applied(result: ActionResult) = assertIs<ActionResult.Applied>(result)

    private fun rejected(result: ActionResult) = assertIs<ActionResult.Rejected>(result).reason

    private fun ActionResult.Applied.resolved() = events.filterIsInstance<CombatEvent.CombatResolved>().single()

    /** The first seed from 1 whose combat ends as [wanted] says: the dice stay fixed, the case is chosen. */
    private fun seedWhere(
        placed: Map<CounterId, HexCoord>,
        rules: RulesConfig,
        action: GameAction,
        wanted: (ActionResult.Applied) -> Boolean,
    ): ActionResult.Applied {
        for (seed in 1L..500L) {
            val result = applied(world(placed, rules, seed = seed).apply(action))
            if (wanted(result)) return result
        }
        fail("No seed up to 500 gives the wanted combat")
    }

    @Test
    fun aSunkCarrierTakesItsCargoWithIt() {
        val placed = mapOf(aaNaval to hex(5, 3), bbNaval to hex(6, 3))
        val action = attack(listOf(hex(6, 3)), aaNaval)
        // Both combat systems: the scaled die (classic) and one roll per counter (advanced).
        for (rules in listOf(classic, unit)) {
            val result =
                (1L..500L)
                    .asSequence()
                    .map { seed ->
                        val plain = world(placed, rules, seed = seed)
                        val loaded = plain.state.withCounter(bbLand1, CounterLocation.Aboard(bbNaval))
                        applied(World(plain.context, loaded).apply(action))
                    }.firstOrNull { it.state.locationOf(bbNaval) == CounterLocation.Eliminated }
                    ?: fail("No seed up to 500 sinks the carrier")

            assertEquals(CounterLocation.Eliminated, result.state.locationOf(bbLand1))
            val eliminated = result.events.indexOf(CombatEvent.CounterEliminated(bbNaval, hex(6, 3)))
            assertEquals(TransportEvent.CargoLost(bbNaval, listOf(bbLand1)), result.events[eliminated + 1])
        }
    }

    // Phase, participants and once per turn

    @Test
    fun combatsAreOnlyDeclaredInTheCombatPhase() {
        val world = world(mapOf(aaLand1 to hex(4, 0), bbLand1 to hex(5, 0)))
        val inMovement = world.state.copy(position = TurnPosition(1, Side.AXIS, StandardRuleset.MOVEMENT))

        assertEquals(
            CombatRejection.NotCombatPhase("movement"),
            rejected(world.engine.apply(inMovement, attack(listOf(hex(5, 0)), aaLand1))),
        )
    }

    @Test
    fun theEngineChecksTheTargets() {
        val world = world(mapOf(aaLand1 to hex(4, 0), bbLand1 to hex(5, 0)))

        assertEquals(EngineRejection.NoTargets, rejected(world.apply(attack(emptyList(), aaLand1))))
        assertEquals(
            EngineRejection.RepeatedHex(hex(5, 0)),
            rejected(world.apply(attack(listOf(hex(5, 0), hex(5, 0)), aaLand1))),
        )
    }

    @Test
    fun attackersMustBeOnTheBoardAndTargetsMustHoldCounters() {
        val world = world(mapOf(aaLand1 to hex(4, 0), bbLand1 to hex(5, 0)))

        assertEquals(CombatRejection.NotOnMap(aaLand2), rejected(world.apply(attack(listOf(hex(5, 0)), aaLand2))))
        assertEquals(CombatRejection.EmptyTarget(hex(5, 1)), rejected(world.apply(attack(listOf(hex(5, 1)), aaLand1))))
    }

    @Test
    fun classicLoserIsEliminatedAndBothSidesHaveFought() {
        val result =
            applied(world(mapOf(aaLand1 to hex(4, 0), bbLand1 to hex(5, 0))).apply(attack(listOf(hex(5, 0)), aaLand1)))
        val resolved = result.resolved()
        val loser = if (resolved.winner == CombatWinner.ATTACKER) bbLand1 else aaLand1
        val loserHex = if (loser == bbLand1) hex(5, 0) else hex(4, 0)

        assertEquals(BattleKind.SURFACE, resolved.kind)
        assertEquals(CounterLocation.Eliminated, result.state.locationOf(loser))
        assertEquals(setOf(aaLand1, bbLand1), result.state.combat.fought)
        // Order: the combat, then each counter that falls, then the dice the engine reports.
        assertEquals(CombatEvent.CounterEliminated(loser, loserHex), result.events[1])
        assertIs<EngineEvent.DiceRolled>(result.events.last())
    }

    @Test
    fun classicTieIsThrownAgainWithTheGameDice() {
        val placed = mapOf(aaLand1 to hex(4, 0), bbLand1 to hex(5, 0))
        val result = seedWhere(placed, classic, attack(listOf(hex(5, 0)), aaLand1)) { it.resolved().rounds.size > 1 }
        val dice =
            result.events
                .filterIsInstance<EngineEvent.DiceRolled>()
                .single()
                .rolls

        assertEquals(2 * result.resolved().rounds.size, dice.size)
        assertTrue(dice.all { it.sides == 6 })
    }

    @Test
    fun eachCounterFightsOncePerTurnAttackingOrDefending() {
        val placed = mapOf(aaLand1 to hex(4, 0), aaLand2 to hex(4, 1), bbLand1 to hex(5, 0))
        // Unit rolls: a tie leaves both standing.
        val tie = seedWhere(placed, unit, attack(listOf(hex(5, 0)), aaLand1)) { it.resolved().winner == null }
        val world = World(MovementWorld.context(unit), tie.state)

        assertEquals(CombatRejection.AlreadyFought(aaLand1), rejected(world.apply(attack(listOf(hex(5, 0)), aaLand1))))
        assertEquals(CombatRejection.AlreadyFought(bbLand1), rejected(world.apply(attack(listOf(hex(5, 0)), aaLand2))))
    }

    // Who fights what

    @Test
    fun classicIsTwoAgainstTwoEveryoneNextToEveryone() {
        val placed =
            mapOf(
                aaLand1 to hex(4, 1),
                aaLand2 to hex(6, 0),
                aaLand3 to hex(4, 0),
                bbLand1 to hex(5, 0),
                bbLand2 to hex(5, 1),
            )
        val world = world(placed)
        val both = listOf(hex(5, 0), hex(5, 1))

        applied(world.apply(attack(both, aaLand1, aaLand2)))
        assertEquals(
            CombatRejection.TooManyCounters(2, 3),
            rejected(world.apply(attack(both, aaLand1, aaLand2, aaLand3))),
        )
        // (4, 0) does not touch (5, 1).
        assertEquals(CombatRejection.NotAdjacent(aaLand3, hex(5, 1)), rejected(world.apply(attack(both, aaLand3))))
    }

    @Test
    fun unitRollsOnlyWantEveryoneToTouchSomeone() {
        val placed =
            mapOf(
                aaLand1 to hex(4, 1),
                aaLand2 to hex(6, 0),
                aaLand3 to hex(4, 0),
                bbLand1 to hex(5, 0),
                bbLand2 to hex(5, 1),
            )
        val world = world(placed, unit)

        assertEquals(
            3,
            applied(
                world.apply(attack(listOf(hex(5, 0), hex(5, 1)), aaLand1, aaLand2, aaLand3)),
            ).resolved().attackers.size,
        )
        assertEquals(
            CombatRejection.NotAdjacent(aaLand1, null),
            rejected(
                world(
                    mapOf(aaLand1 to hex(2, 2), bbLand1 to hex(5, 0)),
                    unit,
                ).apply(attack(listOf(hex(5, 0)), aaLand1)),
            ),
        )
    }

    @Test
    fun shipsFightLandCountersOnTheCoastAndAircraftFightAircraft() {
        val naval = world(mapOf(aaNaval to hex(5, 3), bbLand1 to hex(5, 2)))
        assertEquals(BattleKind.SURFACE, applied(naval.apply(attack(listOf(hex(5, 2)), aaNaval))).resolved().kind)

        val air = world(mapOf(aaAir to hex(4, 2), bbAir to hex(5, 2)))
        assertEquals(BattleKind.AIR, applied(air.apply(attack(listOf(hex(5, 2)), aaAir))).resolved().kind)

        val mixed = world(mapOf(aaAir to hex(4, 2), bbLand1 to hex(5, 2)))
        assertEquals(CombatRejection.MixedTypes, rejected(mixed.apply(attack(listOf(hex(5, 2)), aaAir))))
    }

    @Test
    fun combinedAttackIsOneSurfaceAndOneAircraftAgainstOneCounter() {
        val world = world(mapOf(aaLand1 to hex(4, 1), aaAir to hex(4, 0), bbLand1 to hex(5, 0), bbLand2 to hex(5, 1)))

        assertEquals(
            BattleKind.COMBINED,
            applied(world.apply(attack(listOf(hex(5, 0)), aaLand1, aaAir))).resolved().kind,
        )
        assertEquals(
            CombatRejection.MixedTypes,
            rejected(world.apply(attack(listOf(hex(5, 0), hex(5, 1)), aaLand1, aaAir))),
        )
        val preview =
            assertIs<CombatPreview.Legal>(
                Combat.preview(world.context, world.state, attack(listOf(hex(5, 0)), aaLand1, aaAir)),
            )
        assertEquals(listOf(3, 3), preview.battle.attackers.map { it.factor })
        assertEquals(
            2,
            preview.battle.defenders
                .single()
                .factor,
        )
    }

    @Test
    fun combinedAttackCannotTargetAMountain() {
        // (6, 2) is a mountain.
        val world = world(mapOf(aaLand1 to hex(5, 2), aaAir to hex(6, 1), bbLand1 to hex(6, 2)))

        assertEquals(
            CombatRejection.CombinedAgainstMountain(hex(6, 2)),
            rejected(world.apply(attack(listOf(hex(6, 2)), aaLand1, aaAir))),
        )
    }

    @Test
    fun combinedAttackAgainstAMountainWhenTheRulesAllowItAddsTheMountainToTheFixedFactor() {
        // (6, 2) is a mountain.
        val allowed =
            classic.copy(
                combat =
                    classic.combat.copy(
                        combinedAttack = classic.combat.combinedAttack.copy(allowedAgainstMountain = true),
                    ),
            )
        val world = world(mapOf(aaLand1 to hex(5, 2), aaAir to hex(6, 1), bbLand1 to hex(6, 2)), allowed)
        val action = attack(listOf(hex(6, 2)), aaLand1, aaAir)

        val defender =
            assertIs<CombatPreview.Legal>(Combat.preview(world.context, world.state, action))
                .battle.defenders
                .single()
        // The fixed factor of the combined attack, doubled by the mountain; losses compare with the fixed one.
        assertEquals(4, defender.factor)
        assertEquals(2, defender.lossFactor)
        assertEquals(BattleKind.COMBINED, applied(world.apply(action)).resolved().kind)
    }

    @Test
    fun combinedAttackAcrossARiverKeepsTheRiverBonus() {
        // The river runs between (1, 0) and (2, 0); the aircraft does not cross it, only the surface attacker.
        val world = world(mapOf(aaLand1 to hex(1, 0), aaAir to hex(2, 1), bbLand1 to hex(2, 0)), unit)

        val defender =
            assertIs<CombatPreview.Legal>(
                Combat.preview(world.context, world.state, attack(listOf(hex(2, 0)), aaLand1, aaAir)),
            ).battle.defenders
                .single()
        assertEquals(unit.combat.combinedAttack.defenderFactor, defender.factor)
        assertEquals(unit.combat.riverDefenseBonus, defender.rollBonus)
    }

    // Modifiers

    @Test
    fun mountainDoublesTheClassicDefenderAndAddsToTheUnitRoll() {
        val placed = mapOf(aaLand1 to hex(5, 2), bbLand1 to hex(6, 2))
        val action = attack(listOf(hex(6, 2)), aaLand1)

        val scaled = assertIs<CombatPreview.Legal>(world(placed).let { Combat.preview(it.context, it.state, action) })
        assertEquals(
            2,
            scaled.battle.defenders
                .single()
                .factor,
        )
        assertEquals(
            1,
            scaled.battle.defenders
                .single()
                .lossFactor,
        )

        val rolls =
            assertIs<CombatPreview.Legal>(world(placed, unit).let { Combat.preview(it.context, it.state, action) })
        assertEquals(
            5,
            rolls.battle.defenders
                .single()
                .factor,
        )
        assertEquals(
            1,
            rolls.battle.defenders
                .single()
                .rollBonus,
        )
    }

    @Test
    fun riverHelpsTheDefenderOnlyAgainstEveryAttackerAcrossIt() {
        // The river runs between (1, 0) and (2, 0).
        val across = world(mapOf(aaLand1 to hex(1, 0), bbLand1 to hex(2, 0)), unit)
        val acrossPreview =
            assertIs<CombatPreview.Legal>(
                Combat.preview(across.context, across.state, attack(listOf(hex(2, 0)), aaLand1)),
            )
        assertEquals(
            1,
            acrossPreview.battle.defenders
                .single()
                .rollBonus,
        )

        val flank = world(mapOf(aaLand1 to hex(1, 0), aaLand2 to hex(2, 1), bbLand1 to hex(2, 0)), unit)
        val flankPreview =
            assertIs<CombatPreview.Legal>(
                Combat.preview(flank.context, flank.state, attack(listOf(hex(2, 0)), aaLand1, aaLand2)),
            )
        assertEquals(
            0,
            flankPreview.battle.defenders
                .single()
                .rollBonus,
        )
    }

    // War and sides

    @Test
    fun attackingANeutralBringsItIntoTheWarBeforeTheDice() {
        val result =
            applied(world(mapOf(aaNaval to hex(6, 3), nnLand to hex(6, 4))).apply(attack(listOf(hex(6, 4)), aaNaval)))

        assertEquals(
            DiplomacyEvent.NationEnteredWar(NN, Side.WESTERN_ALLIES, WarEntryCause.Attacked(AA)),
            result.events.first(),
        )
        assertIs<CombatEvent.CombatResolved>(result.events[1])
    }

    @Test
    fun attackingTheUssrOutOfTheWarBringsItIn() {
        val result =
            applied(world(mapOf(aaNaval to hex(4, 3), rrLand to hex(4, 4))).apply(attack(listOf(hex(4, 4)), aaNaval)))

        assertEquals(DiplomacyEvent.NationEnteredWar(RR, Side.USSR, WarEntryCause.Attacked(AA)), result.events.first())
    }

    @Test
    fun alliesAreNotAttackedAndDifferentSidesDoNotDefendTogether() {
        val western = world(mapOf(bbNaval to hex(4, 3), rrLand to hex(4, 4)), side = Side.WESTERN_ALLIES)
        assertEquals(
            DiplomacyRejection.NotAnEnemy(BB, RR),
            rejected(western.apply(attack(listOf(hex(4, 4)), bbNaval, side = Side.WESTERN_ALLIES))),
        )

        val both = world(mapOf(aaNaval to hex(4, 3), bbLand1 to hex(5, 2), rrLand to hex(4, 4)), unit)
        assertEquals(
            CombatRejection.MixedDefenderSides,
            rejected(both.apply(attack(listOf(hex(5, 2), hex(4, 4)), aaNaval))),
        )
    }

    @Test
    fun aRejectedCombatThrowsNothing() {
        val world = world(mapOf(aaNaval to hex(4, 3), bbLand1 to hex(5, 2), rrLand to hex(4, 4)), unit)
        val legal = attack(listOf(hex(5, 2)), aaNaval)

        rejected(world.apply(attack(listOf(hex(5, 2), hex(4, 4)), aaNaval)))
        // A rejection leaves the state as it was, so the legal combat throws the same dice either way.
        assertEquals(applied(world.apply(legal)).state, applied(world.engine.apply(world.state, legal)).state)
    }

    @Test
    fun previewCarriesTheAggressionThatComesBeforeTheDice() {
        val world = world(mapOf(aaNaval to hex(6, 3), nnLand to hex(6, 4)))
        val action = attack(listOf(hex(6, 4)), aaNaval)

        val preview = assertIs<CombatPreview.Legal>(Combat.preview(world.context, world.state, action))
        val entered = DiplomacyEvent.NationEnteredWar(NN, Side.WESTERN_ALLIES, WarEntryCause.Attacked(AA))
        assertEquals(listOf<GameEvent>(entered), preview.events)
        // The same events open the applied combat, before the dice.
        assertEquals(preview.events, applied(world.apply(action)).events.take(1))

        val atWar = world(mapOf(aaLand1 to hex(4, 0), bbLand1 to hex(5, 0)))
        val plain = Combat.preview(atWar.context, atWar.state, attack(listOf(hex(5, 0)), aaLand1))
        assertEquals(emptyList(), assertIs<CombatPreview.Legal>(plain).events)
    }

    @Test
    fun eachRoundCarriesTheFacesBehindItsTotals() {
        val placed = mapOf(aaLand1 to hex(4, 0), aaLand2 to hex(4, 1), bbLand1 to hex(5, 0))
        val action = attack(listOf(hex(5, 0)), aaLand1, aaLand2)
        for (rules in listOf(classic, unit)) {
            val world = world(placed, rules)
            val battle = assertIs<CombatPreview.Legal>(Combat.preview(world.context, world.state, action)).battle
            val faces = rules.combat.system.faces
            val round = applied(world.apply(action)).resolved().rounds.first()
            assertEquals(round.attacker.size, round.attackerFaces.size)
            assertEquals(round.defender.size, round.defenderFaces.size)
            assertTrue((round.attackerFaces + round.defenderFaces).all { it in faces })
            if (rules == unit) {
                val rollers = battle.attackingRollers
                assertEquals(
                    rollers.indices.map {
                        round.attackerFaces[it] + rollers[it].factor + rollers[it].rollBonus
                    },
                    round.attacker,
                )
            } else {
                assertEquals(
                    listOf(round.attackerFaces.single() * battle.attackers.sumOf { it.factor }),
                    round.attacker,
                )
            }
        }
    }

    // Unit rolls: casualties and retreat

    @Test
    fun unitRollsLosersThatSurviveTheRollsRetreatAwayFromTheWinner() {
        val placed = mapOf(aaLand1 to hex(4, 0), bbLand1 to hex(5, 0))
        val defenderLoses =
            seedWhere(placed, unit, attack(listOf(hex(5, 0)), aaLand1)) {
                it.resolved().winner == CombatWinner.ATTACKER && it.resolved().casualtyRolls.all { face -> face <= 5 }
            }

        assertEquals(CounterLocation.OnMap(hex(6, 0)), defenderLoses.state.locationOf(bbLand1))
        assertTrue(defenderLoses.events.none { it is CombatEvent.CounterEliminated })
        assertTrue(CombatEvent.CounterRetreated(bbLand1, hex(5, 0), hex(6, 0)) in defenderLoses.events)

        // Attackers that lose retreat too, away from the defenders.
        val attackerLoses =
            seedWhere(placed, unit, attack(listOf(hex(5, 0)), aaLand1)) {
                it.resolved().winner == CombatWinner.DEFENDER && it.resolved().casualtyRolls.all { face -> face <= 5 }
            }
        assertEquals(CounterLocation.OnMap(hex(3, 0)), attackerLoses.state.locationOf(aaLand1))
        assertEquals(CounterLocation.OnMap(hex(5, 0)), attackerLoses.state.locationOf(bbLand1))
        assertNull(attackerLoses.state.combat.pendingAdvance)
    }

    @Test
    fun aClassicCombatNeverRetreatsNorLeavesAnAdvance() {
        val placed = mapOf(aaLand1 to hex(4, 0), bbLand1 to hex(5, 0))
        for (seed in 1L..50L) {
            val result = applied(world(placed, classic, seed = seed).apply(attack(listOf(hex(5, 0)), aaLand1)))
            assertTrue(result.events.none { it is CombatEvent.CounterRetreated || it is CombatEvent.StandCheck })
            assertNull(result.state.combat.pendingAdvance)
        }
    }

    @Test
    fun unitRollsCasualtiesFallInDeclaredOrder() {
        val placed = mapOf(aaLand1 to hex(4, 1), aaLand2 to hex(6, 0), bbLand1 to hex(5, 0), bbLand2 to hex(5, 1))
        val action = attack(listOf(hex(5, 1), hex(5, 0)), aaLand1, aaLand2)
        val result =
            seedWhere(placed, unit, action) {
                it.resolved().winner == CombatWinner.ATTACKER &&
                    it.events.count { event -> event is CombatEvent.CounterEliminated } == 1
            }

        assertEquals(
            CombatEvent.CounterEliminated(bbLand2, hex(5, 1)),
            result.events.filterIsInstance<CombatEvent.CounterEliminated>().single(),
        )
    }

    // Zone of control obligations

    @Test
    fun chooseOneWantsOneOfTheZonesAndTheCombatPhaseWaitsForIt() {
        val placed = mapOf(aaLand1 to hex(4, 1), bbLand1 to hex(5, 0), bbLand2 to hex(5, 1), bbLand3 to hex(3, 2))
        val zones = listOf(hex(5, 0), hex(5, 1))
        val world = world(placed, mustAttack = mapOf(aaLand1 to zones))

        assertEquals(
            CombatRejection.ObligationIgnored(aaLand1, zones),
            rejected(world.apply(attack(listOf(hex(3, 2)), aaLand1))),
        )
        assertEquals(
            CombatRejection.UnfulfilledObligation(aaLand1, zones),
            rejected(world.apply(GameAction.EndPhase(Side.AXIS))),
        )
        val fought = applied(world.apply(attack(listOf(hex(5, 1)), aaLand1)))
        applied(world.engine.apply(fought.state, GameAction.EndPhase(Side.AXIS)))
    }

    @Test
    fun allEngagedWantsEveryZoneUnlessAnotherCounterTookIt() {
        val placed = mapOf(aaLand1 to hex(4, 1), aaLand2 to hex(6, 0), bbLand1 to hex(5, 0), bbLand2 to hex(5, 1))
        val world = world(placed, unit, mustAttack = mapOf(aaLand1 to listOf(hex(5, 0), hex(5, 1))))

        assertEquals(
            CombatRejection.ObligationIgnored(aaLand1, listOf(hex(5, 1))),
            rejected(world.apply(attack(listOf(hex(5, 0)), aaLand1))),
        )
        applied(world.apply(attack(listOf(hex(5, 0), hex(5, 1)), aaLand1)))

        // Once another counter attacks (5, 1), it is no longer open.
        val other = applied(world.apply(attack(listOf(hex(5, 1)), aaLand2)))
        applied(world.engine.apply(other.state, attack(listOf(hex(5, 0)), aaLand1)))
    }

    /**
     * A land counter of Alfa in (7, 1) with four open targets around it: a naval in the sea, two land
     * counters and a hex with a land counter and an aircraft, which no surface counter can attack.
     */
    private val mixedFront =
        mapOf(
            aaLand1 to hex(7, 1),
            bbNaval to hex(8, 1),
            bbLand1 to hex(6, 1),
            bbLand2 to hex(7, 2),
            bbLand3 to hex(7, 0),
            bbAir to hex(7, 0),
        )
    private val mixedZones = listOf(hex(6, 1), hex(7, 0), hex(7, 2), hex(8, 1))

    @Test
    fun allEngagedWantsEveryTargetThatCanJoinTheCombat() {
        val world = world(mixedFront, unit, mustAttack = mapOf(aaLand1 to mixedZones))

        assertEquals(CombatRejection.MixedTypes, rejected(world.apply(attack(mixedZones, aaLand1))))
        assertEquals(CombatRejection.MixedTypes, rejected(world.apply(attack(listOf(hex(7, 0)), aaLand1))))
        // The hex with the aircraft cannot join any combat of the counter; the other two can.
        assertEquals(
            CombatRejection.ObligationIgnored(aaLand1, listOf(hex(7, 2), hex(8, 1))),
            rejected(world.apply(attack(listOf(hex(6, 1)), aaLand1))),
        )
        val fought = applied(world.apply(attack(listOf(hex(6, 1), hex(7, 2), hex(8, 1)), aaLand1)))
        applied(world.engine.apply(fought.state, GameAction.EndPhase(Side.AXIS)))
    }

    @Test
    fun anObligationThatNoCombatCanMeetLapses() {
        // Land counter and aircraft together, then the aircraft alone: no combat of the counter is legal.
        val together = mapOf(aaLand1 to hex(7, 1), bbLand3 to hex(7, 0), bbAir to hex(7, 0))
        val alone = mapOf(aaLand1 to hex(7, 1), bbAir to hex(7, 0))
        for (rules in listOf(classic, unit)) {
            for (placed in listOf(together, alone)) {
                val world = world(placed, rules, mustAttack = mapOf(aaLand1 to listOf(hex(7, 0))))
                assertTrue(Combat.openObligations(world.context, world.state).isEmpty())
                applied(world.apply(GameAction.EndPhase(Side.AXIS)))
            }
        }
    }

    @Test
    fun aCounterAloneCanAttackALandCounterButNotAHexWithOnlyAnAircraft() {
        val placed = mapOf(aaLand1 to hex(7, 1), bbLand1 to hex(6, 1), bbAir to hex(7, 0))
        for (rules in listOf(classic, unit)) {
            val world = world(placed, rules)
            assertTrue(Combat.canAttackAlone(world.context, world.state, aaLand1, hex(6, 1)))
            assertFalse(Combat.canAttackAlone(world.context, world.state, aaLand1, hex(7, 0)))
        }
    }

    @Test
    fun allEngagedWantsOnlyTheTargetsOfTheSideItAttacks() {
        val placed = mapOf(aaNaval to hex(4, 3), bbLand1 to hex(5, 2), rrLand to hex(4, 4))
        val zones = listOf(hex(4, 4), hex(5, 2))
        val world = world(placed, unit, mustAttack = mapOf(aaNaval to zones))
        val state =
            world.state.withNation(
                RR,
                world.state.nations
                    .getValue(RR)
                    .copy(atWar = true),
            )

        assertEquals(
            CombatRejection.MixedDefenderSides,
            rejected(world.engine.apply(state, attack(zones, aaNaval))),
        )
        applied(world.engine.apply(state, attack(listOf(hex(5, 2)), aaNaval)))
        applied(world.engine.apply(state, attack(listOf(hex(4, 4)), aaNaval)))
    }

    @Test
    fun allEngagedWithALimitWantsAFullCombatAndAnyOneWillDo() {
        val placed = mapOf(aaLand1 to hex(7, 1), bbLand1 to hex(6, 1), bbLand2 to hex(7, 2), bbLand3 to hex(7, 0))
        val zones = listOf(hex(6, 1), hex(7, 0), hex(7, 2))
        val limited = classic.copy(combat = classic.combat.copy(multipleZones = MultipleZonesRule.ALL_ENGAGED))
        val world = world(placed, limited, mustAttack = mapOf(aaLand1 to zones))

        assertEquals(
            CombatRejection.TooManyCounters(2, 3),
            rejected(world.apply(attack(zones, aaLand1))),
        )
        assertEquals(
            CombatRejection.ObligationIgnored(aaLand1, listOf(hex(7, 0), hex(7, 2))),
            rejected(world.apply(attack(listOf(hex(6, 1)), aaLand1))),
        )
        for (pair in listOf(listOf(hex(6, 1), hex(7, 0)), listOf(hex(6, 1), hex(7, 2)), listOf(hex(7, 0), hex(7, 2)))) {
            applied(world.apply(attack(pair, aaLand1)))
        }
    }

    @Test
    fun theLargestGroupOfTheTargetsAlwaysMeetsTheObligation() {
        val limited = classic.copy(combat = classic.combat.copy(multipleZones = MultipleZonesRule.ALL_ENGAGED))
        val withoutAir = mixedFront - bbAir
        val sides = mapOf(aaNaval to hex(4, 3), bbLand1 to hex(5, 2), rrLand to hex(4, 4))
        val cases =
            listOf(
                Triple(mixedFront, unit, aaLand1 to mixedZones),
                Triple(withoutAir, unit, aaLand1 to mixedZones),
                Triple(withoutAir, limited, aaLand1 to mixedZones),
                Triple(mixedFront, limited, aaLand1 to mixedZones),
                Triple(sides, unit, aaNaval to listOf(hex(4, 4), hex(5, 2))),
            )
        for ((placed, rules, obligation) in cases) {
            val (counter, zones) = obligation
            val world = world(placed, rules, mustAttack = mapOf(obligation))
            val state =
                world.state.withNation(
                    RR,
                    world.state.nations
                        .getValue(RR)
                        .copy(atWar = true),
                )
            // Every order of the targets: a hex left out early never becomes addable later.
            for (order in listOf(zones, zones.reversed(), zones.sortedBy { it.r }, zones.sortedByDescending { it.q })) {
                val group = Combat.largestObligedGroup(world.context, state, counter, order)
                assertTrue(group.isNotEmpty(), "$order")
                val action = attack(group, counter)
                assertIs<CombatPreview.Legal>(Combat.preview(world.context, state, action), "$order -> $group")
            }
        }
    }

    @Test
    fun anObligationEndsWhenTheCounterOrItsTargetsAreGone() {
        val zones = listOf(hex(5, 0))
        val placed = mapOf(aaLand1 to hex(4, 1), bbLand1 to hex(5, 0))
        val world = world(placed, mustAttack = mapOf(aaLand1 to zones))

        val gone = world.state.withCounter(aaLand1, CounterLocation.Eliminated)
        applied(world.engine.apply(gone, GameAction.EndPhase(Side.AXIS)))
        val targetGone = world.state.withCounter(bbLand1, CounterLocation.Eliminated)
        applied(world.engine.apply(targetGone, GameAction.EndPhase(Side.AXIS)))
    }

    @Test
    fun openObligationsFollowTheCriterionOfClosingThePhase() {
        val placed =
            mapOf(
                aaLand1 to hex(4, 1),
                aaLand2 to hex(6, 0),
                aaLand3 to hex(2, 2),
                bbLand1 to hex(5, 0),
                bbLand2 to hex(5, 1),
                bbLand3 to hex(3, 2),
            )
        val mustAttack =
            mapOf(aaLand1 to listOf(hex(5, 0), hex(5, 1)), aaLand2 to listOf(hex(5, 0)), aaLand3 to listOf(hex(3, 2)))
        val start = world(placed, unit, mustAttack = mustAttack)
        val afterOne = applied(start.apply(attack(listOf(hex(5, 0)), aaLand2))).state
        val afterAll =
            applied(start.engine.apply(afterOne, attack(listOf(hex(5, 1)), aaLand1))).state.let {
                applied(start.engine.apply(it, attack(listOf(hex(3, 2)), aaLand3))).state
            }
        val states =
            listOf(
                start.state,
                afterOne,
                afterAll,
                start.state.withCounter(aaLand1, CounterLocation.Eliminated),
                start.state.withCounter(bbLand3, CounterLocation.Eliminated),
            )
        for (state in states) {
            // The criterion closePhase used before the query existed, written out.
            val expected =
                state.movement.mustAttack.entries
                    .sortedBy { it.key.value }
                    .filter { state.locationOf(it.key) is CounterLocation.OnMap && !state.combat.hasFought(it.key) }
                    .map { it.key to BattleSetup.openTargets(start.context, state, it.key, it.value) }
                    .filter { it.second.isNotEmpty() }
            val open = Combat.openObligations(start.context, state)
            assertEquals(expected, open.toList())
            assertEquals(
                expected.firstOrNull()?.let { CombatRejection.UnfulfilledObligation(it.first, it.second) },
                Combat.closePhase(start.context, state),
            )
        }
        assertEquals(
            listOf(aaLand1, aaLand2, aaLand3),
            Combat.openObligations(start.context, start.state).keys.toList(),
        )
        assertEquals(listOf(aaLand1, aaLand3), Combat.openObligations(start.context, afterOne).keys.toList())
        assertTrue(Combat.openObligations(start.context, afterAll).isEmpty())
    }

    // Preview, JSON and replay

    @Test
    fun previewGivesTheOddsOfTheConfiguredSystemWithoutThrowing() {
        val world = world(mapOf(aaLand1 to hex(4, 0), bbLand1 to hex(5, 0)), unit)
        val action = attack(listOf(hex(5, 0)), aaLand1)

        val preview = assertIs<CombatPreview.Legal>(Combat.preview(world.context, world.state, action))
        assertEquals(CombatResolvers.of(unit.combat).odds(preview.battle), preview.odds)
        assertEquals(0.45, preview.odds.attackerWins, 1e-12)
        assertEquals(
            CombatPreview.Illegal(CombatRejection.EmptyTarget(hex(5, 1))),
            Combat.preview(world.context, world.state, attack(listOf(hex(5, 1)), aaLand1)),
        )
    }

    @Test
    fun previewRejectsMalformedActionsWithoutThrowing() {
        val world = world(mapOf(aaLand1 to hex(4, 0), aaLand2 to hex(4, 1), bbLand1 to hex(5, 0)))

        fun preview(
            targets: List<HexCoord>,
            attackers: List<CounterId>,
        ) = Combat.preview(world.context, world.state, GameAction.DeclareCombat(Side.AXIS, targets, attackers))
        val target = listOf(hex(5, 0))

        assertEquals(CombatPreview.Illegal(EngineRejection.NoTargets), preview(emptyList(), listOf(aaLand1)))
        assertEquals(CombatPreview.Illegal(EngineRejection.NoAttackers), preview(target, emptyList()))
        assertEquals(
            CombatPreview.Illegal(EngineRejection.HexNotOnMap(hex(40, 40))),
            preview(listOf(hex(40, 40)), listOf(aaLand1)),
        )
        assertEquals(
            CombatPreview.Illegal(EngineRejection.RepeatedHex(hex(5, 0))),
            preview(listOf(hex(5, 0), hex(5, 0)), listOf(aaLand1)),
        )
        assertEquals(
            CombatPreview.Illegal(EngineRejection.RepeatedCounter(aaLand1)),
            preview(target, listOf(aaLand1, aaLand2, aaLand1)),
        )
        assertEquals(
            CombatPreview.Illegal(EngineRejection.NotOwnCounter(bbLand2, Side.AXIS)),
            preview(target, listOf(aaLand1, bbLand2)),
        )
        assertEquals(
            CombatPreview.Illegal(EngineRejection.UnknownCounter(CounterId("ZZ-L01"))),
            preview(target, listOf(CounterId("ZZ-L01"))),
        )
    }

    @Test
    fun combatsReplayFromJson() {
        val world = world(mapOf(aaLand1 to hex(4, 1), aaLand2 to hex(6, 0), bbLand1 to hex(5, 0), bbLand2 to hex(5, 1)))
        val actions = listOf(attack(listOf(hex(5, 0)), aaLand1), attack(listOf(hex(5, 1)), aaLand2))
        val game = SavedGame(world.state, actions)

        val decoded = GameJson.decodeSavedGame(GameJson.encodeSavedGame(game))
        assertEquals(game, decoded)
        val direct = assertIs<ReplayResult.Completed>(world.engine.replay(game)).state
        val replayed = assertIs<ReplayResult.Completed>(world.engine.replay(decoded)).state
        assertEquals(direct, replayed)
        assertEquals(direct, GameJson.decodeState(GameJson.encodeState(direct)))
        assertEquals(4, direct.combat.fought.size)
        assertNull(Combat.closePhase(world.context, direct))
    }
}

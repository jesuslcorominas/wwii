package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.combat.BattleKind
import com.jesuslcorominas.mesademando.core.combat.CombatEvent
import com.jesuslcorominas.mesademando.core.combat.CombatRound
import com.jesuslcorominas.mesademando.core.combat.CombatWinner
import com.jesuslcorominas.mesademando.core.conquest.ConquestEvent
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.EngineEvent
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.game.PlayerSeats
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.TurnPosition
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.MovementEvent
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.reinforcement.ReinforcementEvent
import com.jesuslcorominas.mesademando.core.transport.TransportEvent
import com.jesuslcorominas.mesademando.ui.game.hud.LogEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What lines the history gives for a game: real games played here, and the events of the engine for each case. */
class GameHistoryTest {
    private val context = RealGames.context(RealGames.CLASSIC)

    private fun counter(type: CounterType): CounterId =
        context.catalog.counters
            .first { it.type == type }
            .id

    private fun counters(
        type: CounterType,
        count: Int,
    ): List<CounterId> =
        context.catalog.counters
            .filter { it.type == type }
            .take(count)
            .map { it.id }

    private val land = counter(CounterType.LAND)
    private val naval = counter(CounterType.NAVAL)
    private val air = counter(CounterType.AIR)
    private val a = HexCoord(10, 10)
    private val b = HexCoord(11, 10)
    private val c = HexCoord(12, 10)

    private val movement = TurnPosition(1, Side.AXIS, StandardRuleset.MOVEMENT)

    private fun history(
        vararg played: Pair<GameAction, List<GameEvent>>,
        start: TurnPosition = movement,
    ) = GameHistory.of(context, start, played.map { it.first }, played.map { it.second })

    private fun linesOf(vararg played: Pair<GameAction, List<GameEvent>>): List<HistoryLine> =
        history(*played)
            .single()
            .blocks
            .single()
            .lines

    @Test
    fun aMoveByLandSeaOrAirNamesTheCounterItsTypeAndWhereItWent() {
        val lines =
            linesOf(
                GameAction.MoveCounter(Side.AXIS, land, listOf(b)) to
                    listOf(MovementEvent.CounterMoved(land, a, listOf(b), 1)),
                GameAction.MoveCounter(Side.AXIS, naval, listOf(b, c)) to
                    listOf(MovementEvent.CounterMoved(naval, a, listOf(b, c), 2)),
                GameAction.MoveCounter(Side.AXIS, air, listOf(c)) to
                    listOf(MovementEvent.CounterMoved(air, a, listOf(c), 2)),
            )

        assertEquals(
            listOf(
                HistoryLine.Moved(0, land, CounterType.LAND, a, listOf(b)),
                HistoryLine.Moved(1, naval, CounterType.NAVAL, a, listOf(b, c)),
                HistoryLine.Moved(2, air, CounterType.AIR, a, listOf(c)),
            ),
            lines,
        )
        assertEquals(listOf(b, c, c), lines.map { (it as HistoryLine.Moved).to })
        assertTrue(lines.all { it.kind == HistoryKind.MOVE })
    }

    @Test
    fun aMoveOverAStraitKeepsTheStraitInItsLine() {
        val strait = HexCoord(11, 11)
        val line =
            linesOf(
                GameAction.MoveCounter(Side.AXIS, land, listOf(c)) to
                    listOf(
                        MovementEvent.CounterMoved(land, a, listOf(c), 1),
                        TransportEvent.StraitCrossed(land, naval, strait, a, c),
                    ),
            ).single()

        assertEquals(HistoryLine.Moved(0, land, CounterType.LAND, a, listOf(c), straits = listOf(strait)), line)
    }

    @Test
    fun goingAboardAndGettingOffNameTheCarrierAndItsType() {
        val lines =
            linesOf(
                GameAction.Embark(Side.AXIS, land, naval, listOf(b)) to
                    listOf(TransportEvent.Embarked(land, naval, a, listOf(b), 1)),
                GameAction.Disembark(Side.AXIS, land, c) to listOf(TransportEvent.Disembarked(land, naval, c)),
            )

        assertEquals(
            listOf(
                HistoryLine.Embarked(0, land, naval, CounterType.NAVAL, a, listOf(b)),
                HistoryLine.Disembarked(1, land, naval, CounterType.NAVAL, c),
            ),
            lines,
        )
    }

    @Test
    fun aCombatTellsItsRoundsItsWinnerTheLossesTheRetreatsAndTheAdvanceAfterIt() {
        val (attacker, second) = counters(CounterType.LAND, 2)
        val defender =
            context.catalog.counters
                .first {
                    it.type == CounterType.LAND &&
                        it.nation != context.counter(attacker)!!.nation
                }.id
        val round = CombatRound(listOf(6), listOf(2), listOf(6), listOf(2))
        val combat = GameAction.DeclareCombat(Side.AXIS, listOf(b), listOf(attacker, second))
        val lines =
            history(
                combat to
                    listOf(
                        EngineEvent.DiceRolled(emptyList()),
                        CombatEvent.CombatResolved(
                            BattleKind.SURFACE,
                            listOf(attacker, second),
                            listOf(defender),
                            listOf(round),
                            CombatWinner.ATTACKER,
                            listOf(5),
                        ),
                        CombatEvent.CounterEliminated(second, a),
                        CombatEvent.CounterRetreated(defender, b, c),
                    ),
                GameAction.AdvanceAfterCombat(Side.AXIS, attacker, b) to
                    listOf(CombatEvent.CounterAdvanced(attacker, a, b)),
                start = movement.copy(phase = StandardRuleset.COMBAT),
            ).single().blocks.single().lines

        val told = lines[0] as HistoryLine.Combat
        assertEquals(listOf(b), told.targets)
        assertEquals(listOf(round), told.rounds)
        assertEquals(CombatWinner.ATTACKER, told.winner)
        assertEquals(listOf(Loss(second, a)), told.lost)
        assertEquals(listOf(Retreat(defender, b, c)), told.retreated)
        assertEquals(listOfNotNull(context.counter(defender)?.nation), told.defenderNations)
        assertEquals(HistoryLine.Advanced(1, attacker, a, b), lines[1])
        assertEquals(2, lines.size)
    }

    @Test
    fun theCargoOfACarrierThatFallsIsLostWithIt() {
        val combat =
            linesOf(
                GameAction.DeclareCombat(Side.AXIS, listOf(b), listOf(air)) to
                    listOf(
                        CombatEvent.CombatResolved(
                            BattleKind.AIR,
                            listOf(air),
                            listOf(naval),
                            emptyList(),
                            CombatWinner.ATTACKER,
                            emptyList(),
                        ),
                        CombatEvent.CounterEliminated(naval, b),
                        TransportEvent.CargoLost(naval, listOf(land)),
                    ),
            ).single() as HistoryLine.Combat

        assertEquals(listOf(Loss(naval, b), Loss(land, null, aboard = true)), combat.lost)
    }

    @Test
    fun conquestAndSurrenderAreToldAsTheGameLogTellsThem() {
        val city =
            context.map.hexes
                .first { it.city != null }
                .city!!
        val territory = context.map.territories.first()
        val (from, to) = context.catalog.nations[0].id to context.catalog.nations[1].id
        val lines =
            linesOf(
                GameAction.MoveCounter(Side.AXIS, land, listOf(b)) to
                    listOf(
                        MovementEvent.CounterMoved(land, a, listOf(b), 1),
                        ConquestEvent.CityCaptured(city.id, from, to),
                        ConquestEvent.TerritoryConquered(territory.id, to),
                        ConquestEvent.CountersSurrendered(territory.id, listOf(naval)),
                    ),
            )

        assertEquals(
            listOf(
                LogEntry.CityTaken(city.id, from, to),
                LogEntry.TerritoryConquered(territory.id, to),
                LogEntry.Surrendered(territory.id, 1),
            ),
            lines.drop(1).map { (it as HistoryLine.Told).entry },
        )
        assertTrue(lines.drop(1).all { it.kind == HistoryKind.OWNER })
    }

    @Test
    fun whatAnActionThatClosesAPhaseTellsAfterItGoesToTheNextBlock() {
        val combat = TurnPosition(1, Side.AXIS, StandardRuleset.COMBAT)
        val next = TurnPosition(1, Side.WESTERN_ALLIES, StandardRuleset.REINFORCEMENTS)
        val turns =
            history(
                GameAction.MoveCounter(Side.AXIS, land, listOf(b)) to
                    listOf(MovementEvent.CounterMoved(land, a, listOf(b), 1)),
                GameAction.EndPhase(Side.AXIS) to
                    listOf(
                        EngineEvent.PhaseEnded(movement),
                        EngineEvent.PhaseStarted(combat),
                        EngineEvent.PhaseEnded(combat),
                        EngineEvent.PhaseStarted(next),
                        ReinforcementEvent.CounterPlaced(naval, c),
                    ),
            )

        val blocks = turns.single().blocks
        assertEquals(
            listOf(Side.AXIS to StandardRuleset.MOVEMENT, Side.WESTERN_ALLIES to StandardRuleset.REINFORCEMENTS),
            blocks.map {
                it.side to
                    it.phase
            },
        )
        assertEquals(listOf<HistoryLine>(HistoryLine.Placed(1, naval, c)), blocks[1].lines)
    }

    @Test
    fun theMovesOfARealGameAreInItsHistoryWhereTheEngineLeftTheCounters() {
        val log = RealGames.atCombat(RealGames.CLASSIC)
        val moves = log.actions.filterIsInstance<GameAction.MoveCounter>()
        val first =
            GameHistory
                .of(log)
                .single()
                .blocks
                .first { it.phase == StandardRuleset.MOVEMENT }

        assertTrue(moves.isNotEmpty())
        assertEquals(log.state.activeSide, first.side)
        assertEquals(
            moves.map { it.counter to it.path.last() },
            first.lines.filterIsInstance<HistoryLine.Moved>().map { it.counter to it.to },
        )
    }

    @Test
    fun aRealCombatIsInTheHistoryWithItsTargets() {
        var log = RealGames.atCombat(RealGames.CLASSIC)
        val combat =
            CombatOptions.targets(log.context, log.state).sortedBy { it.q * 1000 + it.r }.firstNotNullOf { target ->
                CombatOptions
                    .attackers(
                        log.context,
                        log.state,
                        listOf(target),
                    ).take(1)
                    .takeIf { it.isNotEmpty() }
                    ?.let {
                        GameAction.DeclareCombat(log.state.activeSide, listOf(target), it)
                    }?.takeIf { log.preview(it) is ActionResult.Applied }
            }
        log = (log.apply(combat) as PlayLog.Step.Applied).log

        val line =
            GameHistory
                .of(
                    log,
                ).flatMap { it.blocks }
                .flatMap { it.lines }
                .filterIsInstance<HistoryLine.Combat>()
                .single()
        assertEquals(combat.targets, line.targets)
        assertEquals(combat.attackers, line.attackers)
        assertEquals(log.actions.lastIndex, line.action)
    }

    @Test
    fun theTurnOfTheOthersIsTheSameWhoeverPlaysThem() {
        val axis = TurnPosition(1, Side.AXIS, StandardRuleset.MOVEMENT)
        val allies = TurnPosition(1, Side.WESTERN_ALLIES, StandardRuleset.MOVEMENT)
        val played =
            listOf<Pair<GameAction, List<GameEvent>>>(
                GameAction.MoveCounter(Side.AXIS, land, listOf(b)) to
                    listOf(MovementEvent.CounterMoved(land, a, listOf(b), 1)),
                GameAction.EndPhase(
                    Side.AXIS,
                ) to listOf(EngineEvent.PhaseEnded(axis), EngineEvent.PhaseStarted(allies)),
                GameAction.MoveCounter(Side.WESTERN_ALLIES, naval, listOf(c)) to
                    listOf(MovementEvent.CounterMoved(naval, b, listOf(c), 1)),
            )
        val actions = played.map { it.first }
        val history = GameHistory.of(context, axis, actions, played.map { it.second })

        // Seen from the side that played first, the turn of the other one; nothing tells who controls a side.
        val forAxis = assertNotNull(OtherTurn.of(actions, history, setOf(Side.AXIS)))
        assertEquals(listOf(SideTally(Side.WESTERN_ALLIES, moved = 1)), forAxis.sides)
        assertEquals(2..2, forAxis.range)
        // The side playing now still has the turn before its own to see, though it has already played since.
        val forAllies = assertNotNull(OtherTurn.of(actions, history, setOf(Side.WESTERN_ALLIES)))
        assertEquals(listOf(SideTally(Side.AXIS, moved = 1)), forAllies.sides)
        assertEquals(0..1, forAllies.range)
        // With a person for each side on one device, the one in control sees what the other did.
        val both = setOf(Side.AXIS, Side.WESTERN_ALLIES)
        val people = PlayerSeats(mapOf(PlayerId("1") to setOf(Side.AXIS), PlayerId("2") to setOf(Side.WESTERN_ALLIES)))
        assertEquals(forAllies, OtherTurn.forActive(Side.WESTERN_ALLIES, actions, history, people, both))
        assertEquals(forAxis, OtherTurn.forActive(Side.AXIS, actions, history, people, both))
        // A side not played on the device has no card, whoever plays the rest.
        val againstAi =
            PlayerSeats(
                mapOf(
                    PlayerId("1") to setOf(Side.AXIS),
                    PlayerId("ai") to setOf(Side.WESTERN_ALLIES),
                ),
            )
        assertNull(OtherTurn.forActive(Side.WESTERN_ALLIES, actions, history, againstAi, setOf(Side.AXIS)))
        // A device that plays both, seen as a whole, has nobody else to see.
        assertNull(OtherTurn.of(actions, history, setOf(Side.AXIS, Side.WESTERN_ALLIES)))
    }

    @Test
    fun aPersonWithTwoSidesDoesNotSeeOneAsAnothers() {
        val axis = TurnPosition(1, Side.AXIS, StandardRuleset.MOVEMENT)
        val allies = TurnPosition(1, Side.WESTERN_ALLIES, StandardRuleset.MOVEMENT)
        val ussr = TurnPosition(1, Side.USSR, StandardRuleset.MOVEMENT)
        val played =
            listOf<Pair<GameAction, List<GameEvent>>>(
                GameAction.MoveCounter(Side.AXIS, land, listOf(b)) to
                    listOf(MovementEvent.CounterMoved(land, a, listOf(b), 1)),
                GameAction.EndPhase(
                    Side.AXIS,
                ) to listOf(EngineEvent.PhaseEnded(axis), EngineEvent.PhaseStarted(allies)),
                GameAction.MoveCounter(Side.WESTERN_ALLIES, naval, listOf(c)) to
                    listOf(MovementEvent.CounterMoved(naval, b, listOf(c), 1)),
                GameAction.EndPhase(Side.WESTERN_ALLIES) to
                    listOf(EngineEvent.PhaseEnded(allies), EngineEvent.PhaseStarted(ussr)),
            )
        val actions = played.map { it.first }
        val history = GameHistory.of(context, axis, actions, played.map { it.second })
        val mine = setOf(Side.WESTERN_ALLIES, Side.USSR)
        val seats = PlayerSeats(mapOf(PlayerId("1") to mine, PlayerId("ai") to setOf(Side.AXIS)))

        // In the turn of its second side, the person sees the turn of the AI, not the one of its first side.
        val forUssr = assertNotNull(OtherTurn.forActive(Side.USSR, actions, history, seats, mine))
        assertEquals(listOf(SideTally(Side.AXIS, moved = 1)), forUssr.sides)
        assertEquals(0..1, forUssr.range)
        // And the same card as in the turn of its first side: once closed there, it does not come back.
        assertEquals(forUssr, OtherTurn.forActive(Side.WESTERN_ALLIES, actions, history, seats, mine))
    }
}

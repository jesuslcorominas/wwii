package com.jesuslcorominas.mesademando.core.combat

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.ReplayResult
import com.jesuslcorominas.mesademando.core.game.RngState
import com.jesuslcorominas.mesademando.core.game.SavedGame
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.TurnPosition
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.MovementWorld
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.AA
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.BB
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.LoserOutcome
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** The advance after combat through the engine, on the movement test board (see [MovementWorld]). */
class AdvanceTest {
    private val unit: RulesConfig =
        MovementWorld.classic.copy(
            combat = TestRulesets.unitRolls().config.combat,
            mountain = TestRulesets.unitRolls().config.mountain,
        )
    private val noAdvance: RulesConfig =
        unit.copy(
            combat =
                unit.combat.copy(
                    loser = LoserOutcome.Retreat(winnerMayAdvance = false, friendlyStandCheck = true),
                ),
        )

    private val aaLand1 = MovementWorld.counter(AA, 'L', 1)
    private val aaLand2 = MovementWorld.counter(AA, 'L', 2)
    private val aaNaval = MovementWorld.counter(AA, 'N', 1)
    private val bbLand1 = MovementWorld.counter(BB, 'L', 1)
    private val bbLand2 = MovementWorld.counter(BB, 'L', 2)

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

        fun then(action: GameAction) = World(context, assertIs<ActionResult.Applied>(apply(action)).state)
    }

    private fun world(
        placed: Map<CounterId, HexCoord>,
        rules: RulesConfig = unit,
        seed: Long = 1,
    ): World {
        val context = MovementWorld.context(rules)
        val state =
            MovementWorld.state(context, placed).copy(
                position = TurnPosition(1, Side.AXIS, StandardRuleset.COMBAT),
                rng = RngState.seeded(seed),
            )
        return World(context, state)
    }

    private fun attack(
        targets: List<HexCoord>,
        first: CounterId,
        second: CounterId? = null,
    ) = GameAction.DeclareCombat(Side.AXIS, targets, listOfNotNull(first, second))

    private fun advance(
        counter: CounterId,
        hex: HexCoord,
    ) = GameAction.AdvanceAfterCombat(Side.AXIS, counter, hex)

    private fun rejected(result: ActionResult) = assertIs<ActionResult.Rejected>(result).reason

    private fun ActionResult.Applied.winner() = events.filterIsInstance<CombatEvent.CombatResolved>().single().winner

    /** The world right after [action], with the first seed from 1 whose combat ends as [wanted] says. */
    private fun after(
        placed: Map<CounterId, HexCoord>,
        action: GameAction,
        rules: RulesConfig = unit,
        wanted: (ActionResult.Applied) -> Boolean,
    ): World {
        for (seed in 1L..500L) {
            val world = world(placed, rules, seed)
            val result = assertIs<ActionResult.Applied>(world.apply(action))
            if (wanted(result)) return World(world.context, result.state)
        }
        fail("No seed up to 500 gives the wanted combat")
    }

    private val duel = mapOf(aaLand1 to hex(4, 0), aaLand2 to hex(5, 1), bbLand1 to hex(5, 0), bbLand2 to hex(6, 1))

    private val duelAttack = attack(listOf(hex(5, 0)), aaLand1)

    /** The first seed with which aaLand1 beats bbLand1 and bbLand1 retreats to (6,0). */
    private val wonSeed: Long =
        (1L..500L).firstOrNull { seed ->
            val result = assertIs<ActionResult.Applied>(world(duel, seed = seed).apply(duelAttack))
            result.winner() == CombatWinner.ATTACKER &&
                result.state.locationOf(bbLand1) == CounterLocation.OnMap(hex(6, 0))
        } ?: fail("No seed up to 500 gives the wanted combat")

    /** Right after aaLand1 beat bbLand1: (5,0) is open to aaLand1. */
    private fun won(): World = world(duel, seed = wonSeed).then(duelAttack)

    @Test
    fun aWinningAttackerMayAdvanceIntoTheEmptiedHex() {
        val world = won()
        assertEquals(PendingAdvance(listOf(hex(5, 0)), listOf(aaLand1)), world.state.combat.pendingAdvance)

        val result = assertIs<ActionResult.Applied>(world.apply(advance(aaLand1, hex(5, 0))))

        assertEquals(CounterLocation.OnMap(hex(5, 0)), result.state.locationOf(aaLand1))
        assertTrue(CombatEvent.CounterAdvanced(aaLand1, hex(4, 0), hex(5, 0)) in result.events)
        assertNull(result.state.combat.pendingAdvance)
        // No die: the generator is where the combat left it.
        assertEquals(world.state.rng, result.state.rng)
    }

    @Test
    fun theAdvanceIsOptionalAndAnyCombatOrTheEndOfThePhaseClosesIt() {
        val world = won()

        val ended = world.then(GameAction.EndPhase(Side.AXIS))
        assertNull(ended.state.combat.pendingAdvance)

        // aaLand2 attacks bbLand2: whatever happens, the first advance is gone.
        val fought = assertIs<ActionResult.Applied>(world.apply(attack(listOf(hex(6, 1)), aaLand2)))
        val after = World(world.context, fought.state)
        if (fought.state.combat.pendingAdvance == null) {
            assertEquals(CombatRejection.NoAdvanceOpen, rejected(after.apply(advance(aaLand1, hex(5, 0)))))
        } else {
            assertEquals(CombatRejection.NotAnAdvancer(aaLand1), rejected(after.apply(advance(aaLand1, hex(5, 0)))))
        }
    }

    @Test
    fun aRejectedOrLateAdvanceChangesNothing() {
        val world = won()
        val late = world.then(GameAction.EndPhase(Side.AXIS))

        // Outside the combat phase.
        assertEquals(CombatRejection.NotCombatPhase("end"), rejected(late.apply(advance(aaLand1, hex(5, 0)))))
        // Not an attacker of the combat, not an emptied target, not open any more.
        assertEquals(CombatRejection.NotAnAdvancer(aaLand2), rejected(world.apply(advance(aaLand2, hex(5, 0)))))
        assertEquals(CombatRejection.NotAnAdvanceHex(hex(4, 1)), rejected(world.apply(advance(aaLand1, hex(4, 1)))))
        val advanced = world.then(advance(aaLand1, hex(5, 0)))
        assertEquals(CombatRejection.NoAdvanceOpen, rejected(advanced.apply(advance(aaLand1, hex(5, 0)))))
        // The rejections returned no state, so the open advance and the generator are as the combat left them.
        assertEquals(PendingAdvance(listOf(hex(5, 0)), listOf(aaLand1)), world.state.combat.pendingAdvance)
        assertEquals(world.state.rng, advanced.state.rng)
    }

    @Test
    fun aCounterThatAdvancedOrRetreatedHasFoughtAndCannotFightAgainThisTurn() {
        val advanced = won().then(advance(aaLand1, hex(5, 0)))

        assertEquals(
            CombatRejection.AlreadyFought(aaLand1),
            rejected(advanced.apply(attack(listOf(hex(6, 0)), aaLand1))),
        )
        assertEquals(
            CombatRejection.AlreadyFought(bbLand1),
            rejected(advanced.apply(attack(listOf(hex(6, 0)), aaLand2))),
        )
    }

    @Test
    fun severalAttackersMayAdvanceEachIntoAnEmptiedHexNextToIt() {
        val placed = mapOf(aaLand1 to hex(4, 0), aaLand2 to hex(4, 2), bbLand1 to hex(5, 0), bbLand2 to hex(5, 1))
        val world =
            after(placed, attack(listOf(hex(5, 0), hex(5, 1)), aaLand1, aaLand2)) {
                it.winner() == CombatWinner.ATTACKER &&
                    it.state.countersAt(hex(5, 0)).isEmpty() &&
                    it.state.countersAt(hex(5, 1)).isEmpty()
            }

        // (4,2) does not touch (5,0).
        assertEquals(
            CombatRejection.NotAdjacent(aaLand2, hex(5, 0)),
            rejected(world.apply(advance(aaLand2, hex(5, 0)))),
        )
        val both = world.then(advance(aaLand1, hex(5, 0))).then(advance(aaLand2, hex(5, 1)))
        assertEquals(CounterLocation.OnMap(hex(5, 0)), both.state.locationOf(aaLand1))
        assertEquals(CounterLocation.OnMap(hex(5, 1)), both.state.locationOf(aaLand2))
        assertNull(both.state.combat.pendingAdvance)
    }

    @Test
    fun aShipCannotAdvanceOntoTheCoast() {
        val placed = mapOf(aaNaval to hex(5, 3), bbLand1 to hex(5, 2))
        val world =
            after(placed, attack(listOf(hex(5, 2)), aaNaval)) {
                it.winner() == CombatWinner.ATTACKER && it.state.countersAt(hex(5, 2)).isEmpty()
            }

        assertEquals(
            CombatRejection.WrongTerrain(aaNaval, hex(5, 2)),
            rejected(world.apply(advance(aaNaval, hex(5, 2)))),
        )
    }

    @Test
    fun noAdvanceWhenTheDefenderWinsOrTheRulesDoNotAllowIt() {
        val lost = after(duel, attack(listOf(hex(5, 0)), aaLand1)) { it.winner() == CombatWinner.DEFENDER }
        assertNull(lost.state.combat.pendingAdvance)
        assertEquals(CombatRejection.NoAdvanceOpen, rejected(lost.apply(advance(aaLand1, hex(5, 0)))))

        val forbidden =
            after(duel, attack(listOf(hex(5, 0)), aaLand1), noAdvance) {
                it.winner() == CombatWinner.ATTACKER && it.state.countersAt(hex(5, 0)).isEmpty()
            }
        assertNull(forbidden.state.combat.pendingAdvance)
    }

    @Test
    fun retreatsAndAdvancesReplayFromJson() {
        val start = world(duel, seed = wonSeed)
        val game = SavedGame(start.state, listOf(duelAttack, advance(aaLand1, hex(5, 0))))

        val decoded = GameJson.decodeSavedGame(GameJson.encodeSavedGame(game))
        assertEquals(game, decoded)
        val replayed = assertIs<ReplayResult.Completed>(start.engine.replay(decoded)).state
        assertEquals(assertIs<ReplayResult.Completed>(start.engine.replay(game)).state, replayed)
        assertEquals(CounterLocation.OnMap(hex(5, 0)), replayed.locationOf(aaLand1))
        assertEquals(CounterLocation.OnMap(hex(6, 0)), replayed.locationOf(bbLand1))
        // A state with the advance still open survives the JSON too.
        val open = won().state
        assertEquals(open, GameJson.decodeState(GameJson.encodeState(open)))
    }
}

package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.TestCatalogs
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.TestMaps
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import com.jesuslcorominas.mesademando.core.setup.TestSetups

/** Rejections of [TestRuleset]. */
data class TestRejection(
    override val message: String,
) : Rejection

/** Events of [TestRuleset]. */
data class CounterMoved(
    val counter: CounterId,
    val to: HexCoord,
) : GameEvent

/**
 * A tiny invented ruleset for engine tests, not a real one: counters of the deployment go to a hex of
 * their territory, a move jumps to the last hex of the path, and a combat throws one die (4-6 eliminates
 * the defenders, 1-3 the first attacker). Embarking is not supported.
 */
object TestRuleset : Ruleset {
    val DEPLOYMENT = PhaseId("deployment")
    val MOVEMENT = PhaseId("movement")
    val COMBAT = PhaseId("combat")

    override val id = RulesetId("test")

    override val config = TestRulesets.scaled().config

    override val turnSequence =
        FixedTurnSequence(
            sides = listOf(Side.AXIS, Side.WESTERN_ALLIES),
            phases = listOf(MOVEMENT, COMBAT),
            deploymentPhase = DEPLOYMENT,
        )

    override fun resolve(
        context: GameContext,
        state: GameState,
        action: GameAction,
        dice: Dice,
    ): ActionResult =
        when (action) {
            is GameAction.PlaceCounter -> place(context, state, action)
            is GameAction.MoveCounter -> move(state, action)
            is GameAction.DeclareCombat -> combat(context, state, action, dice)
            else -> super.resolve(context, state, action, dice)
        }

    private fun place(
        context: GameContext,
        state: GameState,
        action: GameAction.PlaceCounter,
    ): ActionResult {
        if (state.phase != DEPLOYMENT) return reject("not in deployment")
        val pending =
            state.locationOf(action.counter) as? CounterLocation.PendingDeployment
                ?: return reject("${action.counter} is not waiting to deploy")
        if (context.map.territoryAt(action.hex)?.id != pending.territory) return reject("outside ${pending.territory}")
        return ActionResult.Applied(state.withCounter(action.counter, CounterLocation.OnMap(action.hex)))
    }

    private fun move(
        state: GameState,
        action: GameAction.MoveCounter,
    ): ActionResult {
        if (state.phase != MOVEMENT) return reject("not in movement")
        if (state.locationOf(
                action.counter,
            ) !is CounterLocation.OnMap
        ) {
            return reject("${action.counter} is not on the map")
        }
        val to = action.path.last()
        return ActionResult.Applied(
            state.withCounter(action.counter, CounterLocation.OnMap(to)),
            listOf(CounterMoved(action.counter, to)),
        )
    }

    private fun combat(
        context: GameContext,
        state: GameState,
        action: GameAction.DeclareCombat,
        dice: Dice,
    ): ActionResult {
        if (state.phase != COMBAT) return reject("not in combat")
        val defenders =
            action.targets.flatMap(state::countersAt).filter {
                state.sideOf(context.counter(it)!!.nation) != action.side
            }
        if (defenders.isEmpty()) return reject("nobody to attack in ${action.targets}")
        val losers = if (dice.roll() >= 4) defenders else listOf(action.attackers.first())
        return ActionResult.Applied(losers.fold(state) { s, id -> s.withCounter(id, CounterLocation.Eliminated) })
    }

    private fun reject(message: String) = ActionResult.Rejected(TestRejection(message))
}

/** Engine over the test map, catalog and setup with [TestRuleset]. */
object TestGames {
    val AA_L1 = CounterId("AA-L01")
    val AA_L2 = CounterId("AA-L02")
    val AA_L3 = CounterId("AA-L03")
    val AA_A1 = CounterId("AA-A01")
    val BB_L1 = CounterId("BB-L01")
    val BB_L2 = CounterId("BB-L02")

    val ALFA_CITY = HexCoord(0, 0)
    val AA_EAST = HexCoord(2, 0)
    val AA_SOUTH = HexCoord(2, 1)
    val BB_WEST = HexCoord(3, 0)
    val COLONY_TOWN = HexCoord(2, 3)

    fun context(ruleset: Ruleset = TestRuleset): GameContext =
        GameContext(TestMaps.valid(), TestCatalogs.valid(), TestSetups.valid(), ruleset)

    fun engine(ruleset: Ruleset = TestRuleset): GameEngine = GameEngine(context(ruleset))

    /** Deployment of both sides, then a move and a combat of the Axis in turn 1. */
    val ACTIONS: List<GameAction> =
        listOf(
            GameAction.PlaceCounter(Side.AXIS, AA_L1, ALFA_CITY),
            GameAction.PlaceCounter(Side.AXIS, AA_L2, AA_EAST),
            GameAction.PlaceCounter(Side.AXIS, AA_A1, ALFA_CITY),
            GameAction.EndPhase(Side.AXIS),
            GameAction.PlaceCounter(Side.WESTERN_ALLIES, BB_L1, BB_WEST),
            GameAction.PlaceCounter(Side.WESTERN_ALLIES, BB_L2, COLONY_TOWN),
            GameAction.EndPhase(Side.WESTERN_ALLIES),
            GameAction.MoveCounter(Side.AXIS, AA_L2, listOf(AA_SOUTH, AA_EAST)),
            GameAction.EndPhase(Side.AXIS),
            GameAction.DeclareCombat(Side.AXIS, listOf(BB_WEST), listOf(AA_L2)),
            GameAction.EndPhase(Side.AXIS),
        )
}

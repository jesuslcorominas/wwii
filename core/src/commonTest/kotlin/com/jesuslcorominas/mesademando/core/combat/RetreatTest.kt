package com.jesuslcorominas.mesademando.core.combat

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.MovementWorld
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.AA
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.BB
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.NN
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.RR
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.LoserOutcome
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import com.jesuslcorominas.mesademando.core.transport.TransportEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The retreat rule on its own, on the movement test board (see [MovementWorld]), with scripted stand
 * checks. The threats are the hexes the loser retreats away from: the other side of its combat.
 */
class RetreatTest {
    private val unit: RulesConfig =
        MovementWorld.classic.copy(
            combat = TestRulesets.unitRolls().config.combat,
            mountain = TestRulesets.unitRolls().config.mountain,
        )
    private val context: GameContext = MovementWorld.context(unit)
    private val withChecks = LoserOutcome.Retreat(winnerMayAdvance = true, friendlyStandCheck = true)
    private val withoutChecks = LoserOutcome.Retreat(winnerMayAdvance = true, friendlyStandCheck = false)

    private fun aa(n: Int) = MovementWorld.counter(AA, 'L', n)

    private fun bb(n: Int) = MovementWorld.counter(BB, 'L', n)

    private fun rr(n: Int) = MovementWorld.counter(RR, 'L', n)

    private val aaShip = MovementWorld.counter(AA, 'N', 1)
    private val aaPlane = MovementWorld.counter(AA, 'A', 1)
    private val bbShip = MovementWorld.counter(BB, 'N', 1)

    private fun hex(
        q: Int,
        r: Int,
    ) = HexCoord(q, r)

    private fun board(placed: Map<CounterId, HexCoord>): GameState = MovementWorld.state(context, placed)

    private fun retreat(
        state: GameState,
        losers: List<CounterId>,
        threats: List<HexCoord>,
        faces: ScriptedFaces = ScriptedFaces(),
        rule: LoserOutcome.Retreat = withChecks,
    ): ActionResult.Applied {
        val result = Retreat.apply(context, state, losers, threats, rule, faces, Combat::eliminate)
        assertTrue(faces.allUsed, "every scripted stand check was thrown")
        return result
    }

    private fun GameState.at(counter: CounterId) = locationOf(counter)

    @Test
    fun theLoserGoesStraightAwayFromASingleAttacker() {
        val result = retreat(board(mapOf(bb(1) to hex(6, 1), aa(1) to hex(5, 1))), listOf(bb(1)), listOf(hex(5, 1)))

        // (7,1) is straight opposite; (7,0) and (6,2) are as far by hex distance but not by straight line.
        assertEquals(CounterLocation.OnMap(hex(7, 1)), result.state.at(bb(1)))
        assertEquals(listOf(CombatEvent.CounterRetreated(bb(1), hex(6, 1), hex(7, 1))), result.events)
    }

    @Test
    fun tiesGoOutOfEnemyZonesFirstAndThenToTheLowestDirection() {
        // Threats on both sides: the six neighbours of (6,1) score the same.
        val threats = listOf(hex(5, 1), hex(7, 1))
        val open = retreat(board(mapOf(bb(1) to hex(6, 1))), listOf(bb(1)), threats)
        assertEquals(CounterLocation.OnMap(hex(7, 1)), open.state.at(bb(1)))

        // An enemy in (7,2) puts (7,1) and (6,2) under its zone of control: the next direction wins.
        val zoned = retreat(board(mapOf(bb(1) to hex(6, 1), aa(1) to hex(7, 2))), listOf(bb(1)), threats)
        assertEquals(CounterLocation.OnMap(hex(7, 0)), zoned.state.at(bb(1)))
    }

    @Test
    fun aCornerCounterWithNoWayOutIsEliminated() {
        // (7,0) is the corner: sea and the map's edge behind, enemies on the three land sides.
        val placed = mapOf(bb(1) to hex(7, 0), aa(1) to hex(6, 0), aa(2) to hex(6, 1), aa(3) to hex(7, 1))
        val result = retreat(board(placed), listOf(bb(1)), listOf(hex(6, 0)))

        assertEquals(CounterLocation.Eliminated, result.state.at(bb(1)))
        assertEquals(listOf(CombatEvent.CounterEliminated(bb(1), hex(7, 0))), result.events)
    }

    @Test
    fun aSurroundedCounterIsEliminated() {
        val ring = listOf(hex(7, 1), hex(7, 0), hex(6, 0), hex(5, 1), hex(5, 2), hex(6, 2))
        val placed = mapOf(bb(1) to hex(6, 1)) + ring.mapIndexed { i, at -> aa(i + 1) to at }
        val result = retreat(board(placed), listOf(bb(1)), listOf(hex(5, 1)))

        assertEquals(CounterLocation.Eliminated, result.state.at(bb(1)))
    }

    @Test
    fun aCarrierThatCannotRetreatTakesItsCargoWithIt() {
        // (8,0) is a sea corner: land and the map's edge around it, an enemy ship in the only sea.
        val state =
            board(mapOf(bbShip to hex(8, 0), aaShip to hex(8, 1)))
                .withCounter(bb(1), CounterLocation.Aboard(bbShip))
        val result = retreat(state, listOf(bbShip), listOf(hex(8, 1)))

        assertEquals(CounterLocation.Eliminated, result.state.at(bbShip))
        assertEquals(CounterLocation.Eliminated, result.state.at(bb(1)))
        assertEquals(
            listOf(CombatEvent.CounterEliminated(bbShip, hex(8, 0)), TransportEvent.CargoLost(bbShip, listOf(bb(1)))),
            result.events,
        )
    }

    @Test
    fun aRetreatingCarrierTakesItsCargoAlong() {
        val state =
            board(mapOf(bbShip to hex(6, 3), aaShip to hex(5, 3)))
                .withCounter(bb(1), CounterLocation.Aboard(bbShip))
        val result = retreat(state, listOf(bbShip), listOf(hex(5, 3)))

        assertEquals(CounterLocation.OnMap(hex(7, 3)), result.state.at(bbShip))
        assertEquals(CounterLocation.Aboard(bbShip), result.state.at(bb(1)))
    }

    @Test
    fun shipsRetreatBySeaAndAircraftNeverEndInALake() {
        // Away from (6,2) the best neighbour of (6,3) is the coast of Neutria (6,4): the ship keeps to the sea.
        val ship = retreat(board(mapOf(bbShip to hex(6, 3))), listOf(bbShip), listOf(hex(6, 2)))
        assertEquals(CounterLocation.OnMap(hex(7, 3)), ship.state.at(bbShip))

        // Straight away from (3,1) is the lake (1,1); the aircraft takes the best of the rest.
        val plane = retreat(board(mapOf(aaPlane to hex(2, 1))), listOf(aaPlane), listOf(hex(3, 1)))
        assertEquals(CounterLocation.OnMap(hex(2, 0)), plane.state.at(aaPlane))
    }

    @Test
    fun aRetreatNeverEntersANeutralSoWithNoOtherWayOutTheCounterIsEliminated() {
        // (4,4) on the coast of Red: the sea and the strait behind, enemies on the Red side, Neutria left.
        val placed = mapOf(rr(1) to hex(4, 4), aa(1) to hex(3, 4), aa(2) to hex(3, 5), aa(3) to hex(4, 5))
        val state = board(placed)
        val result = retreat(state, listOf(rr(1)), listOf(hex(3, 4)))

        assertEquals(CounterLocation.Eliminated, result.state.at(rr(1)))
        assertEquals(state.nations, result.state.nations)
        assertEquals(Side.NEUTRAL, result.state.sideOf(NN))
    }

    // Through friendly counters (the loser aaLand1 in (4,2) is attacked from (5,2))

    private val crowded =
        mapOf(
            aa(1) to hex(4, 2),
            bb(1) to hex(5, 2),
            bb(2) to hex(5, 1),
            aa(4) to hex(4, 1),
            aa(2) to hex(3, 2),
        )

    @Test
    fun withNoEmptyNeighbourTheRetreatGoesThroughFriendsAndAFriendThatHoldsStays() {
        val result = retreat(board(crowded), listOf(aa(1)), listOf(hex(5, 2)), ScriptedFaces(5))

        assertEquals(CounterLocation.OnMap(hex(2, 2)), result.state.at(aa(1)))
        assertEquals(CounterLocation.OnMap(hex(3, 2)), result.state.at(aa(2)))
        assertEquals(
            listOf(
                CombatEvent.CounterRetreated(aa(1), hex(4, 2), hex(2, 2)),
                CombatEvent.StandCheck(aa(2), 5, held = true),
            ),
            result.events,
        )
    }

    @Test
    fun aFriendThatFailsRetreatsTheSameWayWithoutNewChecks() {
        val result = retreat(board(crowded), listOf(aa(1)), listOf(hex(5, 2)), ScriptedFaces(6))

        // aaLand2 goes through aaLand1, now in (2,2), without making it check.
        assertEquals(CounterLocation.OnMap(hex(1, 2)), result.state.at(aa(2)))
        assertEquals(
            listOf(
                CombatEvent.CounterRetreated(aa(1), hex(4, 2), hex(2, 2)),
                CombatEvent.StandCheck(aa(2), 6, held = false),
                CombatEvent.CounterRetreated(aa(2), hex(3, 2), hex(1, 2)),
            ),
            result.events,
        )
    }

    @Test
    fun checksFollowThePathAndAFriendThatFailsWithNoWayOutIsEliminated() {
        val result =
            retreat(board(crowded + (aa(3) to hex(2, 2))), listOf(aa(1)), listOf(hex(5, 2)), ScriptedFaces(7, 8))

        assertEquals(CounterLocation.OnMap(hex(1, 2)), result.state.at(aa(1)))
        assertEquals(CounterLocation.OnMap(hex(0, 2)), result.state.at(aa(2)))
        assertEquals(CounterLocation.Eliminated, result.state.at(aa(3)))
        assertEquals(
            listOf(
                CombatEvent.CounterRetreated(aa(1), hex(4, 2), hex(1, 2)),
                CombatEvent.StandCheck(aa(2), 7, held = false),
                CombatEvent.CounterRetreated(aa(2), hex(3, 2), hex(0, 2)),
                CombatEvent.StandCheck(aa(3), 8, held = false),
                CombatEvent.CounterEliminated(aa(3), hex(2, 2)),
            ),
            result.events,
        )
    }

    @Test
    fun withoutStandChecksTheFriendsGoneThroughStayAndNoDieIsThrown() {
        val result = retreat(board(crowded), listOf(aa(1)), listOf(hex(5, 2)), rule = withoutChecks)

        assertEquals(CounterLocation.OnMap(hex(2, 2)), result.state.at(aa(1)))
        assertEquals(CounterLocation.OnMap(hex(3, 2)), result.state.at(aa(2)))
        assertEquals(1, result.events.size)
    }

    @Test
    fun losersRetreatInDeclaredOrderOnTheBoardThePreviousOnesLeft() {
        // Both want (7,1). The first takes it; bbLand2 is then left with (6,0) and the (6,1) bbLand1 emptied,
        // tied and both next to the attacker, and (6,0) has the lower direction.
        val placed = mapOf(bb(1) to hex(6, 1), bb(2) to hex(7, 0), aa(1) to hex(5, 1))
        val result = retreat(board(placed), listOf(bb(1), bb(2)), listOf(hex(5, 1)))

        assertEquals(CounterLocation.OnMap(hex(7, 1)), result.state.at(bb(1)))
        assertEquals(CounterLocation.OnMap(hex(6, 0)), result.state.at(bb(2)))
        // In the other order bbLand2 takes (7,1) and bbLand1 the (7,0) it emptied.
        val reversed = retreat(board(placed), listOf(bb(2), bb(1)), listOf(hex(5, 1)))
        assertEquals(CounterLocation.OnMap(hex(7, 1)), reversed.state.at(bb(2)))
        assertEquals(CounterLocation.OnMap(hex(7, 0)), reversed.state.at(bb(1)))
        assertFalse(result.events.any { it is CombatEvent.StandCheck })
    }
}

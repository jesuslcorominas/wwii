package com.jesuslcorominas.mesademando.core.movement

import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyEvent
import com.jesuslcorominas.mesademando.core.diplomacy.WarEntryCause
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.EngineRejection
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.NationStatus
import com.jesuslcorominas.mesademando.core.game.ReplayResult
import com.jesuslcorominas.mesademando.core.game.SavedGame
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.game.json.InvalidGameDocumentException
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.AA
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.BB
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.NN
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.RR
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.counter
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.move
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

class MovementSupportTest {
    private val context = MovementWorld.context()
    private val graph = context.movementGraph

    // --- MapGraph ---

    @Test
    fun theGraphIsBuiltOncePerContext() {
        assertSame(graph, context.movementGraph)
        assertEquals(context.map.hexes.size, graph.size)
    }

    @Test
    fun theGraphKnowsNeighboursTerrainMountainsRiversAndOwners() {
        val at = graph.indexOf(HexCoord(1, 0))

        val neighbors = (0 until MapGraph.DIRECTIONS).map { graph.neighbor(at, it) }
        val riverSides = (0 until MapGraph.DIRECTIONS).filter { graph.hasRiver(at, it) }

        assertEquals(
            HexCoord(1, 0).neighbors().map { if (it in context.map) graph.indexOf(it) else MapGraph.NONE },
            neighbors,
        )
        assertEquals(listOf(0), riverSides)
        assertEquals(Terrain.LAKE, graph.terrainOf(graph.indexOf(HexCoord(1, 1))))
        assertTrue(graph.isMountain(graph.indexOf(HexCoord(3, 1))))
        assertEquals(MapGraph.NONE, graph.nationIndexOf(graph.indexOf(MovementWorld.STRAIT)))
        assertEquals(BB, graph.nations[graph.nationIndexOf(graph.indexOf(HexCoord(6, 2)))])
        assertEquals(MapGraph.NONE, graph.indexOf(HexCoord(20, 20)))
    }

    // --- DiplomaticBelligerence ---

    @Test
    fun enemiesAreNationsAtWarOnSidesThatAreNotAllied() {
        val state = MovementWorld.state(context, emptyMap())
        val ussrAtWar = state.withNation(RR, NationStatus(Side.USSR, atWar = true))

        assertTrue(DiplomaticBelligerence.areEnemies(state, AA, BB))
        assertFalse(DiplomaticBelligerence.areEnemies(state, AA, RR))
        assertFalse(DiplomaticBelligerence.areEnemies(state, AA, NN))
        assertTrue(DiplomaticBelligerence.areEnemies(ussrAtWar, AA, RR))
        assertFalse(DiplomaticBelligerence.areEnemies(ussrAtWar, BB, RR))
    }

    @Test
    fun whoMayEnterWhichTerritory() {
        val state = MovementWorld.state(context, emptyMap())

        fun may(
            mover: NationId,
            owner: NationId,
        ) = DiplomaticBelligerence.mayEnterTerritoryOf(context, state, mover, owner)

        assertTrue(may(AA, AA))
        assertTrue(may(AA, BB), "an enemy at war")
        assertTrue(may(AA, NN), "a neutral can be attacked")
        assertTrue(may(AA, RR), "the USSR enters the war if attacked")
        assertTrue(may(BB, RR), "allied")
        assertTrue(may(RR, RR), "out of the war it stays at home")
        assertFalse(may(RR, BB), "allied, but out of the war")
        assertFalse(may(RR, NN), "out of the war it cannot attack")
        assertFalse(may(RR, AA))

        val ussrAtWar = state.withNation(RR, NationStatus(Side.USSR, atWar = true))
        assertTrue(
            DiplomaticBelligerence.mayEnterTerritoryOf(context, ussrAtWar, RR, BB),
            "allied, once at war",
        )
    }

    // --- Entering territories ---

    private class RecordingBelligerence(
        private val refuse: HexCoord? = null,
    ) : Belligerence by DiplomaticBelligerence {
        val entered = mutableListOf<HexCoord>()

        override fun enter(
            context: GameContext,
            state: GameState,
            mover: NationId,
            hex: HexCoord,
        ): ActionResult {
            entered += hex
            if (hex == refuse) return ActionResult.Rejected(MovementRejection.ForbiddenTerritory(hex))
            return ActionResult.Applied(state, listOf(Entered(hex)))
        }
    }

    private data class Entered(
        val hex: HexCoord,
    ) : GameEvent

    @Test
    fun eachLandHexOfThePathIsEnteredInOrderAfterTheMove() {
        val land = counter(AA, 'L', 1)
        val state = MovementWorld.state(context, mapOf(land to HexCoord(3, 0)))
        val path = listOf(HexCoord(4, 0), HexCoord(5, 0), HexCoord(6, 0))
        val belligerence = RecordingBelligerence()

        val result =
            Movement.resolve(
                context,
                state,
                move(Side.AXIS, land, *path.toTypedArray()),
                StandardRuleset.MOVEMENT,
                belligerence,
            )

        assertEquals(path, belligerence.entered)
        assertEquals(path.map(::Entered), assertIs<ActionResult.Applied>(result).events.filterIsInstance<Entered>())
    }

    @Test
    fun aRefusedEntryRejectsTheWholeMove() {
        val land = counter(AA, 'L', 1)
        val state = MovementWorld.state(context, mapOf(land to HexCoord(3, 0)))
        val belligerence = RecordingBelligerence(refuse = HexCoord(5, 0))

        val result =
            Movement.resolve(
                context,
                state,
                move(Side.AXIS, land, HexCoord(4, 0), HexCoord(5, 0), HexCoord(6, 0)),
                StandardRuleset.MOVEMENT,
                belligerence,
            )

        assertEquals(
            MovementRejection.ForbiddenTerritory(HexCoord(5, 0)),
            assertIs<ActionResult.Rejected>(result).reason,
        )
    }

    @Test
    fun aSeaPathEntersNoTerritory() {
        val naval = counter(AA, 'N', 1)
        val state = MovementWorld.state(context, mapOf(naval to HexCoord(0, 3)))
        val belligerence = RecordingBelligerence()

        Movement.resolve(
            context,
            state,
            move(Side.AXIS, naval, HexCoord(1, 3), HexCoord(2, 3)),
            StandardRuleset.MOVEMENT,
            belligerence,
        )

        assertTrue(belligerence.entered.isEmpty())
    }

    @Test
    fun anAircraftFlyingOverANeutralAndLandingAtHomeEntersOnlyItsOwnTerritory() {
        val air = counter(BB, 'A', 1)
        val state = MovementWorld.state(context, mapOf(air to HexCoord(5, 3)), Side.WESTERN_ALLIES)
        val belligerence = RecordingBelligerence()

        val result =
            Movement.resolve(
                context,
                state,
                move(Side.WESTERN_ALLIES, air, HexCoord(5, 4), HexCoord(6, 3), HexCoord(6, 2)),
                StandardRuleset.MOVEMENT,
                belligerence,
            )

        assertIs<ActionResult.Applied>(result)
        assertEquals(listOf(HexCoord(6, 2)), belligerence.entered, "flying over Neutria is not entering it")
    }

    @Test
    fun anAircraftLandingInANeutralEntersIt() {
        val air = counter(BB, 'A', 1)
        val state = MovementWorld.state(context, mapOf(air to HexCoord(5, 3)), Side.WESTERN_ALLIES)
        val belligerence = RecordingBelligerence()

        Movement.resolve(
            context,
            state,
            move(Side.WESTERN_ALLIES, air, HexCoord(5, 4), HexCoord(5, 5)),
            StandardRuleset.MOVEMENT,
            belligerence,
        )

        assertEquals(listOf(HexCoord(5, 5)), belligerence.entered)
    }

    @Test
    fun aForbiddenTerritoryCanBeFlownOverButNotLandedIn() {
        val air = counter(BB, 'A', 1)
        val state = MovementWorld.state(context, mapOf(air to HexCoord(5, 3)), Side.WESTERN_ALLIES)
        val noNeutria =
            object : Belligerence by DiplomaticBelligerence {
                override fun mayEnterTerritoryOf(
                    context: GameContext,
                    state: GameState,
                    mover: NationId,
                    owner: NationId,
                ) = owner != NN && DiplomaticBelligerence.mayEnterTerritoryOf(context, state, mover, owner)
            }

        val reach = Movement.reachable(context, state, air, noNeutria)!!
        val landing =
            Movement.resolve(
                context,
                state,
                move(Side.WESTERN_ALLIES, air, HexCoord(5, 4)),
                StandardRuleset.MOVEMENT,
                noNeutria,
            )

        assertTrue(HexCoord(6, 2) in reach)
        val overflight =
            Movement.resolve(
                context,
                state,
                move(Side.WESTERN_ALLIES, air, HexCoord(5, 4), HexCoord(6, 3), HexCoord(6, 2)),
                StandardRuleset.MOVEMENT,
                noNeutria,
            )
        assertIs<ActionResult.Applied>(overflight)
        assertTrue(reach.destinations.keys.none { context.map.territoryAt(it)?.nation == NN })
        assertEquals(
            MovementRejection.ForbiddenTerritory(HexCoord(5, 4)),
            assertIs<ActionResult.Rejected>(landing).reason,
        )
    }

    @Test
    fun withRealDiplomacyFlyingOverANeutralLeavesItOutOfTheWar() {
        val air = counter(BB, 'A', 1)
        val state = MovementWorld.state(context, mapOf(air to HexCoord(5, 3)), Side.WESTERN_ALLIES)

        val result =
            GameEngine(
                context,
            ).apply(state, move(Side.WESTERN_ALLIES, air, HexCoord(5, 4), HexCoord(6, 3), HexCoord(6, 2)))

        val after = assertIs<ActionResult.Applied>(result)
        assertEquals(NationStatus(Side.NEUTRAL, atWar = false), after.state.nations[NN])
        assertTrue(after.events.none { it is DiplomacyEvent.NationEnteredWar })
    }

    @Test
    fun withRealDiplomacyLandingInANeutralBringsItIntoTheWar() {
        val air = counter(BB, 'A', 1)
        val state = MovementWorld.state(context, mapOf(air to HexCoord(5, 3)), Side.WESTERN_ALLIES)

        val result = GameEngine(context).apply(state, move(Side.WESTERN_ALLIES, air, HexCoord(5, 4)))

        val after = assertIs<ActionResult.Applied>(result)
        assertEquals(NationStatus(Side.AXIS, atWar = true), after.state.nations[NN])
        assertEquals(
            listOf(DiplomacyEvent.NationEnteredWar(NN, Side.AXIS, WarEntryCause.Attacked(BB))),
            after.events.filterIsInstance<DiplomacyEvent.NationEnteredWar>(),
        )
    }

    @Test
    fun withRealDiplomacySailingIsNoEntryButSteppingIntoSovietLandIs() {
        val naval = counter(AA, 'N', 1)
        val state = MovementWorld.state(context, mapOf(naval to HexCoord(2, 3)))

        val sailing = GameEngine(context).apply(state, move(Side.AXIS, naval, HexCoord(3, 3), MovementWorld.STRAIT))
        val stepping = DiplomaticBelligerence.enter(context, state, AA, HexCoord(3, 4))

        assertEquals(false, assertIs<ActionResult.Applied>(sailing).state.nations[RR]?.atWar, "the sea is nobody's")
        assertTrue(DiplomaticBelligerence.mayEnterTerritoryOf(context, state, AA, RR))
        assertEquals(true, assertIs<ActionResult.Applied>(stepping).state.nations[RR]?.atWar)
    }

    @Test
    fun calledDirectlyAnEmptyOrOffBoardPathIsRejectedNotThrown() {
        val land = counter(AA, 'L', 1)
        val state = MovementWorld.state(context, mapOf(land to HexCoord(0, 0)))

        val empty = Movement.resolve(context, state, move(Side.AXIS, land), StandardRuleset.MOVEMENT)
        val off = Movement.resolve(context, state, move(Side.AXIS, land, HexCoord(-1, 0)), StandardRuleset.MOVEMENT)

        assertEquals(EngineRejection.EmptyPath, assertIs<ActionResult.Rejected>(empty).reason)
        assertEquals(EngineRejection.HexNotOnMap(HexCoord(-1, 0)), assertIs<ActionResult.Rejected>(off).reason)
    }

    // --- Saved state ---

    @Test
    fun theMovementLogTravelsInTheJson() {
        val land = counter(AA, 'L', 1)
        val state = MovementWorld.state(context, mapOf(land to HexCoord(3, 0), counter(BB, 'L', 1) to HexCoord(5, 1)))
        val moved =
            assertIs<ActionResult.Applied>(
                GameEngine(context).apply(state, move(Side.AXIS, land, HexCoord(4, 0), HexCoord(4, 1))),
            ).state

        val text = GameJson.encodeState(moved)

        assertTrue("\"moved\":[\"AA-L01\"]" in text)
        assertTrue("\"mustAttack\":[{\"counter\":\"AA-L01\",\"targets\":[{\"q\":5,\"r\":1}]}]" in text)
        assertEquals(moved, GameJson.decodeState(text))
        assertFalse("moved" in GameJson.encodeState(state), "an empty log is not written")
    }

    @Test
    fun anInconsistentMovementLogIsRejected() {
        val land = counter(AA, 'L', 1)
        val state = MovementWorld.state(context, mapOf(land to HexCoord(3, 0)))
        val valid = GameJson.encodeState(state.copy(movement = MovementLog(moved = setOf(land))))

        val broken =
            listOf(
                valid.replace("\"moved\":[\"AA-L01\"]", "\"moved\":[\"AA-L01\",\"AA-L01\"]"),
                valid.replace(
                    "\"moved\":[\"AA-L01\"]",
                    "\"mustAttack\":[{\"counter\":\"AA-L01\",\"targets\":[{\"q\":5,\"r\":1}]}]",
                ),
                valid.replace(
                    "\"moved\":[\"AA-L01\"]",
                    "\"moved\":[\"AA-L01\"],\"mustAttack\":[{\"counter\":\"AA-L01\",\"targets\":[]}]",
                ),
            )

        for (text in broken) {
            assertTrue(text != valid)
            assertFailsWith<InvalidGameDocumentException>(text) { GameJson.decodeState(text) }
        }
    }

    @Test
    fun aGameWithMovesReplaysTheSameFromJson() {
        val land = counter(AA, 'L', 1)
        val naval = counter(AA, 'N', 1)
        val initial =
            MovementWorld.state(
                context,
                mapOf(
                    land to HexCoord(3, 0),
                    naval to HexCoord(0, 3),
                    counter(BB, 'L', 1) to HexCoord(5, 1),
                    counter(BB, 'L', 2) to HexCoord(5, 2),
                ),
            )
        val actions =
            listOf(
                move(Side.AXIS, land, HexCoord(4, 0), HexCoord(4, 1)),
                move(Side.AXIS, naval, HexCoord(1, 3), HexCoord(2, 3), HexCoord(3, 3), MovementWorld.STRAIT),
                GameAction.EndPhase(Side.AXIS),
            )
        val engine = GameEngine(context)

        val direct = assertIs<ReplayResult.Completed>(engine.replay(initial, actions)).state
        val loaded = GameJson.decodeSavedGame(GameJson.encodeSavedGame(SavedGame(initial, actions)))
        val again = assertIs<ReplayResult.Completed>(engine.replay(loaded)).state

        assertEquals(direct, again)
        assertEquals(setOf(land, naval), direct.movement.mustAttack.keys)
    }
}

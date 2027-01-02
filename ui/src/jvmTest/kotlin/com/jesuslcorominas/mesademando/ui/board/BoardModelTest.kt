package com.jesuslcorominas.mesademando.ui.board

import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.CityKind
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.HexEdge
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.nation.isAlliedWith
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class BoardModelTest {
    private val board = RealData.board
    private val map = board.context.map
    private val layers = board.mapLayers
    private val start: GameState by lazy { AutoDeployment.start(board.context, SampleCampaign.SEED) }

    /** Every side of the map once, with the hex on the other side if it is on the map. */
    private val allSides: List<Pair<HexCoord, HexCoord>> by lazy {
        map.hexes
            .flatMap { hex -> hex.coord.neighbors().map { hex.coord to it } }
            .distinctBy { (a, b) -> HexEdge.of(a, b) }
    }

    @Test
    fun coastBordersRiversAndGridComeFromTheSidesOfTheMap() {
        fun terrain(c: HexCoord) = map.hex(c)?.terrain
        val coast =
            allSides.count { (a, b) ->
                setOf(terrain(a), terrain(b)).let {
                    Terrain.LAND in it &&
                        (Terrain.SEA in it || Terrain.LAKE in it)
                }
            }
        val borders =
            allSides.count { (a, b) ->
                val ta = map.territoryAt(a)
                val tb = map.territoryAt(b)
                ta != null && tb != null && ta.nation != tb.nation
            }
        assertEquals(coast, layers.coast.size)
        assertEquals(borders, layers.nationBorders.size)
        assertEquals(map.rivers.size, layers.rivers.size)
        assertEquals(371, layers.rivers.size)
        val sideCount = layers.seaGrid.size + layers.landGrid.size + layers.coast.size
        assertEquals(allSides.size, sideCount, "every side is sea grid, land grid or coast")
    }

    @Test
    fun noSideIsListedTwice() {
        for (edges in listOf(layers.seaGrid, layers.landGrid, layers.coast, layers.nationBorders, layers.rivers)) {
            assertEquals(edges.size, edges.toSet().size)
        }
    }

    @Test
    fun mapFeaturesComeFromTheHexes() {
        assertEquals(map.hexes.count { it.terrain == Terrain.LAKE }, layers.lakes.size)
        assertEquals(map.hexes.count { it.mountain }, layers.mountains.size)
        assertEquals(map.hexes.count { it.strait != null }, layers.straits.size)
        assertEquals(map.hexes.count { it.city != null }, layers.cities.size)
        assertEquals(map.hexes.count { it.isLand }, layers.land.size)
    }

    @Test
    fun offPlayCellsAreTheFrameCellsThatAreNotOnTheMap() {
        val frame = MapLayers.frameCells(board.geometry).toSet()
        assertTrue(map.hexes.all { it.coord in frame }, "every hex of the map is inside the frame")
        assertEquals(frame.size - map.hexes.size, layers.offPlay.size)
        assertTrue(layers.offPlay.none { it in map })
    }

    @Test
    fun everyLandHexOfANationInTheGameHasAControllingSide() {
        val game = GameLayers.of(board.context, start, layers)
        for (coord in layers.land) {
            val nation = map.territoryAt(coord)!!.nation
            if (start.sideOfOrNull(nation) != null) assertTrue(coord in game.control, "$coord has no side")
        }
    }

    @Test
    fun theFrontSeparatesSidesThatAreNotAllied() {
        val game = GameLayers.of(board.context, start, layers)
        assertTrue(game.front.isNotEmpty())
        for (edge in game.front) {
            val a = game.control.getValue(edge.first)
            val b = game.control.getValue(edge.second)
            assertTrue(a != b && !a.isAlliedWith(b), "$edge between $a and $b")
        }
    }

    @Test
    fun theFrontMovesWhenANationChangesSide() {
        val poland = NationId("POL")
        val before = GameLayers.of(board.context, start, layers)
        val status = start.nations.getValue(poland)
        val switched = start.withNation(poland, status.copy(side = start.sideOf(NationId("DEU"))))
        val after = GameLayers.of(board.context, switched, layers)
        assertNotEquals(before.front.toSet(), after.front.toSet())
        val polishHexes = map.territoriesOf(poland).flatMap { map.hexesOf(it.id) }
        assertTrue(polishHexes.all { after.control[it] == start.sideOf(NationId("DEU")) })
    }

    @Test
    fun aCityChangingHandsChangesTheControlOfItsHex() {
        val poland = NationId("POL")
        val capital =
            map
                .territoriesOf(poland)
                .flatMap { map.hexesOf(it.id) }
                .first { map.hex(it)?.city?.kind == CityKind.NATIONAL_CAPITAL }
        val city = map.hex(capital)!!.city!!.id
        val taken = start.withCityOwner(city, NationId("DEU"))
        val before = GameLayers.of(board.context, start, layers)
        val after = GameLayers.of(board.context, taken, layers)
        assertEquals(start.sideOf(poland), before.control[capital])
        assertEquals(start.sideOf(NationId("DEU")), after.control[capital])
        assertNotEquals(before.front.toSet(), after.front.toSet())
    }

    @Test
    fun stacksHoldEveryCounterOnTheMap() {
        val game = GameLayers.of(board.context, start, layers)
        val onMap = start.counters.values.count { it is CounterLocation.OnMap }
        assertTrue(onMap > 0)
        assertEquals(onMap, game.stacks.sumOf { it.count })
        assertEquals(
            game.stacks.size,
            game.stacks
                .map { it.coord }
                .toSet()
                .size,
        )
    }

    @Test
    fun objectivesAreTheCitiesOfTheVictoryConditionsOfTheRules() {
        // The Classic preset wins with 9 of the 22 national capitals: those are its objectives.
        val classic = GameLayers.of(board.context, start, layers).objectives
        assertEquals(22, classic.size)
        assertTrue(layers.cities.map { it.id }.containsAll(classic))

        val advanced =
            kotlinx.coroutines.runBlocking {
                BoardData.load(SampleCampaign.ids.copy(ruleset = "europe-1939-advanced")) { RealData.read(it) }
            }
        val advancedStart = AutoDeployment.start(advanced.context, SampleCampaign.SEED)
        val objectives = GameLayers.of(advanced.context, advancedStart, advanced.mapLayers).objectives
        assertEquals(
            advanced.context.cityVictory
                .flatMap { it.cities }
                .toSet(),
            objectives.toSet(),
        )
        assertTrue(layers.cities.map { it.id }.containsAll(objectives))
    }

    @Test
    fun theAutoDeploymentSpreadsOverEachTerritory() {
        val game = GameLayers.of(board.context, start, layers)
        val biggest = game.stacks.maxOf { it.count }
        assertTrue(biggest <= 3, "largest stack has $biggest counters")
    }

    @Test
    fun aDifferentMapGivesItsOwnLayers() {
        // Two nations side by side, a lake and the sea: nothing of Europe is assumed.
        val small =
            MapJson.decode(
                """
                {"formatVersion":1,"id":"tiny","name":"Tiny",
                 "territories":[{"id":"AA","nation":"AA","kind":"homeland","name":"A"},{"id":"BB","nation":"BB","kind":"homeland","name":"B"}],
                 "hexes":[
                   {"q":1,"r":1,"terrain":"land","territory":"AA"},
                   {"q":2,"r":1,"terrain":"land","territory":"BB"},
                   {"q":3,"r":1,"terrain":"sea"},
                   {"q":1,"r":2,"terrain":"lake"}
                 ],
                 "rivers":[{"a":[1,1],"b":[2,1]}]}
                """.trimIndent(),
            )
        val tiny = MapLayers.of(small, board.geometry)
        assertEquals(listOf(HexEdge.of(HexCoord(1, 1), HexCoord(2, 1))), tiny.nationBorders)
        assertEquals(1, tiny.rivers.size)
        // The lake touches both land hexes, and one of them touches the sea.
        assertEquals(3, tiny.coast.size, "land against sea and land against lake")
        assertEquals(listOf(HexCoord(1, 2)), tiny.lakes)
        assertEquals(MapLayers.frameCells(board.geometry).size - 4, tiny.offPlay.size)
        assertTrue(tiny.cities.isEmpty())
    }

    @Test
    fun theSampleGameUsesOnlySidesTheStyleKnows() {
        val game = GameLayers.of(board.context, start, layers)
        val sides = game.control.values.toSet() + game.stacks.map { it.top.side }
        for (side in sides) board.style.side(side)
        assertTrue(Side.entries.all { BoardStyle.keyOf(it) in board.style.sides })
    }
}

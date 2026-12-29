package com.jesuslcorominas.mesademando.ui.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.jesuslcorominas.mesademando.core.map.HexEdge
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.onScene
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/** The board of a scenario with a region: the whole map, with the playable area marked; the campaign as always. */
class ScenarioBoardTest {
    private val scenario = RealData.scenarioBoard
    private val campaign = RealData.board

    @Test
    fun theWholeMapIsDrawnAndWhatIsOutsideTheAreaIsVeiled() {
        val context = scenario.context
        val layers = scenario.mapLayers
        val outside =
            context.fullMap.hexes
                .map { it.coord }
                .filter { it !in context.map }

        assertTrue(outside.isNotEmpty())
        assertEquals(outside.toSet(), layers.outsideScenario.toSet())
        assertEquals(outside.size, layers.outsideScenario.size)
        // The usual layers cover the whole map, not only the area.
        assertEquals(context.fullMap.hexes.count { it.isLand }, layers.land.size)
        assertEquals(campaign.mapLayers.coast, layers.coast)
        assertEquals(campaign.mapLayers.offPlay, layers.offPlay)
    }

    @Test
    fun theLimitIsEverySideBetweenTheAreaAndTheRest() {
        val area = scenario.context.map
        val expected =
            area.hexes
                .flatMap { hex ->
                    hex.coord
                        .neighbors()
                        .filter { it !in area }
                        .map { HexEdge.of(hex.coord, it) }
                }.toSet()

        assertEquals(expected, scenario.mapLayers.scenarioBoundary.toSet())
        assertEquals(expected.size, scenario.mapLayers.scenarioBoundary.size)
    }

    @Test
    fun theCameraFramesTheArea() {
        val bounds = scenario.cameraBounds
        val relief = scenario.geometry.bounds

        assertTrue(bounds.width < relief.width && bounds.height < relief.height, "$bounds")
        for (hex in scenario.context.map.hexes) {
            assertTrue(bounds.contains(scenario.geometry.center(hex.coord)), "${hex.coord}")
        }
    }

    @Test
    fun hexesOutsideTheAreaHaveNoControlTint() {
        val state = AutoDeployment.start(scenario.context, SampleCampaign.SEED)
        val game = GameLayers.of(scenario.context, state, scenario.mapLayers)
        val area = scenario.context.map

        assertTrue(game.control.isNotEmpty())
        assertTrue(game.control.keys.all { it in area })
    }

    @Test
    fun theCampaignHasNoVeilNorLimitAndFramesTheWholeRelief() {
        assertTrue(campaign.mapLayers.outsideScenario.isEmpty())
        assertTrue(campaign.mapLayers.scenarioBoundary.isEmpty())
        assertEquals(campaign.geometry.bounds, campaign.cameraBounds)
    }

    /**
     * In every game of the data, the first view shows all the playable area and, past the map, only its margin or
     * what the whole map lacks to fill the window, the same on both sides.
     */
    @Test
    fun theFirstViewShowsTheAreaAndNoMoreThanTheMapLeavesOver() {
        for ((id, data) in games) {
            for (window in WINDOWS) {
                val view = cameraIn(data, window).state.worldViewport(window)
                val map = data.geometry.bounds
                val area = data.cameraBounds
                val what = "$id in $window: $view"
                assertTrue(view.left <= area.left && view.right >= area.right, what)
                assertTrue(view.top <= area.top && view.bottom >= area.bottom, what)
                val margin = data.geometry.hexWidth / 2f
                val sides = maxOf(margin, (view.width - map.width) / 2f) + TOLERANCE
                val ends = maxOf(margin, (view.height - map.height) / 2f) + TOLERANCE
                assertTrue(map.left - view.left <= sides && view.right - map.right <= sides, what)
                assertTrue(map.top - view.top <= ends && view.bottom - map.bottom <= ends, what)
            }
        }
    }

    /**
     * Where the area just fills the window, rounding can leave the lowest offset above the highest: it depends on the
     * exact pixels, so these are sizes where it happens or that phones have.
     */
    @Test
    fun theBoardIsFramedInAnySizeInPixels() {
        for ((id, data) in games) {
            for (window in PIXEL_SIZES) {
                val area = data.cameraBounds
                val camera = runCatching { cameraIn(data, window) }.getOrElse { fail("$id in $window", it) }
                val view = camera.state.worldViewport(window)
                val what = "$id in $window: $view"
                assertTrue(view.left <= area.left && view.right >= area.right, what)
                assertTrue(view.top <= area.top && view.bottom >= area.bottom, what)
            }
        }
    }

    /** The zoom buttons cover the bottom right corner of the board: zooming in brings any playable hex clear of them. */
    @Test
    fun everyPlayableHexCanBeBroughtClearOfTheZoomButtons() {
        for ((id, data) in games) {
            for (window in WINDOWS) {
                val camera = cameraIn(data, window)
                for (hex in data.context.map.hexes) {
                    camera.centreOn(data.geometry.center(hex.coord), MAX_HEX)
                    val at = camera.state.toScreen(data.geometry.center(hex.coord))
                    val what = "$id ${hex.coord} in $window: $at"
                    assertTrue(Rect(Offset.Zero, window).contains(at), what)
                    assertTrue(at.x < window.width - BUTTONS_WIDTH || at.y < window.height - BUTTONS_HEIGHT, what)
                }
            }
        }
    }

    /** The games of the data by id, on their board. */
    private val games: Map<String, BoardData> by lazy {
        GameLibrary.of(TestData.documents()).setups.associate { playable ->
            val session = NewGameModel.initial(GameLibrary(listOf(playable))).start(seed = 5)
            playable.setup.id to runBlocking { BoardData.forGame(session.context) { RealData.read(it) } }
        }
    }

    /** The camera the app gives the board of [data], in a board of [window] at density 1. */
    private fun cameraIn(
        data: BoardData,
        window: Size,
    ): BoardCamera {
        lateinit var camera: BoardCamera
        onScene(1, 1, content = { camera = rememberBoardCamera(data) }) { it.render().close() }
        camera.setViewport(window, MAX_HEX)
        return camera
    }

    private companion object {
        /** The board in a phone in portrait and landscape, a tablet and a wide window, without panel nor bar. */
        val WINDOWS = listOf(Size(390f, 351f), Size(544f, 345f), Size(980f, 755f), Size(1700f, 865f))

        /** Sizes that made the camera fail, and boards of usual phones and tablets, from 720 to 1440 pixels wide. */
        val PIXEL_SIZES =
            listOf(390f to 355f, 412f to 456f, 780f to 802f, 412f to 915f, 720f to 700f, 720f to 1600f)
                .plus(listOf(1080f to 1023f, 1080f to 1200f, 1080f to 2340f, 1080f to 2400f, 1200f to 931f))
                .plus(listOf(1170f to 1053f, 1290f to 1420f, 1290f to 2796f, 1440f to 1606f))
                .plus(listOf(1440f to 3120f, 2340f to 1080f))
                .map { (width, height) -> Size(width, height) }
        const val MAX_HEX = 96f
        const val TOLERANCE = 0.05f

        /** The two buttons of 44 dp, with the space between them and to the edges. */
        const val BUTTONS_WIDTH = 60f
        const val BUTTONS_HEIGHT = 112f
    }
}

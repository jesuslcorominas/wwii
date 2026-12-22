package com.jesuslcorominas.mesademando.ui.board

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.jesuslcorominas.mesademando.core.map.CityKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * City labels with the farthest zoom of a 360 × 640 dp screen: in a scenario a label is veiled whole when
 * its city is outside the playable area, and one inside is never left out for one outside.
 */
class BoardLabelsTest {
    private val density = Density(SMALL_DENSITY)
    private val size = Size(SMALL_WIDTH_DP * SMALL_DENSITY, SMALL_HEIGHT_DP * SMALL_DENSITY)

    private fun painterOf(data: BoardData): BoardPainter {
        val measurer = TextMeasurer(createFontFamilyResolver(), density, LayoutDirection.Ltr)
        return BoardPainter(data, measurer, density)
    }

    private fun cameraOf(data: BoardData): CameraState =
        CameraLimits(size, data.cameraBounds, data.geometry.hexWidth, MAX_HEX_DP * SMALL_DENSITY).fit()

    private fun gameOf(data: BoardData): GameLayers {
        val state = AutoDeployment.start(data.context, SampleCampaign.SEED)
        return GameLayers.of(data.context, state, data.mapLayers)
    }

    private fun labelsOf(
        data: BoardData,
        occupied: Rect? = null,
    ): List<PlacedLabel> = painterOf(data).placeLabels(cameraOf(data), size, gameOf(data), occupied)

    /** 0 for the capitals of major nations, then other national capitals, territory capitals, objectives. */
    private fun priorityOf(
        label: PlacedLabel,
        game: GameLayers,
    ): Int =
        when {
            label.city.id in game.majorCapitals -> 0
            label.city.kind == CityKind.NATIONAL_CAPITAL -> 1
            label.city.kind == CityKind.TERRITORY_CAPITAL -> 2
            label.city.id in game.objectives -> 3
            else -> 4
        }

    @Test
    fun aLabelIsVeiledWhenItsCityIsOutsideTheArea() {
        val scenario = RealData.scenarioBoard
        val outside = scenario.mapLayers.outsideScenario.toSet()
        val labels = labelsOf(scenario)

        assertTrue(labels.any { it.veiled } && labels.any { !it.veiled }, labels.joinToString { it.city.name })
        for (label in labels) assertEquals(label.city.coord in outside, label.veiled, label.city.name)
    }

    @Test
    fun theLabelsInsideTheAreaArePlacedBeforeAnyOutside() {
        val labels = labelsOf(RealData.scenarioBoard)

        val firstVeiled = labels.indexOfFirst { it.veiled }
        val lastClear = labels.indexOfLast { !it.veiled }
        assertTrue(firstVeiled > lastClear, labels.joinToString { "${it.city.name}:${it.veiled}" })
    }

    @Test
    fun someVeiledLabelCrossesTheLimitAndIsStillWhole() {
        val scenario = RealData.scenarioBoard
        val camera =
            CameraLimits(size, scenario.cameraBounds, scenario.geometry.hexWidth, MAX_HEX_DP * SMALL_DENSITY).fit()
        val insideCentres =
            scenario.context.map.hexes
                .map { camera.toScreen(scenario.geometry.center(it.coord)) }

        val crossing =
            labelsOf(scenario).filter { label -> label.veiled && insideCentres.any { label.box.contains(it) } }

        assertTrue(crossing.isNotEmpty())
    }

    @Test
    fun theCampaignHasNoVeiledLabelAndKeepsTheLabelPriority() {
        val campaign = RealData.board
        val game = gameOf(campaign)
        val labels = labelsOf(campaign)

        assertTrue(labels.isNotEmpty())
        assertTrue(labels.none { it.veiled })
        assertTrue(game.majorCapitals.isNotEmpty())
        val priorities = labels.map { priorityOf(it, game) }
        assertEquals(priorities.sorted(), priorities)
    }

    @Test
    fun inTheScenarioTheCapitalsOfMajorNationsGoFirstInsideAndOutside() {
        val scenario = RealData.scenarioBoard
        val game = gameOf(scenario)
        val labels = labelsOf(scenario)

        for (veiled in listOf(false, true)) {
            val priorities = labels.filter { it.veiled == veiled }.map { priorityOf(it, game) }
            assertEquals(priorities.sorted(), priorities, "veiled=$veiled")
        }
        // The capital of a major nation inside the area is no longer left out for a smaller one.
        val berlin = scenario.mapLayers.cities.single { it.id.value == "berlin" }
        assertTrue(berlin.id in game.majorCapitals)
        assertTrue(labels.any { it.city == berlin }, labels.joinToString { it.city.name })
    }

    @Test
    fun theLabelsAreACopyThatTheNextPlacementDoesNotChange() {
        val scenario = RealData.scenarioBoard
        val painter = painterOf(scenario)
        val game = gameOf(scenario)
        val camera = cameraOf(scenario)
        val first = painter.placeLabels(camera, size, game)
        val names = first.map { it.city.name }

        painter.placeLabels(camera.copy(scale = camera.scale * 2f), size, game)

        assertEquals(names, first.map { it.city.name })
    }

    @Test
    fun noLabelGoesUnderTheControlsOverTheBoard() {
        val scenario = RealData.scenarioBoard
        val free = labelsOf(scenario)
        val covered = free.first()
        val controls = covered.box

        val labels = labelsOf(scenario, controls)

        assertTrue(labels.none { it.box.overlaps(controls) }, labels.joinToString { "${it.city.name}:${it.box}" })
        // The label the controls covered goes above its mark if it fits there.
        labels.firstOrNull { it.city == covered.city }?.let { assertTrue(it.box.bottom <= covered.box.top) }
    }

    private companion object {
        const val SMALL_WIDTH_DP = 360f
        const val SMALL_HEIGHT_DP = 640f
        const val SMALL_DENSITY = 2f

        // The nearest zoom of the board (Board.kt), which only bounds the camera here.
        const val MAX_HEX_DP = 96f
    }
}

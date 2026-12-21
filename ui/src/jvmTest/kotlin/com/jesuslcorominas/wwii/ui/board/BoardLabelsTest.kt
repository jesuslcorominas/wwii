package com.jesuslcorominas.wwii.ui.board

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.jesuslcorominas.wwii.core.map.CityKind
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

    private fun labelsOf(data: BoardData): List<PlacedLabel> {
        val measurer = TextMeasurer(createFontFamilyResolver(), density, LayoutDirection.Ltr)
        val painter = BoardPainter(data, measurer, density)
        val camera =
            CameraLimits(size, data.cameraBounds, data.geometry.hexWidth, MAX_HEX_DP * SMALL_DENSITY).fit()
        val state = AutoDeployment.start(data.context, SampleCampaign.SEED)
        val game = GameLayers.of(data.context, state, data.mapLayers)
        return painter.placeLabels(camera, size, game).toList()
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
        val state = AutoDeployment.start(campaign.context, SampleCampaign.SEED)
        val objectives = GameLayers.of(campaign.context, state, campaign.mapLayers).objectives
        val labels = labelsOf(campaign)

        assertTrue(labels.isNotEmpty())
        assertTrue(labels.none { it.veiled })
        val priorities =
            labels.map {
                when {
                    it.city.kind == CityKind.NATIONAL_CAPITAL -> 0
                    it.city.kind == CityKind.TERRITORY_CAPITAL -> 1
                    it.city.id in objectives -> 2
                    else -> 3
                }
            }
        assertEquals(priorities.sorted(), priorities)
    }

    private companion object {
        const val SMALL_WIDTH_DP = 360f
        const val SMALL_HEIGHT_DP = 640f
        const val SMALL_DENSITY = 2f

        // The nearest zoom of the board (Board.kt), which only bounds the camera here.
        const val MAX_HEX_DP = 96f
    }
}

package com.jesuslcorominas.mesademando.ui.board

import com.jesuslcorominas.mesademando.core.map.HexEdge
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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
}

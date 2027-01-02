package com.jesuslcorominas.mesademando.mapeditor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.jesuslcorominas.mesademando.core.map.City
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.Strait
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.mapeditor.model.Calibration
import com.jesuslcorominas.mesademando.mapeditor.model.MapFiles
import com.jesuslcorominas.mesademando.mapeditor.model.PlacedCity
import com.jesuslcorominas.mesademando.mapeditor.model.RetouchesFiles
import com.jesuslcorominas.mesademando.mapeditor.model.hexAt
import com.jesuslcorominas.mesademando.mapeditor.ui.EditorState
import com.jesuslcorominas.mesademando.mapeditor.ui.Tool
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EditorStateTest {
    private val testMapText = EditorStateTest::class.java.getResource("/test-map.json")!!.readText()

    private fun openTestMap(name: String = "map.json"): Pair<EditorState, File> {
        val dir = createTempDirectory("mapeditor").toFile().absoluteFile
        val file = File(dir, name).apply { writeText(testMapText) }
        val state = EditorState()
        state.canvasSize = Size(1000f, 800f)
        state.open(file)
        return state to file
    }

    private fun EditorState.screenOf(coord: HexCoord): Offset {
        val p = calibration.layout.center(coord)
        return Offset((p.x * scale).toFloat(), (p.y * scale).toFloat()) + offset
    }

    /** The middle of the side between two neighbouring hexes. */
    private fun EditorState.screenBetween(
        a: HexCoord,
        b: HexCoord,
    ): Offset = (screenOf(a) + screenOf(b)) / 2f

    private fun EditorState.click(coord: HexCoord) {
        startStroke(screenOf(coord))
        endStroke()
    }

    @Test
    fun aStraitIsOneUndoStep() {
        val (state, _) = openTestMap()
        val before = state.draft
        state.selectTool(Tool.STRAIT)
        state.click(HexCoord(1, 2))
        state.click(HexCoord(2, 1))
        state.click(HexCoord(0, 3))
        assertEquals(Strait(HexCoord(2, 1), HexCoord(0, 3)), state.draft.hexAt(HexCoord(1, 2))!!.strait)
        state.undo()
        assertEquals(before, state.draft)
        assertFalse(state.canUndo)
    }

    @Test
    fun aStraitNeedsTwoDifferentShores() {
        val (state, _) = openTestMap()
        state.selectTool(Tool.STRAIT)
        state.click(HexCoord(1, 2))
        state.click(HexCoord(2, 1))
        state.click(HexCoord(2, 1))
        assertNull(state.draft.hexAt(HexCoord(1, 2))!!.strait)
    }

    @Test
    fun aFastDragPaintsEveryHexInBetween() {
        val (state, _) = openTestMap()
        state.selectTool(Tool.SEA)
        state.startStroke(state.screenOf(HexCoord(0, 5)))
        state.strokeAt(state.screenOf(HexCoord(4, 5)))
        state.endStroke()
        (0..4).forEach { q -> assertEquals(Terrain.SEA, state.draft.hexAt(HexCoord(q, 5))?.terrain, "($q,5)") }
        state.undo()
        assertNull(state.draft.hexAt(HexCoord(2, 5)))
    }

    @Test
    fun savingToAnUnwritablePlaceKeepsTheChanges() {
        val (state, _) = openTestMap()
        state.selectTool(Tool.SEA)
        state.click(HexCoord(0, 5))
        val missingDir = File(createTempDirectory("mapeditor").toFile(), "missing/map.json")
        assertFalse(state.save(missingDir))
        assertTrue(state.dirty)
        assertTrue("No se pudo guardar" in state.status)
    }

    @Test
    fun openingAMissingFileReportsItWithoutCrashing() {
        val state = EditorState()
        state.open(File(createTempDirectory("mapeditor").toFile(), "nope.json"))
        assertTrue("No se pudo leer" in state.status)
    }

    @Test
    fun aBrokenCalibrationIsIgnoredWithAWarning() {
        val file = File(createTempDirectory("mapeditor").toFile(), "map.json").apply { writeText(testMapText) }
        Calibration.sidecarOf(file).writeText("""{"hexWidth": 0}""")
        val state = EditorState()
        state.open(file)
        assertEquals(Calibration(), state.calibration)
        assertTrue("calibración ignorada" in state.status)
        assertFalse(state.dirty)
    }

    @Test
    fun calibrationChangesAreSavedNextToTheMap() {
        val (state, file) = openTestMap()
        state.calibration = state.calibration.copy(originX = 123.0)
        assertTrue(state.dirty)
        assertTrue(state.save())
        assertEquals(testMapText, file.readText())
        assertEquals(123.0, Calibration.decode(Calibration.sidecarOf(file).readText()).originX)
        assertEquals(MapFiles.read(file), state.draft)
    }

    @Test
    fun undoAndRedoLeaveTheMapUnsaved() {
        val (state, _) = openTestMap()
        val original = state.draft
        state.undo()
        assertFalse(state.dirty, "nothing to undo changes nothing")
        state.selectTool(Tool.SEA)
        state.click(HexCoord(0, 5))
        val painted = state.draft
        assertTrue(state.save())
        state.undo()
        assertEquals(original, state.draft)
        assertTrue(state.dirty)
        assertTrue(state.canRedo)
        assertTrue(state.save())
        state.redo()
        assertEquals(painted, state.draft)
        assertTrue(state.dirty)
        assertFalse(state.canRedo)
    }

    @Test
    fun togglesActOncePerHexInAStrokeAndTheStrokeIsOneUndoStep() {
        val (state, _) = openTestMap()
        val before = state.draft
        state.selectTool(Tool.MOUNTAIN)
        state.startStroke(state.screenOf(HexCoord(2, 0)))
        state.strokeAt(state.screenOf(HexCoord(2, 0)))
        state.strokeAt(state.screenOf(HexCoord(3, 0)))
        state.strokeAt(state.screenOf(HexCoord(2, 0)))
        state.endStroke()
        assertTrue(state.draft.hexAt(HexCoord(2, 0))!!.mountain)
        assertTrue(state.draft.hexAt(HexCoord(3, 0))!!.mountain)
        state.undo()
        assertEquals(before, state.draft)
        assertFalse(state.canUndo)

        state.selectTool(Tool.AIRPORT)
        state.startStroke(state.screenOf(HexCoord(3, 1)))
        state.strokeAt(state.screenOf(HexCoord(3, 1)))
        state.endStroke()
        assertFalse(state.draft.hexAt(HexCoord(3, 1))!!.airport)
    }

    @Test
    fun aRiverSideTogglesOnceInAStroke() {
        val (state, _) = openTestMap()
        val before = state.draft
        val side = state.screenBetween(HexCoord(0, 0), HexCoord(1, 0))
        state.selectTool(Tool.RIVER)
        state.startStroke(side)
        state.strokeAt(side + Offset(1f, 0f))
        state.strokeAt(side)
        state.endStroke()
        assertEquals(before.rivers.size + 1, state.draft.rivers.size)
        state.undo()
        assertEquals(before, state.draft)
    }

    @Test
    fun theMapIsUnsavedAsSoonAsAStrokePaints() {
        val (state, _) = openTestMap()
        state.selectTool(Tool.SEA)
        state.startStroke(state.screenOf(HexCoord(0, 5)))
        assertTrue(state.dirty, "closing with the button still down must ask")
        state.endStroke()
        assertTrue(state.dirty)
    }

    @Test
    fun aStrokeThatChangesNothingLeavesTheMapSaved() {
        val (state, _) = openTestMap()
        state.selectTool(Tool.SEA)
        state.click(HexCoord(5, 0))
        assertFalse(state.dirty)
        assertFalse(state.canUndo)
    }

    @Test
    fun aNewMapInTheMiddleOfAStrokeKeepsNothingOfTheOldOne() {
        val (state, _) = openTestMap()
        state.selectTool(Tool.SEA)
        state.startStroke(state.screenOf(HexCoord(0, 5)))
        state.newMap()
        val fresh = state.draft
        state.endStroke()
        assertFalse(state.canUndo)
        state.undo()
        assertEquals(fresh, state.draft, "the old map came back")
    }

    @Test
    fun draggingOnAfterOpeningAnotherMapPaintsNothing() {
        val (state, file) = openTestMap()
        state.selectTool(Tool.LAND)
        state.startStroke(state.screenOf(HexCoord(0, 2)))
        state.open(file)
        val opened = state.draft
        state.strokeAt(state.screenOf(HexCoord(1, 2)))
        state.strokeAt(state.screenOf(HexCoord(3, 2)))
        state.endStroke()
        assertEquals(opened, state.draft)
        assertEquals(Terrain.SEA, state.draft.hexAt(HexCoord(2, 2))?.terrain)
        assertFalse(state.dirty)
        assertFalse(state.canUndo)
    }

    @Test
    fun aFailedSaveLeavesTheFileOnDiskAsItWas() {
        // File systems allow names of up to 255 characters. This one fits, but not the one of the temporary
        // file, which adds 42 (two dots, a UUID and ".tmp"): no temporary file can be created, while a save
        // that truncated the map in place would still manage to overwrite it. Making the folder read-only
        // would not do: on Windows it still takes new files.
        val (state, file) = openTestMap("m".repeat(215) + ".json")
        try {
            assertEquals(file, state.file, "the map was not opened: ${state.status}")
            state.selectTool(Tool.SEA)
            state.click(HexCoord(0, 5))
            assertTrue(state.dirty, "there is nothing to save")

            assertFalse(state.save())
            assertTrue(state.status.startsWith("No se pudo guardar"), state.status)
            assertEquals(testMapText, file.readText())
            assertTrue(state.dirty)
        } finally {
            file.parentFile.deleteRecursively()
        }
    }

    @Test
    fun movingTheGridOutOfRangeIsIgnored() {
        val (state, _) = openTestMap()
        state.calibration = state.calibration.copy(originX = Calibration.MAX_ORIGIN)
        val before = state.calibration
        state.selectTool(Tool.MOVE_GRID)
        state.moveGrid(Offset(100f, 0f))
        assertEquals(before, state.calibration)
        state.moveGrid(Offset(0f, 10f))
        assertEquals(before.originY + 10.0 / state.scale, state.calibration.originY, 1e-3)
    }

    @Test
    fun aMapSavedWithoutItsCalibrationStaysUnsavedAndSavesBothNextTime() {
        val (state, _) = openTestMap()
        state.calibration = state.calibration.copy(originX = 77.0)
        val destination = File(createTempDirectory("mapeditor").toFile(), "copy.json")
        val blocker = Calibration.sidecarOf(destination).apply { mkdir() }
        File(blocker, "x").writeText("x")

        assertFalse(state.save(destination))
        assertTrue("pero no la calibración" in state.status, state.status)
        assertTrue(state.dirty)
        assertEquals(destination, state.file)
        assertEquals(MapFiles.text(state.draft), destination.readText())

        blocker.deleteRecursively()
        assertTrue(state.save())
        assertFalse(state.dirty)
        assertEquals(77.0, Calibration.decode(Calibration.sidecarOf(destination).readText()).originX)
    }

    @Test
    fun aSidecarWithAnOverflowingNumberIsIgnoredWithAWarning() {
        val file = File(createTempDirectory("mapeditor").toFile(), "map.json").apply { writeText(testMapText) }
        Calibration.sidecarOf(file).writeText("""{"hexWidth": 1e999}""")
        val state = EditorState()
        state.open(file)
        assertEquals(Calibration(), state.calibration)
        assertTrue("calibración ignorada" in state.status)
        assertTrue(state.save())
    }

    @Test
    fun aHugeLinkedWidthIsRefusedAndTheViewKeepsWorking() {
        // No image, «Mantener proporción», width 1e306, then «Encajar» and the pointer over the map.
        val state = EditorState()
        state.canvasSize = Size(1000f, 800f)
        assertNull(state.calibration.withHexWidth(1e306, keepRatio = true))
        state.calibration = state.calibration.withHexWidth(Calibration.MAX_HEX_SIZE / 2, keepRatio = true)!!
        state.fitView()
        assertTrue(state.offset.x.isFinite() && state.offset.y.isFinite() && state.scale.isFinite())
        state.hover = state.hexAt(Offset(500f, 400f))
        state.selectTool(Tool.LAND)
        state.startStroke(Offset(10f, 10f))
        state.strokeAt(Offset(990f, 790f))
        state.endStroke()
        assertTrue(state.dirty)
    }

    @Test
    fun theLargestCalibrationStillFitsAndHovers() {
        val state = EditorState()
        state.canvasSize = Size(1000f, 800f)
        listOf(
            Calibration(hexWidth = Calibration.MAX_HEX_SIZE, hexHeight = Calibration.MAX_HEX_SIZE),
            Calibration(hexWidth = Calibration.MIN_HEX_SIZE, hexHeight = Calibration.MIN_HEX_SIZE),
            Calibration(originX = Calibration.MAX_ORIGIN, originY = -Calibration.MAX_ORIGIN),
        ).forEach { calibration ->
            state.calibration = calibration
            state.fitView()
            val hex = state.hexAt(Offset(500f, 400f))
            assertTrue(hex.q != Int.MAX_VALUE && hex.q != Int.MIN_VALUE, "$calibration: $hex")
            assertTrue(hex.r != Int.MAX_VALUE && hex.r != Int.MIN_VALUE, "$calibration: $hex")
        }
    }

    @Test
    fun aSidecarOutOfRangeIsIgnoredWithAWarningWhenReopening() {
        listOf("""{"hexWidth": 1e306, "hexHeight": 1e306}""", """{"originX": 1e308}""", """{"hexWidth": 1e-300}""")
            .forEach { sidecar ->
                val file =
                    File(createTempDirectory("mapeditor").toFile(), "map.json").apply { writeText(testMapText) }
                Calibration.sidecarOf(file).writeText(sidecar)
                val state = EditorState()
                state.canvasSize = Size(1000f, 800f)
                state.open(file)
                assertEquals(Calibration(), state.calibration, sidecar)
                assertTrue("calibración ignorada" in state.status, sidecar)
                state.hover = state.hexAt(Offset(500f, 400f))
            }
    }

    // ---- Retouches ---------------------------------------------------------------------------

    private val kilo = City(CityId("kilo"), "Kilo")

    @Test
    fun aNewMapCannotExportRetouches() {
        val state = EditorState()
        assertFalse(state.canExportRetouches)
        state.newMap()
        assertFalse(state.canExportRetouches)
        assertFalse(state.exportRetouches(File(createTempDirectory("mapeditor").toFile(), "r.json")))
    }

    @Test
    fun exportingWritesTheRetouchesFromTheMapAsLoaded() {
        val (state, file) = openTestMap()
        assertTrue(state.canExportRetouches)
        state.setCity(HexCoord(1, 0), kilo)
        val target = File(file.parentFile, "test-small.retouches.json")
        assertTrue(state.exportRetouches(target))
        val written = RetouchesFiles.read(target)
        assertEquals("test-small", written.mapId)
        assertEquals(listOf(PlacedCity(HexCoord(1, 0), kilo)), written.addedCities)
        assertTrue(state.status.startsWith("Retoques exportados a test-small.retouches.json: ciudades 1"), state.status)
    }

    @Test
    fun exportingTwiceComposesWithTheFileAndGivesTheSameText() {
        val (state, file) = openTestMap()
        val target = File(file.parentFile, "test-small.retouches.json")
        state.setCity(HexCoord(1, 0), kilo)
        assertTrue(state.exportRetouches(target))
        val first = target.readText()
        assertTrue(state.exportRetouches(target))
        assertEquals(first, target.readText())
        state.setCity(HexCoord(1, 0), null)
        assertTrue(state.exportRetouches(target))
        assertTrue(RetouchesFiles.read(target).isEmpty)
    }

    @Test
    fun aHexAddedExportedAndThenRemovedLeavesNoRetouch() {
        val (state, file) = openTestMap()
        val target = File(file.parentFile, "test-small.retouches.json")
        val far = HexCoord(9, 9)
        state.selectTool(Tool.SEA)
        state.click(far)
        assertTrue(state.exportRetouches(target))
        assertEquals(listOf(far), RetouchesFiles.read(target).addedHexes.map { it.coord })
        state.selectTool(Tool.ERASE)
        state.click(far)
        assertNull(state.draft.hexAt(far))
        assertTrue(state.exportRetouches(target))
        // Never "remove a hex that is not there": the generator would stop with an error.
        assertTrue(RetouchesFiles.read(target).isEmpty, target.readText())
    }

    @Test
    fun exportingWithoutDifferencesLeavesAnExistingFileUntouched() {
        val (state, file) = openTestMap()
        val text = "{\"formatVersion\": 1, \"map\": \"test-small\"}"
        val target = File(file.parentFile, "r.json").apply { writeText(text) }
        assertTrue(state.exportRetouches(target))
        assertEquals(text, target.readText())
        assertTrue("no se ha tocado" in state.status, state.status)
    }

    @Test
    fun aSessionExportsToOneFileOnly() {
        val (state, file) = openTestMap()
        state.setCity(HexCoord(1, 0), kilo)
        assertTrue(state.exportRetouches(File(file.parentFile, "a.json")))
        val other = File(file.parentFile, "b.json")
        assertFalse(state.exportRetouches(other))
        assertFalse(other.exists())
        assertTrue("ya se exportaron a a.json" in state.status, state.status)
    }

    @Test
    fun changesTheFileDoesNotCoverAreNotExported() {
        val (state, file) = openTestMap()
        state.setMetadata("test-small", "Otro nombre")
        val target = File(file.parentFile, "r.json")
        assertFalse(state.exportRetouches(target))
        assertFalse(target.exists())
        assertTrue("El nombre del mapa cambió" in state.status, state.status)
    }

    @Test
    fun aFileOfAnotherMapOrUnreadableIsNotOverwritten() {
        val (state, file) = openTestMap()
        state.setCity(HexCoord(1, 0), kilo)
        val other = File(file.parentFile, "other.json").apply { writeText("""{"formatVersion": 1, "map": "other"}""") }
        assertFalse(state.exportRetouches(other))
        assertEquals("""{"formatVersion": 1, "map": "other"}""", other.readText())
        assertTrue("es del mapa «other»" in state.status, state.status)
        val broken = File(file.parentFile, "broken.json").apply { writeText("{") }
        assertFalse(state.exportRetouches(broken))
        assertEquals("{", broken.readText())
    }

    @Test
    fun savingWithUnexportedChangesWarns() {
        val (state, file) = openTestMap()
        state.setCity(HexCoord(1, 0), kilo)
        assertTrue(state.save())
        assertTrue("cambios sin exportar" in state.status, state.status)
        assertTrue(state.exportRetouches(File(file.parentFile, "r.json")))
        assertTrue(state.save())
        assertFalse("cambios sin exportar" in state.status, state.status)
    }

    @Test
    fun savingAnUntouchedMapDoesNotWarn() {
        val (state, _) = openTestMap()
        assertTrue(state.save())
        assertFalse("cambios sin exportar" in state.status, state.status)
    }
}

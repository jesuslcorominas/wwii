package com.jesuslcorominas.mesademando.mapeditor.model

import com.jesuslcorominas.mesademando.core.map.City
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.Hex
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.MapDraft
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.map.Territory
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.map.TerritoryKind
import com.jesuslcorominas.mesademando.core.nation.NationId
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * tools/mapgen/testdata/retouches holds a small made-up map (base.json), the same map retouched in
 * the editor (draft.json) and the retouches exported from one to the other (retouches.json). The
 * generator's tests apply those retouches to the base and check that they give the draft.
 */
class RetouchesTest {
    private val testdata = File(System.getProperty("repoRoot"), "tools/mapgen/testdata/retouches")
    private val base = MapFiles.read(File(testdata, "base.json"))
    private val draft = MapFiles.read(File(testdata, "draft.json"))
    private val expectedText = File(testdata, "retouches.json").readText()
    private val ab = TerritoryId("AB")
    private val bb = TerritoryId("BB")

    private fun exportable(
        from: MapDraft,
        to: MapDraft,
    ): Retouches = assertIs<RetouchDiff.Exportable>(Retouches.between(from, to)).retouches

    private fun c(
        q: Int,
        r: Int,
    ) = HexCoord(q, r)

    @Test
    fun theRetouchesFromTheBaseToTheDraftAreTheExpectedOnes() {
        val retouches = exportable(base, draft)
        assertEquals(RetouchesFiles.decode(expectedText).canonical(), retouches)
        assertEquals(expectedText, RetouchesFiles.encode(retouches))
    }

    @Test
    fun theTextIsCanonical() {
        val retouches = RetouchesFiles.decode(expectedText)
        assertEquals(expectedText, RetouchesFiles.encode(retouches))
        assertEquals(
            RetouchesFiles.encode(retouches),
            RetouchesFiles.encode(RetouchesFiles.decode(RetouchesFiles.encode(retouches))),
        )
    }

    @Test
    fun noChangesGiveEmptyRetouchesWithEverySection() {
        val retouches = exportable(base, base)
        assertTrue(retouches.isEmpty)
        val text = RetouchesFiles.encode(retouches)
        listOf("hexes", "cities", "straits", "rivers").forEach { assertTrue("\"$it\"" in text, it) }
        assertTrue(text.endsWith("}\n"))
    }

    @Test
    fun composingAnExportWithTheNextOneGivesTheRetouchesFromTheBase() {
        val mid = base.paintTerritory(c(1, 2), ab).removeHex(c(5, 3))
        val older = exportable(base, mid)
        val newer = exportable(mid, draft)
        assertEquals(exportable(base, draft), older.then(newer))
    }

    @Test
    fun composingWithNothingChangesNothing() {
        val retouches = exportable(base, draft)
        val empty = Retouches(base.id)
        assertEquals(retouches, retouches.then(empty))
        assertEquals(RetouchesFiles.encode(retouches), RetouchesFiles.encode(retouches.then(empty)))
    }

    @Test
    fun aHexAddedAndThenRemovedDisappears() {
        val older = Retouches("m", addedHexes = listOf(Hex(c(9, 9), Terrain.SEA)))
        val newer = Retouches("m", removedHexes = listOf(c(9, 9)))
        assertTrue(older.then(newer).isEmpty)
    }

    @Test
    fun aHexRemovedAndThenAddedIsReplaced() {
        val older = Retouches("m", removedHexes = listOf(c(3, 1)))
        val newer = Retouches("m", addedHexes = listOf(Hex(c(3, 1), Terrain.LAKE)))
        val composed = older.then(newer)
        assertEquals(listOf(c(3, 1)), composed.removedHexes)
        assertEquals(listOf(Hex(c(3, 1), Terrain.LAKE)), composed.addedHexes)
    }

    @Test
    fun aHexOfTheMapReplacedLaterIsStillReplaced() {
        val newer =
            Retouches("m", removedHexes = listOf(c(3, 1)), addedHexes = listOf(Hex(c(3, 1), Terrain.LAKE)))
        val composed = Retouches("m").then(newer)
        assertEquals(listOf(c(3, 1)), composed.removedHexes)
        assertEquals(listOf(Hex(c(3, 1), Terrain.LAKE)), composed.addedHexes)
    }

    @Test
    fun anAddedHexReplacedLaterIsStillAdded() {
        val older = Retouches("m", addedHexes = listOf(Hex(c(9, 9), Terrain.SEA)))
        val newer =
            Retouches("m", removedHexes = listOf(c(9, 9)), addedHexes = listOf(Hex(c(9, 9), Terrain.LAKE)))
        val composed = older.then(newer)
        assertEquals(emptyList(), composed.removedHexes)
        assertEquals(listOf(Hex(c(9, 9), Terrain.LAKE)), composed.addedHexes)
    }

    @Test
    fun changesOnAnAddedHexGoIntoIt() {
        val older = Retouches("m", addedHexes = listOf(Hex(c(9, 9), Terrain.LAND, bb)))
        val newer = Retouches("m", changedHexes = listOf(HexChange(c(9, 9), mountain = true)))
        assertEquals(listOf(Hex(c(9, 9), Terrain.LAND, bb, mountain = true)), older.then(newer).addedHexes)
    }

    @Test
    fun goingBackFromWaterToLandWritesTheLandFieldsLeftOut() {
        val older = Retouches("m", changedHexes = listOf(HexChange(c(1, 3), terrain = Terrain.SEA)))
        val newer = Retouches("m", changedHexes = listOf(HexChange(c(1, 3), terrain = Terrain.LAND, territory = ab)))
        assertEquals(
            listOf(HexChange(c(1, 3), terrain = Terrain.LAND, territory = ab, mountain = false, airport = false)),
            older.then(newer).changedHexes,
        )
    }

    @Test
    fun turningAChangedHexIntoWaterKeepsOnlyTheTerrain() {
        val older = Retouches("m", changedHexes = listOf(HexChange(c(1, 2), territory = ab, mountain = true)))
        val newer = Retouches("m", changedHexes = listOf(HexChange(c(1, 2), terrain = Terrain.SEA)))
        assertEquals(listOf(HexChange(c(1, 2), terrain = Terrain.SEA)), older.then(newer).changedHexes)
    }

    @Test
    fun aCityAddedAndThenChangedStaysAddedOnce() {
        val kilo = City(CityId("kilo"), "Kilo")
        val older = Retouches("m", addedCities = listOf(PlacedCity(c(1, 2), kilo)))
        val newer =
            Retouches(
                "m",
                removedCities = listOf(kilo.id),
                addedCities = listOf(PlacedCity(c(1, 2), kilo.copy(name = "Kilo Nueva"))),
            )
        val composed = older.then(newer)
        assertEquals(emptyList(), composed.removedCities)
        assertEquals(listOf(PlacedCity(c(1, 2), kilo.copy(name = "Kilo Nueva"))), composed.addedCities)
    }

    @Test
    fun aRiverRemovedAndThenPutBackWasThereAllAlong() {
        val side = RiverSide.of(c(1, 2), c(0, 2))
        val older = Retouches("m", removedRivers = listOf(side))
        val newer = Retouches("m", addedRivers = listOf(side))
        assertTrue(older.then(newer).isEmpty)
    }

    @Test
    fun whatTheFileDoesNotCoverIsNotExported() {
        val renamed = draft.withMetadata("other", "Otro")
        val territories =
            draft
                .addTerritory(Territory(TerritoryId("CC"), NationId("CC"), TerritoryKind.HOMELAND, "Charlie"))
                .updateTerritory(bb, draft.territories.first { it.id == bb }.copy(name = "Bravo Nueva"))
                .removeTerritory(TerritoryId("AA"))
        val reasons =
            assertIs<RetouchDiff.NotExportable>(Retouches.between(base, renamed)).reasons +
                assertIs<RetouchDiff.NotExportable>(Retouches.between(base, territories)).reasons
        assertEquals(
            listOf(
                "El id del mapa cambió de «test-map» a «other».",
                "El nombre del mapa cambió de «Mapa de prueba» a «Otro».",
                "Territorio quitado: AA.",
                "Territorio añadido: CC.",
                "Territorio cambiado: BB.",
                "Hex (0, 1): tierra sin territorio.",
                "Hex (1, 1): tierra sin territorio.",
                "Hex (0, 2): tierra sin territorio.",
            ),
            reasons,
        )
    }

    @Test
    fun theDiscontiguousMarkIsNotADifference() {
        val flagged = draft.updateTerritory(ab, draft.territories.first { it.id == ab }.copy(discontiguous = false))
        assertEquals(exportable(base, draft), exportable(base, flagged))
    }

    @Test
    fun unreadableFilesAreRejected() {
        listOf(
            "{",
            "[]",
            """{"formatVersion": 2, "map": "test-map"}""",
            """{"formatVersion": 1}""",
            """{"formatVersion": 1, "map": "test-map", "terrain": []}""",
            """{"formatVersion": 1, "map": "test-map", "hexes": {"moved": []}}""",
            """{"formatVersion": 1, "map": "test-map", "hexes": {"removed": [[1]]}}""",
            """{"formatVersion": 1, "map": "test-map", "hexes": {"added": [{"q": 1, "r": 1, "terrain": "swamp"}]}}""",
            """{"formatVersion": 1, "map": "test-map", "cities": {"removed": [""]}}""",
        ).forEach { text -> assertFailsWith<InvalidRetouchesException>(text) { RetouchesFiles.decode(text) } }
    }
}

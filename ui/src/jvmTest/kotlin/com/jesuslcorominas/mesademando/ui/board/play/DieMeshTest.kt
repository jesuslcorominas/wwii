package com.jesuslcorominas.mesademando.ui.board.play

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The solids of the dice: their shape by the number of faces, flat faces, and where each one rests. */
class DieMeshTest {
    private val classic = listOf(2, 3, 3, 4, 4, 5)
    private val advanced = (0..9).toList()

    @Test
    fun theShapeFollowsTheNumberOfFaces() {
        assertEquals(6, DieMesh.of(classic.size).faces.count { it.numbered })
        assertEquals(10, DieMesh.of(advanced.size).faces.count { it.numbered })
        // Any other die is a token, whose faces show the value rolled.
        val token = DieMesh.of(8)
        assertTrue(token.showsCurrentValue)
        assertEquals(2, token.faces.count { it.numbered })
    }

    @Test
    fun everyFaceIsFlatAndLooksOutwards() {
        for (count in listOf(6, 10, 4)) {
            for (face in DieMesh.of(count).faces) {
                for (corner in face.corners) {
                    assertTrue(abs((corner - face.centre) dot face.normal) < 1e-4f, "$count: a face is not flat")
                }
                assertTrue(face.normal dot face.centre > 0, "$count: a face looks inwards")
                assertTrue(abs(face.right dot face.up) < 1e-4f && abs(face.up dot face.normal) < 1e-4f)
            }
        }
    }

    @Test
    fun eachFaceRestsTowardsTheViewerAndUpright() {
        for (count in listOf(6, 10)) {
            val mesh = DieMesh.of(count)
            mesh.faces.indices.forEach { index ->
                val rest = mesh.restRotation(index)
                val towardsViewer = mesh.faces.maxBy { rest.apply(it.normal).z }
                assertEquals(mesh.faces[index], towardsViewer, "$count: face $index is not the one in front")
                val up = rest.apply(mesh.faces[index].up)
                assertTrue(up.y > 0.8f, "$count: the number of face $index is not upright")
            }
        }
    }

    @Test
    fun theRestingFaceCarriesTheValueOfTheEngine() {
        for (value in classic.distinct()) {
            for (seat in 0 until 4) {
                assertEquals(value, classic[restingFace(classic, value, seat)])
            }
        }
        // The repeated values of the system rest on either of their faces.
        assertEquals(setOf(1, 2), (0 until 4).map { restingFace(classic, 3, it) }.toSet())
        for (value in advanced) assertEquals(value, advanced[restingFace(advanced, value, 7)])
    }
}

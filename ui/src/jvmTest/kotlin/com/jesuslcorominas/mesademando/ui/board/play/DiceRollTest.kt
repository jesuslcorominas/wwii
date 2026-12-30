package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.jesuslcorominas.mesademando.ui.game.ai.AiPacing
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** The roll in time and the pose of each die: only presentation, the same for the same seat, round and moment. */
class DiceRollTest {
    private val classic = listOf(2, 3, 3, 4, 4, 5)
    private val advanced = (0..9).toList()

    @Test
    fun aRollLasts900MillisecondsHalfWithFastAnimationsAndNoneWithout() {
        assertEquals(900, DiceRoll.durationMillis(AnimationLevel.FULL))
        assertEquals(450, DiceRoll.durationMillis(AnimationLevel.FAST))
        assertEquals(0, DiceRoll.durationMillis(AnimationLevel.NONE))
        // The AI waits for the same roll as the panel shows.
        assertEquals(DiceRoll.FULL_MILLIS.toLong(), AiPacing.DICE_MILLIS)
    }

    @Test
    fun eachRepeatOfATieRollsInHalfTheTimeAfterAPause() {
        assertEquals(900, DiceRoll.totalMillis(AnimationLevel.FULL, 1))
        val three = DiceRoll.totalMillis(AnimationLevel.FULL, 3)
        assertEquals((900 * (1 + 2 * (DiceRoll.PAUSE + DiceRoll.REPEAT))).toInt(), three)
        assertEquals(0, DiceRoll.totalMillis(AnimationLevel.NONE, 3))

        val timeline = DiceRoll.Timeline(3)
        assertEquals(DiceRoll.Moment(0, 0f, pausing = false), timeline.at(0f))
        // The first round, then a pause with it at rest, then the second rolling.
        val afterFirst = 1f + DiceRoll.PAUSE / 2
        assertEquals(DiceRoll.Moment(0, 1f, pausing = true), timeline.at(afterFirst / timeline.length))
        val inSecond = timeline.at((1f + DiceRoll.PAUSE + DiceRoll.REPEAT / 2) / timeline.length)
        assertEquals(1, inSecond.round)
        assertEquals(0.5f, inSecond.progress, 1e-4f)
        assertEquals(DiceRoll.Moment(2, 1f, pausing = false), timeline.at(1f))
    }

    @Test
    fun aRoundOfOneRollGoesStraightFromStartToRest() {
        val timeline = DiceRoll.Timeline(1)
        assertEquals(1f, timeline.length)
        assertEquals(DiceRoll.Moment(0, 0.5f, pausing = false), timeline.at(0.5f))
    }

    @Test
    fun everyDieStopsOnTheFaceTheEngineThrew() {
        for (faces in listOf(classic, advanced)) {
            val mesh = DieMesh.of(faces.size)
            for (seat in 0..7) {
                for (value in faces.distinct()) {
                    val face = restingFace(faces, value, seat)
                    val pose = DiceRoll.pose(mesh, face, seat, round = 1, progress = 1f)
                    assertEquals(mesh.restRotation(face), pose.rotation)
                    assertEquals(Offset.Zero, pose.shift)
                    assertEquals(value, faces[face])
                }
            }
        }
    }

    /**
     * How a die turns depends on nothing but its seat, its round and the moment: no generator, so the roll on the
     * screen never changes the game.
     */
    @Test
    fun theTurnsComeFromTheSeatNotFromAGenerator() {
        val mesh = DieMesh.of(10)
        for (seat in 0..5) {
            for (step in 0..9) {
                val first = DiceRoll.pose(mesh, 3, seat, round = 0, progress = step / 10f)
                val again = DiceRoll.pose(DieMesh.of(10), 3, seat, round = 0, progress = step / 10f)
                assertEquals(first, again)
            }
        }
        // Rolling, two dice and two rounds of the same die turn each their own way.
        val half = 0.4f
        assertNotEquals(DiceRoll.pose(mesh, 3, 0, 0, half), DiceRoll.pose(mesh, 3, 1, 0, half))
        assertNotEquals(DiceRoll.pose(mesh, 3, 0, 0, half), DiceRoll.pose(mesh, 3, 0, 1, half))
    }

    @Test
    fun aTokenShowsTheFacesOfItsSystemAndStopsOnTheThrownOne() {
        val faces = listOf(1, 2, 3)
        for (step in 0..19) {
            for (seat in 0..3) assertTrue(DiceRoll.faceAt(faces, step / 20f, seat, final = 3) in faces)
        }
        assertEquals(2, DiceRoll.faceAt(faces, 1f, seat = 2, final = 2))
    }

    /** The carved numbers read on the face in front at rest, on both bones, at 4.5:1 at least. */
    @Test
    fun theNumberOfTheResultStandsOutOnBothBones() {
        for (material in listOf(DieMaterial.DARK_BONE, DieMaterial.LIGHT_BONE)) {
            for (count in listOf(6, 10)) {
                val mesh = DieMesh.of(count)
                for (face in mesh.faces.indices) {
                    val normal = mesh.restRotation(face).apply(mesh.faces[face].normal)
                    val ratio = contrast(material.ink, material.face(lightOn(normal)))
                    assertTrue(ratio >= 4.5f, "$count faces, face $face: $ratio")
                }
            }
        }
    }

    private fun contrast(
        a: Color,
        b: Color,
    ): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }
}

package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * The roll of the dice on the screen (DESIGN, «Movimiento»): 900 ms for a roll with full animations, half with
 * fast ones and none with no animations. A tie rolled again shows each repeat, shorter, after a pause that says
 * so. It is only presentation: the combat is already played when the dice start, and how each die turns comes
 * from its seat, never from the game's generator.
 */
object DiceRoll {
    const val FULL_MILLIS = 900

    /** How long the first roll lasts with [level]. */
    fun durationMillis(level: AnimationLevel): Int =
        when (level) {
            AnimationLevel.FULL -> FULL_MILLIS
            AnimationLevel.FAST -> FULL_MILLIS / 2
            AnimationLevel.NONE -> 0
        }

    /** How long the dice roll in all with [level] for [rounds] rounds, the pauses between them included. */
    fun totalMillis(
        level: AnimationLevel,
        rounds: Int,
    ): Int = (durationMillis(level) * Timeline(rounds).length).toInt()

    /** Changes of face of a token while rolling: they slow down as it stops. */
    const val STEPS = 14

    /**
     * The face a token shows at [progress] (0 to 1) of the roll, offset by [seat] so that each shows its own; at
     * the end of the roll, the face the engine threw ([final]). A die with faces of its own shows them by turning.
     */
    fun faceAt(
        faces: List<Int>,
        progress: Float,
        seat: Int,
        final: Int,
    ): Int = if (progress >= 1f) final else faces[((settled(progress) * STEPS).toInt() + seat * 3) % faces.size]

    /** How far a roll has come to rest at [progress]: fast at first, slow at the end. */
    fun settled(progress: Float): Float {
        val left = 1f - progress.coerceIn(0f, 1f)
        return 1f - left * left * left
    }

    /**
     * The rounds of a combat in time, in units of the first roll: it takes 1; each repeat after a tie waits
     * [PAUSE] with the dice of the round before at rest, and rolls in [REPEAT].
     */
    class Timeline(
        val rounds: Int,
    ) {
        val length: Float = 1f + (rounds.coerceAtLeast(1) - 1) * (PAUSE + REPEAT)

        /** Where the whole roll is at [progress] (0 to 1). */
        fun at(progress: Float): Moment {
            var time = progress.coerceIn(0f, 1f) * length
            if (time < 1f || rounds <= 1) return Moment(0, (time).coerceAtMost(1f), pausing = false)
            time -= 1f
            for (round in 1 until rounds) {
                if (time < PAUSE) return Moment(round - 1, 1f, pausing = true)
                time -= PAUSE
                if (time < REPEAT || round == rounds - 1) return Moment(round, (time / REPEAT).coerceAtMost(1f), false)
                time -= REPEAT
            }
            return Moment(rounds - 1, 1f, pausing = false)
        }
    }

    /**
     * A moment of the roll: [round] is the one on screen and [progress] how far it has rolled (1 at rest). While
     * [pausing], the round has stopped in a tie and the next is about to roll.
     */
    data class Moment(
        val round: Int,
        val progress: Float,
        val pausing: Boolean,
    )

    const val PAUSE = 0.35f
    const val REPEAT = 0.5f

    /**
     * How the die in [seat] lies at [progress] (0 to 1) of [round], to stop on face [face] of [mesh]: some turns
     * more than its rest, about two axes of its own, that slow down to nothing, and a few hops that die out. The
     * dice start one after another, a little apart.
     */
    internal fun pose(
        mesh: DieMesh,
        face: Int,
        seat: Int,
        round: Int,
        progress: Float,
    ): Pose {
        val rest = mesh.restRotation(face)
        val start = (seat % 6) * STAGGER
        val t = ((progress - start) / (1f - start)).coerceIn(0f, 1f)
        if (t >= 1f) return Pose(rest, Offset.Zero)
        val left = 1f - settled(t)
        val a = noise(seat, round, 1)
        val b = noise(seat, round, 2)
        val turn =
            rest *
                Rotation.about(Vec3(0.4f + a, 1f, 0.2f), (9f + 4f * a) * left) *
                Rotation.about(Vec3(1f, b - 0.5f, 0.3f), (7f + 3f * b) * left)
        val hop = -HOP * abs(sin(PI.toFloat() * 3f * t)) * (1f - t)
        return Pose(turn, Offset(0f, hop))
    }

    /** How a die lies: turned by [rotation] and moved by [shift], a fraction of its size. */
    internal data class Pose(
        val rotation: Rotation,
        val shift: Offset,
    )

    private const val STAGGER = 0.05f
    private const val HOP = 0.22f
}

/**
 * Rolls for [rounds] rounds with [level] while showing [content] with the progress of the whole roll (0 to 1),
 * and calls [onStopped] once at the end. With no animation it calls [onStopped] right away.
 */
@Composable
fun RollingDice(
    level: AnimationLevel,
    onStopped: () -> Unit,
    rounds: Int = 1,
    content: @Composable (progress: Float) -> Unit,
) {
    val progress = remember { Animatable(0f) }
    val stop by rememberUpdatedState(onStopped)
    LaunchedEffect(Unit) {
        val millis = DiceRoll.totalMillis(level, rounds)
        // Linear in all: each round slows down on its own, in its pose.
        if (millis > 0) progress.animateTo(1f, tween(millis, easing = LinearEasing))
        stop()
    }
    content(progress.value)
}

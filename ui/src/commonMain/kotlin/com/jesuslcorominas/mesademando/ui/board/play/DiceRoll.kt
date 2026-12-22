package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel

/**
 * The roll of the dice on the screen (DESIGN, «Movimiento»): 600 ms with full animations, half with fast
 * ones and none with no animations. It is only presentation: the combat is already played when the dice
 * start, and the faces shown while they roll cycle through the faces of the system, never drawing from
 * the game's generator.
 */
object DiceRoll {
    const val FULL_MILLIS = 600

    /** How long the dice roll with [level]. */
    fun durationMillis(level: AnimationLevel): Int =
        when (level) {
            AnimationLevel.FULL -> FULL_MILLIS
            AnimationLevel.FAST -> FULL_MILLIS / 2
            AnimationLevel.NONE -> 0
        }

    /** Changes of face while rolling: they slow down with the deceleration curve. */
    const val STEPS = 14

    /** Deceleration curve of DESIGN: `cubic-bezier(0, 0, 0, 1)`. */
    val DECELERATE = CubicBezierEasing(0f, 0f, 0f, 1f)

    /**
     * The face shown at [progress] (0 to 1) of the roll, offset by [seat] so that each die shows its own;
     * at the end of the roll, the face the engine threw ([final]).
     */
    fun faceAt(
        faces: List<Int>,
        progress: Float,
        seat: Int,
        final: Int,
    ): Int = if (progress >= 1f) final else faces[((progress * STEPS).toInt() + seat * 3) % faces.size]
}

/**
 * Rolls for the duration of [level] while showing [content] with the progress of the roll (0 to 1), and
 * calls [onStopped] once at the end. With no animation it calls [onStopped] right away.
 */
@Composable
fun RollingDice(
    level: AnimationLevel,
    onStopped: () -> Unit,
    content: @Composable (progress: Float) -> Unit,
) {
    val progress = remember { Animatable(0f) }
    val stop by rememberUpdatedState(onStopped)
    LaunchedEffect(Unit) {
        val millis = DiceRoll.durationMillis(level)
        if (millis > 0) progress.animateTo(1f, tween(millis, easing = DiceRoll.DECELERATE))
        stop()
    }
    content(progress.value)
}

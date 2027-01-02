package com.jesuslcorominas.mesademando.ui.board

import androidx.compose.ui.geometry.Offset
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.ln

/** Frame times of a run and what they add up to. */
class FrameStats {
    private val frames = ArrayList<Long>()

    fun reset() = frames.clear()

    /** Records the time between two frames, in nanoseconds. */
    fun record(nanos: Long) {
        if (nanos > 0) frames += nanos
    }

    fun summary(): FrameSummary? {
        if (frames.isEmpty()) return null
        val sorted = frames.sorted()
        val total = frames.sum()
        val p95 = sorted[(ceil(sorted.size * P95).toInt() - 1).coerceIn(0, sorted.lastIndex)]
        return FrameSummary(
            frames = frames.size,
            averageFps = frames.size * NANOS_PER_SECOND / total,
            p95Ms = p95 / NANOS_PER_MS,
            worstMs = sorted.last() / NANOS_PER_MS,
            slowFrames = frames.count { it > SLOW_FRAME_NANOS },
        )
    }

    private companion object {
        const val P95 = 0.95
        const val NANOS_PER_SECOND = 1_000_000_000.0
        const val NANOS_PER_MS = 1_000_000.0

        // An interval of more than one and a half 60 Hz frames: at least one display refresh was missed.
        const val SLOW_FRAME_NANOS = 25_000_000L
    }
}

/** Summary of a run: average frames per second, 95th percentile and worst frame, frames over 25 ms (a missed refresh at 60 Hz). */
data class FrameSummary(
    val frames: Int,
    val averageFps: Double,
    val p95Ms: Double,
    val worstMs: Double,
    val slowFrames: Int,
)

/**
 * A fixed camera path over the whole map for measuring: from the whole map down to the play and
 * detail zooms, across the board and back out. Points are fractions of the world; zooms are hex widths
 * in dp, and 0 means the whole map.
 */
object CameraTour {
    const val SECONDS = 20.0

    private class Stop(
        val x: Float,
        val y: Float,
        val hexDp: Float,
    )

    private val stops =
        listOf(
            Stop(0.5f, 0.5f, 0f),
            Stop(0.5f, 0.45f, 30f),
            Stop(0.55f, 0.4f, 50f),
            Stop(0.8f, 0.35f, 50f),
            Stop(0.75f, 0.6f, 70f),
            Stop(0.3f, 0.65f, 50f),
            Stop(0.2f, 0.4f, 30f),
            Stop(0.5f, 0.5f, 0f),
        )

    /** Where the camera is at [t] (0 to 1): a world point and a hex width in dp (0 = whole map). */
    fun at(
        t: Double,
        worldWidth: Float,
        worldHeight: Float,
        wholeMapHexDp: Float,
    ): Pair<Offset, Float> {
        val segments = stops.size - 1
        val position = (t.coerceIn(0.0, 1.0) * segments)
        val index = position.toInt().coerceAtMost(segments - 1)
        val f = (position - index).toFloat()
        val a = stops[index]
        val b = stops[index + 1]
        val za = if (a.hexDp == 0f) wholeMapHexDp else a.hexDp
        val zb = if (b.hexDp == 0f) wholeMapHexDp else b.hexDp
        // Zoom moves evenly in log space, as a pinch does.
        val zoom = exp(ln(za) + (ln(zb) - ln(za)) * f)
        val x = (a.x + (b.x - a.x) * f) * worldWidth
        val y = (a.y + (b.y - a.y) * f) * worldHeight
        return Offset(x, y) to zoom
    }
}

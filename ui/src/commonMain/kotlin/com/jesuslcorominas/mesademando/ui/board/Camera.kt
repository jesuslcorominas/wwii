package com.jesuslcorominas.mesademando.ui.board

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size

/**
 * Where the board is looked at from: `screen = world · scale + offset`, in pixels.
 */
data class CameraState(
    val scale: Float,
    val offset: Offset,
) {
    fun toWorld(screen: Offset): Offset = (screen - offset) / scale

    fun toScreen(world: Offset): Offset = world * scale + offset

    /** The part of the world inside a viewport of [size] screen pixels. */
    fun worldViewport(size: Size): Rect = Rect(toWorld(Offset.Zero), toWorld(Offset(size.width, size.height)))
}

/**
 * Limits of the camera over the part [world] of the world (in world pixels) seen through a viewport of
 * [viewport] pixels: the whole relief of the map, or the playable area of a scenario. The farthest zoom shows
 * all of [world]; the nearest makes a hex [maxHexPx] screen pixels wide. The view never goes more than
 * [margin] world pixels (half a hex) past the edge of [world].
 */
data class CameraLimits(
    val viewport: Size,
    val world: Rect,
    val hexWidth: Float,
    val maxHexPx: Float,
) {
    val margin: Float get() = hexWidth / 2f

    val minScale: Float
        get() = minOf(viewport.width / (world.width + 2 * margin), viewport.height / (world.height + 2 * margin))

    val maxScale: Float get() = maxOf(minScale, maxHexPx / hexWidth)

    /** All of [world], centred. */
    fun fit(): CameraState = clamp(CameraState(minScale, Offset.Zero))

    fun clamp(state: CameraState): CameraState {
        val scale = state.scale.coerceIn(minScale, maxScale)
        return CameraState(
            scale,
            Offset(
                clampAxis(state.offset.x, scale, world.left, world.width, viewport.width),
                clampAxis(state.offset.y, scale, world.top, world.height, viewport.height),
            ),
        )
    }

    /** Zoom by [factor] keeping the world point under [focus] (screen pixels) where it is. */
    fun zoomAround(
        state: CameraState,
        focus: Offset,
        factor: Float,
    ): CameraState {
        val scale = (state.scale * factor).coerceIn(minScale, maxScale)
        val anchor = state.toWorld(focus)
        return clamp(CameraState(scale, focus - anchor * scale))
    }

    fun panBy(
        state: CameraState,
        delta: Offset,
    ): CameraState = clamp(state.copy(offset = state.offset + delta))

    /** Centre [world] point at a scale that makes a hex [hexPx] screen pixels wide. */
    fun centreOn(
        world: Offset,
        hexPx: Float,
    ): CameraState {
        val scale = (hexPx / hexWidth).coerceIn(minScale, maxScale)
        val centre = Offset(viewport.width / 2f, viewport.height / 2f)
        return clamp(CameraState(scale, centre - world * scale))
    }

    private fun clampAxis(
        offset: Float,
        scale: Float,
        worldStart: Float,
        worldLength: Float,
        viewportLength: Float,
    ): Float {
        val content = (worldLength + 2 * margin) * scale
        if (content <= viewportLength) return viewportLength / 2f - (worldStart + worldLength / 2f) * scale
        val max = (margin - worldStart) * scale
        val min = viewportLength - (worldStart + worldLength + margin) * scale
        return offset.coerceIn(min, max)
    }
}

/**
 * The camera of one board on screen: its state and its limits, which change with the viewport. [world] is the
 * part of the world it frames and never leaves (see [CameraLimits]).
 */
@Stable
class BoardCamera(
    private val world: Rect,
    private val hexWidth: Float,
) {
    var state by mutableStateOf(CameraState(1f, Offset.Zero))
        private set

    var limits: CameraLimits? = null
        private set

    /** Hex width in screen pixels. */
    val hexPx: Float get() = hexWidth * state.scale

    /** Sets the viewport; the first time (or with [refit]) it frames all of [world]. */
    fun setViewport(
        viewport: Size,
        maxHexPx: Float,
        refit: Boolean = false,
    ) {
        val previous = limits
        val next = CameraLimits(viewport, world, hexWidth, maxHexPx)
        if (previous == next) return
        limits = next
        state = if (previous == null || refit) next.fit() else next.clamp(state)
    }

    fun zoomAround(
        focus: Offset,
        factor: Float,
    ) {
        limits?.let { state = it.zoomAround(state, focus, factor) }
    }

    fun zoomAtCentre(factor: Float) {
        limits?.let { state = it.zoomAround(state, Offset(it.viewport.width / 2f, it.viewport.height / 2f), factor) }
    }

    fun panBy(delta: Offset) {
        limits?.let { state = it.panBy(state, delta) }
    }

    fun fit() {
        limits?.let { state = it.fit() }
    }

    fun centreOn(
        world: Offset,
        hexPx: Float,
    ) {
        limits?.let { state = it.centreOn(world, hexPx) }
    }
}

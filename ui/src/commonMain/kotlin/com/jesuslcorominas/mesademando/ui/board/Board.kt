package com.jesuslcorominas.mesademando.ui.board

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.board_benchmark_running
import com.jesuslcorominas.mesademando.ui.resources.board_zoom_in
import com.jesuslcorominas.mesademando.ui.resources.board_zoom_out
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * The game board: relief, map layers, counters and highlights of [state], with its own camera.
 *
 * Pan and zoom by touch (drag, pinch, double tap), mouse wheel and keyboard (arrows, `+`, `-`, `0` to
 * frame the whole map), and the floating ± buttons. `F` shows the frame meter and `B` runs the fixed
 * measuring tour (`docs/rendimiento-tablero.md`). The board decides no rule: it draws the state and
 * reports the hex of the map that was tapped.
 */
@Composable
fun Board(
    data: BoardData,
    state: GameState,
    modifier: Modifier = Modifier,
    highlights: BoardHighlights = BoardHighlights.NONE,
    preview: MovePreview? = null,
    onHexTap: (HexCoord) -> Unit = {},
    camera: BoardCamera = rememberBoardCamera(data),
    measureOnStart: Boolean = false,
) {
    val density = LocalDensity.current
    // The tap handler outlives recompositions: it must call the latest callback, not the first one.
    val currentOnHexTap by rememberUpdatedState(onHexTap)
    val scope = rememberCoroutineScope()
    val tiles =
        remember(data) {
            TileLoader(
                reliefDir = data.reliefDir,
                manifest = data.manifest,
                scope = scope,
                read = { Res.readBytes(it) },
                decode = { it.decodeToImageBitmap() },
            )
        }
    var reliefReady by remember { mutableStateOf(false) }
    val tilePlan = remember(data) { TilePlan(data.manifest) }
    LaunchedEffect(tiles) {
        tiles.pin(tilePlan.allTiles(tilePlan.coarsest))
        reliefReady = true
    }
    val measurer = rememberTextMeasurer()
    val painter = remember(data, measurer, density) { BoardPainter(data, measurer, density) }
    // The major capitals depend only on the game, not on its state.
    val majorCapitals = remember(data) { GameLayers.majorCapitalsOf(data.context) }
    val game = remember(data, state) { GameLayers.of(data.context, state, data.mapLayers, majorCapitals) }
    val gamePaths = remember(game) { GamePaths.of(game, data.geometry, data.style) }
    val highlightPaths =
        remember(highlights) { if (highlights.isEmpty) null else HighlightPaths.of(highlights, data.geometry) }
    val previewPaths = remember(preview) { preview?.let { PreviewPaths.of(it, data.geometry) } }

    val focus = remember { FocusRequester() }
    var showStats by remember { mutableStateOf(false) }

    // Where the zoom controls are over the board: no city label goes under them.
    var controls by remember { mutableStateOf<Rect?>(null) }
    var tourRun by remember { mutableIntStateOf(0) }
    var touring by remember { mutableStateOf(false) }
    var lastSummary by remember { mutableStateOf<FrameSummary?>(null) }
    val stats = remember { FrameStats() }
    var liveFps by remember { mutableStateOf(0.0) }

    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(measureOnStart, reliefReady) {
        if (!measureOnStart || !reliefReady) return@LaunchedEffect
        // Let the first frames settle before measuring.
        delay(START_DELAY_MS)
        tourRun++
    }

    Box(
        modifier
            .onSizeChanged {
                val viewport = Size(it.width.toFloat(), it.height.toFloat())
                tiles.capacity = tilePlan.cacheCapacity(viewport)
                camera.setViewport(viewport, with(density) { MAX_HEX.dp.toPx() })
            }.focusRequester(focus)
            .focusable()
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val step = with(density) { KEY_PAN.dp.toPx() }
                when (event.key) {
                    Key.DirectionLeft -> camera.panBy(Offset(step, 0f))
                    Key.DirectionRight -> camera.panBy(Offset(-step, 0f))
                    Key.DirectionUp -> camera.panBy(Offset(0f, step))
                    Key.DirectionDown -> camera.panBy(Offset(0f, -step))
                    Key.Plus, Key.Equals, Key.NumPadAdd -> camera.zoomAtCentre(STEP_ZOOM)
                    Key.Minus, Key.NumPadSubtract -> camera.zoomAtCentre(1f / STEP_ZOOM)
                    Key.Zero, Key.NumPad0 -> camera.fit()
                    Key.F -> showStats = !showStats
                    Key.B -> if (!touring) tourRun++
                    else -> return@onKeyEvent false
                }
                true
            },
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(camera) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        if (zoom != 1f) camera.zoomAround(centroid, zoom)
                        camera.panBy(pan)
                    }
                }.pointerInput(camera, data) {
                    detectTapGestures(
                        onDoubleTap = { camera.zoomAround(it, DOUBLE_TAP_ZOOM) },
                        onTap = { position ->
                            val hex = data.geometry.hexAt(camera.state.toWorld(position))
                            if (hex in data.context.map) currentOnHexTap(hex)
                        },
                    )
                }.pointerInput(camera) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type != PointerEventType.Scroll) continue
                            val change = event.changes.firstOrNull() ?: continue
                            val delta = change.scrollDelta.y.coerceIn(-MAX_WHEEL, MAX_WHEEL)
                            if (delta == 0f) continue
                            camera.zoomAround(change.position, exp(-delta * WHEEL_ZOOM))
                            change.consume()
                        }
                    }
                },
        ) {
            with(painter) { paint(camera.state, tiles, game, gamePaths, highlightPaths, previewPaths, controls) }
        }

        ZoomButtons(
            style = data.style,
            onZoomIn = { camera.zoomAtCentre(STEP_ZOOM) },
            onZoomOut = { camera.zoomAtCentre(1f / STEP_ZOOM) },
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .safeDrawingPadding()
                    .padding(16.dp)
                    .onPlaced { controls = it.parentLayoutCoordinates?.localBoundingBoxOf(it, clipBounds = false) },
        )

        if (showStats || touring || lastSummary != null) {
            FrameMeter(
                data.style,
                liveFps,
                if (touring) null else lastSummary,
                touring,
                Modifier.align(Alignment.TopStart).safeDrawingPadding().padding(12.dp),
            )
        }
    }

    // Live frame rate while the meter is shown.
    LaunchedEffect(showStats) {
        if (!showStats) return@LaunchedEffect
        var last = withFrameNanos { it }
        var frames = 0
        var since = last
        while (true) {
            val now = withFrameNanos { it }
            frames++
            if (now - since >= 500_000_000L) {
                liveFps = frames * 1e9 / (now - since)
                frames = 0
                since = now
            }
            last = now
        }
    }

    // The measuring tour: drives the camera every frame and records how long each frame took.
    LaunchedEffect(tourRun) {
        if (tourRun == 0) return@LaunchedEffect
        val limits = camera.limits ?: return@LaunchedEffect
        touring = true
        lastSummary = null
        stats.reset()
        val wholeMapDp = limits.minScale * data.geometry.hexWidth / density.density
        val start = withFrameNanos { it }
        var last = start
        while (true) {
            val now = withFrameNanos { it }
            stats.record(now - last)
            last = now
            val t = (now - start) / 1e9 / CameraTour.SECONDS
            if (t >= 1.0) break
            val (point, hexDp) = CameraTour.at(t, data.geometry.width, data.geometry.height, wholeMapDp)
            camera.centreOn(point, hexDp * density.density)
        }
        camera.fit()
        val summary = stats.summary()
        lastSummary = summary
        touring = false
        if (summary != null) println("Board benchmark: ${summary.describe()}")
    }
}

/** The camera of a board of [data], kept across recompositions; pass it to [Board] to drive it from outside. */
@Composable
fun rememberBoardCamera(data: BoardData): BoardCamera =
    remember(data) { BoardCamera(data.cameraBounds, data.geometry.bounds, data.geometry.hexWidth) }

/** Whether the camera shows hexes big enough to play on (DESIGN: no playing below the play zoom). */
fun BoardCamera.isAtPlayZoom(density: Float): Boolean = hexPx / density >= DetailLevel.PLAY_FROM_DP

/** Zooms in to the play level (`spacing.hex-play`) centred on [hex], or only centres it if already closer. */
fun BoardCamera.zoomToPlay(
    data: BoardData,
    hex: HexCoord,
    density: Float,
) {
    val target = maxOf(hexPx, data.style.hexPlay * density)
    centreOn(data.geometry.center(hex), target)
}

/** One line with the figures of a run. */
fun FrameSummary.describe(): String =
    "frames=$frames avgFps=${averageFps.oneDecimal()} p95Ms=${p95Ms.oneDecimal()} worstMs=${worstMs.oneDecimal()} over25ms=$slowFrames"

private fun Double.oneDecimal(): String {
    val tenths = (this * 10).roundToInt()
    return "${tenths / 10}.${tenths % 10}"
}

@Composable
private fun ZoomButtons(
    style: BoardStyle,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FloatingButton("+", stringResource(Res.string.board_zoom_in), style, onZoomIn)
        FloatingButton("−", stringResource(Res.string.board_zoom_out), style, onZoomOut)
    }
}

@Composable
private fun FloatingButton(
    symbol: String,
    description: String,
    style: BoardStyle,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier
            .size(44.dp)
            .background(style.floatingSurface, shape)
            .border(1.dp, style.floatingBorder, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, color = style.floatingContent, fontSize = 24.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun FrameMeter(
    style: BoardStyle,
    liveFps: Double,
    summary: FrameSummary?,
    touring: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier
            .background(style.floatingSurface, shape)
            .border(1.dp, style.floatingBorder, shape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        val text =
            when {
                touring -> stringResource(Res.string.board_benchmark_running)
                summary != null -> summary.describe()
                else -> "${liveFps.oneDecimal()} fps"
            }
        Text(text, color = style.floatingContent, fontSize = 12.sp)
    }
}

private const val MAX_HEX = 96f
private const val KEY_PAN = 80f
private const val STEP_ZOOM = 1.5f
private const val DOUBLE_TAP_ZOOM = 2f
private const val WHEEL_ZOOM = 0.15f
private const val MAX_WHEEL = 3f
private const val START_DELAY_MS = 2_000L

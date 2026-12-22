package com.jesuslcorominas.mesademando.ui.board

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.CityKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Paints a board frame in the layer order of DESIGN («Mapa (capas de abajo arriba)»). Map layers go in
 * world space under the camera transform, with stroke widths divided by the scale so they stay
 * constant in dp; markers, counters and labels go in screen space, only those inside the view.
 */
class BoardPainter(
    private val data: BoardData,
    private val measurer: TextMeasurer,
    private val screen: Density,
) {
    private val style = data.style
    private val geometry = data.geometry
    private val layers = data.mapLayers
    private val tilePlan = TilePlan(data.manifest)
    private val static = StaticPaths.of(layers, geometry)
    private val counters = CounterArt(style, measurer, screen)
    private val labels = HashMap<CityId, Pair<TextLayoutResult, TextLayoutResult>>()
    private val mountainGlyph = mountainPath()
    private val starPath = starPath()
    private val diamondPath = diamondPath()
    private val mountainStroke = Stroke(width = dp(style.mountainStroke), cap = StrokeCap.Round)
    private val hairline = Stroke(width = dp(1f))
    private val objectiveStroke = Stroke(width = dp(style.objectiveRingWidth))
    private val diamondRadius = dp(style.territoryCapitalSize) / 2f * sqrt(2f)

    // In the units of the diamond path, which is drawn scaled by its radius.
    private val diamondOutline = Stroke(width = dp(2f) / diamondRadius)
    private val haloStroke = Stroke(width = dp(style.labelHalo.width), join = StrokeJoin.Round)
    private val dashes = HashMap<List<Float>, Pair<Float, PathEffect>>()
    private val strokes = ArrayList<StrokeEntry>()
    private val selectionStroke = Stroke(width = dp(style.selectionRingWidth))
    private val selectionCorner = CornerRadius(dp(SELECTION_CORNER))
    private val placed = ArrayList<Rect>()
    private val placedLabels = ArrayList<PlacedLabel>()
    private val outside = layers.outsideScenario.toHashSet()

    // A label outside the playable area is veiled as a whole: these are the colours of the veil over it.
    private val veiledInk = style.scenarioOutside.compositeOver(style.ink)
    private val veiledHalo = style.scenarioOutside.compositeOver(style.labelHalo.color)
    private var orderedFor: Pair<GameLayers, List<CityMark>>? = null
    private val linePaint =
        Paint().apply {
            style = PaintingStyle.Stroke
            strokeCap = StrokeCap.Butt
            isAntiAlias = true
        }

    private fun dp(value: Float): Float = value * screen.density

    fun DrawScope.paint(
        camera: CameraState,
        tiles: TileLoader,
        game: GameLayers,
        gamePaths: GamePaths,
        highlights: HighlightPaths?,
        preview: PreviewPaths? = null,
        occupied: Rect? = null,
    ) {
        val hexPx = geometry.hexWidth * camera.scale
        val level = DetailLevel.of(hexPx / screen.density)
        val view = camera.worldViewport(size)
        val toWorld = 1f / camera.scale

        withTransform({
            translate(camera.offset.x, camera.offset.y)
            scale(camera.scale, camera.scale, pivot = Offset.Zero)
        }) {
            drawRelief(tiles, view, hexPx)
            if (level.showsGrid) drawLines(static.seaGrid, view, style.seaGrid, toWorld)
            for ((tint, path) in gamePaths.tints) drawChunks(path, view, tint, Fill)
            drawOffPlay(view, toWorld)
            if (level.showsGrid) drawLines(static.landGrid, view, style.landGrid, toWorld)
            drawPath(static.lakes, style.lake)
            drawLines(static.coast, view, style.coast, toWorld)
            if (level.showsRivers) {
                val river = if (level.widensRivers) style.riverWide else style.river
                drawLines(static.rivers, view, river, toWorld)
                drawLines(static.nationBorders, view, style.nationBorder, toWorld)
            }
            drawLines(gamePaths.front, view, style.front, toWorld)
        }

        val margin = geometry.hexWidth
        val visible = Rect(view.left - margin, view.top - margin, view.right + margin, view.bottom + margin)
        if (level.showsGlyphs) drawGlyphs(camera, visible)
        drawCities(camera, visible, level, game)

        if (highlights != null || preview != null) {
            withTransform({
                translate(camera.offset.x, camera.offset.y)
                scale(camera.scale, camera.scale, pivot = Offset.Zero)
            }) {
                if (highlights != null) drawHighlights(highlights, toWorld)
                if (preview != null) drawRoute(preview, toWorld)
            }
        }

        drawCounters(camera, visible, level, game, hexPx)
        if (level.showsCounters) {
            if (preview != null) drawGhost(camera, preview, hexPx)
            if (highlights != null) drawSelectionRings(camera, highlights, hexPx)
        }
        placeLabels(camera, visible, level, game, occupied)

        // Over everything but the labels, so it covers the glyphs and counters outside the playable area of
        // a scenario. A label is veiled whole or not at all, and no limit crosses it out.
        withTransform({
            translate(camera.offset.x, camera.offset.y)
            scale(camera.scale, camera.scale, pivot = Offset.Zero)
        }) {
            drawChunks(static.outsideScenario, view, style.scenarioOutside, Fill)
            drawLines(static.scenarioBoundary, view, style.scenarioBoundary, toWorld)
        }
        drawLabels(placedLabels)
    }

    private fun DrawScope.drawChunks(
        path: ChunkedPath,
        view: Rect,
        color: Color,
        drawStyle: DrawStyle,
    ) {
        path.forEachVisible(view) { drawPath(it, color, style = drawStyle) }
    }

    private fun DrawScope.drawLines(
        lines: ChunkedLines,
        view: Rect,
        look: StrokeStyle,
        toWorld: Float,
    ) {
        drawLines(lines, view, look.color, dp(look.width) * toWorld, dashEffect(look.dash, toWorld))
    }

    // One native call per block: DrawScope.drawPoints with a list draws its segments one by one.
    private fun DrawScope.drawLines(
        lines: ChunkedLines,
        view: Rect,
        color: Color,
        width: Float,
        dash: PathEffect?,
    ) {
        linePaint.color = color
        linePaint.strokeWidth = width
        linePaint.pathEffect = dash
        drawIntoCanvas { canvas -> lines.forEachVisible(view) { canvas.drawRawPoints(PointMode.Lines, it, linePaint) } }
    }

    /**
     * The dash of [dash] (in dp) at the current scale. Kept while the scale does not change; during a
     * zoom the intervals in world pixels change every frame, so a new effect per frame is unavoidable.
     */
    private fun dashEffect(
        dash: List<Float>,
        toWorld: Float,
    ): PathEffect? {
        if (dash.isEmpty()) return null
        val cached = dashes[dash]
        if (cached != null && cached.first == toWorld) return cached.second
        val effect = PathEffect.dashPathEffect(FloatArray(dash.size) { dp(dash[it]) * toWorld })
        dashes[dash] = toWorld to effect
        return effect
    }

    /**
     * A stroke whose width is in world pixels, for highlights and the route: it changes with the zoom.
     * Kept per width and dash while the scale does not change, like [dashEffect], so a still frame
     * allocates nothing.
     */
    private fun stroke(
        widthDp: Float,
        toWorld: Float,
        dash: List<Float> = emptyList(),
    ): Stroke {
        // A handful of looks: a list walked by index, so the lookup itself allocates nothing.
        var entry: StrokeEntry? = null
        for (i in strokes.indices) {
            val candidate = strokes[i]
            if (candidate.widthDp == widthDp && candidate.dash == dash) entry = candidate
        }
        if (entry == null) entry = StrokeEntry(widthDp, dash).also { strokes += it }
        if (entry.toWorld != toWorld || entry.stroke == null) {
            entry.toWorld = toWorld
            entry.stroke =
                Stroke(width = dp(widthDp) * toWorld, pathEffect = dashEffect(dash, toWorld), cap = StrokeCap.Round)
        }
        return entry.stroke!!
    }

    /** The arrow of a previewed move: the dashed line in ink and its head. */
    private fun DrawScope.drawRoute(
        preview: PreviewPaths,
        toWorld: Float,
    ) {
        val look = style.route
        drawPath(preview.line, look.color, style = stroke(look.width, toWorld, look.dash))
        drawPath(preview.head, look.color)
    }

    private fun DrawScope.drawGhost(
        camera: CameraState,
        preview: PreviewPaths,
        hexPx: Float,
    ) {
        val mark = preview.ghost ?: return
        val world = preview.ghostAt ?: return
        with(counters) { drawGhost(mark, camera.toScreen(world), sizeFor(hexPx)) }
    }

    /** The brass ring around the selected counter (DESIGN, «Fichas», «Estados»). */
    private fun DrawScope.drawSelectionRings(
        camera: CameraState,
        highlights: HighlightPaths,
        hexPx: Float,
    ) {
        val half = counters.bucketOf(counters.sizeFor(hexPx)) / 2f + selectionStroke.width / 2f
        for (world in highlights.selectedCentres) {
            val at = camera.toScreen(world)
            drawRoundRect(
                color = style.selectionRing,
                topLeft = Offset(at.x - half, at.y - half),
                size = Size(half * 2f, half * 2f),
                cornerRadius = selectionCorner,
                style = selectionStroke,
            )
        }
    }

    private fun DrawScope.drawRelief(
        tiles: TileLoader,
        view: Rect,
        hexPx: Float,
    ) {
        tiles.version // Read so a tile that arrives redraws the board.
        val coarsest = tilePlan.coarsest
        val target = tilePlan.levelFor(hexPx)
        val wanted = tilePlan.visibleTiles(target, view)
        val images = wanted.map { it to tiles.get(it.key) }
        if (target.z != coarsest.z && images.any { it.second == null }) {
            for (tile in tilePlan.visibleTiles(coarsest, view)) tiles.get(tile.key)?.let { drawTile(it, tile) }
        }
        for ((tile, image) in images) if (image != null) drawTile(image, tile)
    }

    private fun DrawScope.drawTile(
        image: ImageBitmap,
        tile: PlacedTile,
    ) {
        drawImage(
            image = image,
            srcSize = tile.size,
            dstOffset = tile.worldOffset,
            dstSize = tile.worldSize,
            filterQuality = FilterQuality.Low,
        )
    }

    /** Hatch at 45° over the cells of the frame that are not on the map. */
    private fun DrawScope.drawOffPlay(
        view: Rect,
        toWorld: Float,
    ) {
        drawChunks(static.offPlay, view, style.offPlayBackground, Fill)
        val hatch = static.offPlayHatch.forSpacing(dp(style.offPlaySpacing) * toWorld)
        drawLines(hatch, view, style.offPlayHatch, dp(style.offPlayWidth) * toWorld, null)
    }

    private fun DrawScope.drawHighlights(
        paths: HighlightPaths,
        toWorld: Float,
    ) {
        fun DrawScope.highlight(
            path: Path,
            look: HexHighlightStyle,
        ) {
            drawPath(path, look.fill)
            drawPath(path, look.border, style = stroke(look.borderWidth, toWorld, look.dash))
        }
        highlight(paths.reach, style.reach)
        highlight(paths.zoneOfControl, style.zoc)
        highlight(paths.deployment, style.deploy)
        highlight(paths.landing, style.deploy)
        for ((side, path) in paths.attacked) {
            val look = style.side(side)
            drawPath(path, look.body.copy(alpha = style.attackTintOpacity))
            drawPath(path, look.border, style = stroke(style.selected.borderWidth, toWorld))
        }
        highlight(paths.selected, style.selected)
    }

    private fun DrawScope.drawGlyphs(
        camera: CameraState,
        visible: Rect,
    ) {
        val (w, h) = style.mountainSize
        for (coord in layers.mountains) {
            val world = geometry.center(coord)
            if (!visible.contains(world)) continue
            val at = camera.toScreen(world)
            translate(at.x - dp(w) / 2f, at.y - dp(h) / 2f) {
                drawPath(
                    mountainGlyph,
                    style.mountain,
                    style = mountainStroke,
                )
            }
        }
        val radius = dp(style.straitDiameter) / 2f
        for (strait in layers.straits) {
            val world = geometry.center(strait.coord)
            if (!visible.contains(world)) continue
            val at = camera.toScreen(world)
            drawCircle(style.straitBackground, radius, at)
            drawCircle(style.straitArrow, radius, at, style = hairline)
            val a = geometry.center(strait.shoreA)
            val b = geometry.center(strait.shoreB)
            val d = b - a
            val unit = d / d.getDistance()
            drawDoubleArrow(at, unit, radius * 0.7f)
        }
    }

    private fun DrawScope.drawDoubleArrow(
        centre: Offset,
        direction: Offset,
        half: Float,
    ) {
        val color = style.straitArrow
        val width = dp(1.5f)
        val p = centre + direction * half
        val q = centre - direction * half
        drawLine(color, q, p, width, StrokeCap.Round)
        val normal = Offset(-direction.y, direction.x)
        val head = half * 0.5f
        arrowHead(p, direction, normal, head, color, width)
        arrowHead(q, -direction, normal, head, color, width)
    }

    private fun DrawScope.arrowHead(
        tip: Offset,
        dir: Offset,
        normal: Offset,
        head: Float,
        color: Color,
        width: Float,
    ) {
        drawLine(color, tip, tip - dir * head + normal * head * 0.6f, width, StrokeCap.Round)
        drawLine(color, tip, tip - dir * head - normal * head * 0.6f, width, StrokeCap.Round)
    }

    private fun isShown(
        city: CityMark,
        level: DetailLevel,
        objective: Boolean,
    ): Boolean =
        when {
            level.showsAllCities -> true
            city.kind == CityKind.NATIONAL_CAPITAL -> true
            level.showsGrid -> city.kind == CityKind.TERRITORY_CAPITAL || objective
            else -> false
        }

    private fun DrawScope.drawCities(
        camera: CameraState,
        visible: Rect,
        level: DetailLevel,
        game: GameLayers,
    ) {
        for (city in layers.cities) {
            val world = geometry.center(city.coord)
            if (!visible.contains(world)) continue
            val objective = city.id in game.objectives
            if (!isShown(city, level, objective)) continue
            val at = camera.toScreen(world)
            if (objective && level.showsGrid) {
                drawCircle(
                    style.objective,
                    dp(style.objectiveRingRadius),
                    at,
                    style = objectiveStroke,
                )
            }
            when (city.kind) {
                CityKind.NATIONAL_CAPITAL -> {
                    val r = dp(style.nationalCapitalSize) / 2f
                    drawCircle(style.paper, r + dp(1f), at)
                    drawCircle(style.ink, r, at)
                    translate(at.x, at.y) {
                        withTransform(
                            { scale(r * STAR_RATIO, r * STAR_RATIO, pivot = Offset.Zero) },
                        ) { drawPath(starPath, style.paper) }
                    }
                }
                CityKind.TERRITORY_CAPITAL -> {
                    translate(at.x, at.y) {
                        withTransform({ scale(diamondRadius, diamondRadius, pivot = Offset.Zero) }) {
                            drawPath(diamondPath, style.paper, style = diamondOutline)
                            drawPath(diamondPath, style.ink)
                        }
                    }
                }
                CityKind.CITY -> {
                    val r = dp(style.citySize) / 2f
                    drawCircle(style.paper, r + dp(1f), at)
                    drawCircle(style.ink, r, at)
                }
            }
        }
    }

    private fun DrawScope.drawCounters(
        camera: CameraState,
        visible: Rect,
        level: DetailLevel,
        game: GameLayers,
        hexPx: Float,
    ) {
        val sizePx = counters.sizeFor(hexPx)
        with(counters) {
            for (stack in game.stacks) {
                val world = geometry.center(stack.coord)
                if (!visible.contains(world)) continue
                val at = camera.toScreen(world)
                if (level.showsCounters) drawStack(stack, at, sizePx) else drawDot(stack, at)
            }
        }
    }

    /**
     * The city labels a frame of [size] pixels shows through [camera], in the order they are placed, with the
     * screen zone [occupied] by controls over the board. A copy: the painter reuses its own list every frame.
     */
    internal fun placeLabels(
        camera: CameraState,
        size: Size,
        game: GameLayers,
        occupied: Rect? = null,
    ): List<PlacedLabel> {
        val level = DetailLevel.of(geometry.hexWidth * camera.scale / screen.density)
        val view = camera.worldViewport(size)
        val margin = geometry.hexWidth
        val visible = Rect(view.left - margin, view.top - margin, view.right + margin, view.bottom + margin)
        placeLabels(camera, visible, level, game, occupied)
        return placedLabels.toList()
    }

    /** Fills [placedLabels]; a label is never drawn over the [occupied] zone. */
    private fun placeLabels(
        camera: CameraState,
        visible: Rect,
        level: DetailLevel,
        game: GameLayers,
        occupied: Rect?,
    ) {
        placed.clear()
        placedLabels.clear()
        if (occupied != null) placed += occupied
        for (city in labelOrder(game)) {
            val world = geometry.center(city.coord)
            if (!visible.contains(world)) continue
            if (!isShown(city, level, city.id in game.objectives)) continue
            val (_, text) = labels.getOrPut(city.id) { measureLabel(city) }
            val at = camera.toScreen(world)
            val labelSize = Size(text.size.width.toFloat(), text.size.height.toFloat())
            var box = Rect(Offset(at.x - labelSize.width / 2f, at.y + dp(LABEL_GAP)), labelSize)
            // Under the controls, a label tries above its mark.
            if (occupied != null && occupied.overlaps(box)) {
                box = Rect(Offset(box.left, at.y - dp(LABEL_GAP) - labelSize.height), labelSize)
            }
            // A label that would cover one already placed is left out: the more important go first.
            if (placed.any { it.overlaps(box) }) continue
            placed += box
            placedLabels += PlacedLabel(city, box, city.coord in outside)
        }
    }

    private fun DrawScope.drawLabels(cityLabels: List<PlacedLabel>) {
        for (label in cityLabels) {
            val (halo, text) = labels.getValue(label.city.id)
            val topLeft = label.box.topLeft
            drawText(
                halo,
                color = if (label.veiled) veiledHalo else Color.Unspecified,
                topLeft = topLeft,
                drawStyle = haloStroke,
            )
            // The stroke of the halo stays on the shared paint on some platforms: fill explicitly.
            drawText(
                text,
                color = if (label.veiled) veiledInk else Color.Unspecified,
                topLeft = topLeft,
                drawStyle = Fill,
            )
        }
    }

    /**
     * Cities by label priority: those inside the playable area first, so one outside never takes the place of
     * one inside; then national capitals (those of the major nations first), territory capitals, objectives,
     * the rest.
     */
    private fun labelOrder(game: GameLayers): List<CityMark> {
        val cached = orderedFor
        if (cached != null && cached.first === game) return cached.second
        val ordered =
            layers.cities.sortedWith(
                compareBy<CityMark> { it.coord in outside }.thenBy { city ->
                    when {
                        city.id in game.majorCapitals -> 0
                        city.kind == CityKind.NATIONAL_CAPITAL -> 1
                        city.kind == CityKind.TERRITORY_CAPITAL -> 2
                        city.id in game.objectives -> 3
                        else -> 4
                    }
                },
            )
        orderedFor = game to ordered
        return ordered
    }

    private fun measureLabel(city: CityMark): Pair<TextLayoutResult, TextLayoutResult> {
        val token = if (city.kind == CityKind.NATIONAL_CAPITAL) style.labelCapital else style.labelCity
        val text = if (token.uppercase) city.name.uppercase() else city.name

        fun measure(color: Color) =
            measurer.measure(text, TextStyle(color = color, fontSize = token.sizeSp.sp, fontWeight = token.weight))
        return measure(style.labelHalo.color) to measure(style.ink)
    }

    /** Two peaks, in dp, inside the glyph's box. */
    private fun mountainPath(): Path {
        val (w, h) = style.mountainSize
        return Path().apply {
            moveTo(0f, dp(h))
            lineTo(dp(w * 0.35f), 0f)
            lineTo(dp(w * 0.55f), dp(h * 0.55f))
            lineTo(dp(w * 0.72f), dp(h * 0.2f))
            lineTo(dp(w), dp(h))
        }
    }

    /** A square standing on a corner, of half-diagonal 1 around the origin. */
    private fun diamondPath(): Path =
        Path().apply {
            moveTo(0f, -1f)
            lineTo(1f, 0f)
            lineTo(0f, 1f)
            lineTo(-1f, 0f)
            close()
        }

    /** A five-pointed star of radius 1 around the origin. */
    private fun starPath(): Path =
        Path().apply {
            for (i in 0 until 10) {
                val r = if (i % 2 == 0) 1f else 0.45f
                val a = (-PI / 2 + i * PI / 5).toFloat()
                val p = Offset(r * cos(a), r * sin(a))
                if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
            }
            close()
        }

    private companion object {
        const val STAR_RATIO = 0.72f
        const val LABEL_GAP = 7f
        const val SELECTION_CORNER = 6f
    }
}

/** A city label placed on screen in [box]; [veiled] when its city is outside the playable area of a scenario. */
internal class PlacedLabel(
    val city: CityMark,
    val box: Rect,
    val veiled: Boolean,
)

/** A world-space stroke of [widthDp] and [dash], made for the scale [toWorld]. */
private class StrokeEntry(
    val widthDp: Float,
    val dash: List<Float>,
) {
    var toWorld: Float = Float.NaN
    var stroke: Stroke? = null
}

package com.jesuslcorominas.mesademando.ui.board

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** A counter look at one size in pixels. */
private data class CounterKey(
    val mark: CounterMark,
    val size: Int,
)

/**
 * Draws provisional counters (DESIGN, «Fichas»): body with the shape and colours of the side, type
 * silhouette and nation code. Each look is rendered once per size into an image.
 */
class CounterArt(
    private val style: BoardStyle,
    private val measurer: TextMeasurer,
    private val screen: Density,
) {
    private val images = LinkedHashMap<CounterKey, ImageBitmap>()

    // Numbers of the badges by count, one map per kind of badge: their size only depends on the density.
    private val stackCounts = HashMap<Int, TextLayoutResult>()
    private val cargoCounts = HashMap<Int, TextLayoutResult>()
    private val badgeOutline = Stroke(width = screen.density)
    private val stackBadge = style.ink to style.paper

    /** Counter size in screen pixels for a hex [hexPx] wide. */
    fun sizeFor(hexPx: Float): Float = minOf(hexPx * style.counterHexRatio, style.counterMaxSize * screen.density)

    fun DrawScope.drawStack(
        stack: CounterStack,
        centre: Offset,
        sizePx: Float,
    ) {
        val bucket = bucketOf(sizePx)
        val alpha = if (stack.moved) style.movedOpacity else 1f
        drawImage(
            imageOf(stack.top, bucket),
            topLeft = Offset(centre.x - bucket / 2f, centre.y - bucket / 2f),
            alpha = alpha,
        )
        when {
            stack.aboard > 0 -> drawCount(stack.aboard, centre, bucket.toFloat(), style.loadedBadge, cargoCounts)
            stack.count > 1 -> drawCount(stack.count, centre, bucket.toFloat(), stackBadge, stackCounts)
        }
        if (stack.mustFight) drawMustFight(centre, bucket.toFloat())
    }

    /** [mark] drawn faint: the counter at the end of a previewed move. */
    fun DrawScope.drawGhost(
        mark: CounterMark,
        centre: Offset,
        sizePx: Float,
    ) {
        val bucket = bucketOf(sizePx)
        drawImage(
            imageOf(mark, bucket),
            topLeft = Offset(centre.x - bucket / 2f, centre.y - bucket / 2f),
            alpha = style.ghostOpacity,
        )
    }

    /** The side in pixels a counter of [sizePx] is drawn at. */
    fun bucketOf(sizePx: Float): Int {
        // Sizes go in steps of 2 dp, so a zoom gesture renders each look a handful of times at most.
        val step = SIZE_STEP * screen.density
        return ((sizePx / step).roundToInt() * step).roundToInt().coerceAtLeast(MIN_SIZE)
    }

    private fun imageOf(
        mark: CounterMark,
        bucket: Int,
    ): ImageBitmap {
        val key = CounterKey(mark, bucket)
        val image = images.remove(key) ?: render(mark, bucket)
        images[key] = image
        while (images.size > CACHE_SIZE) images.remove(images.keys.first())
        return image
    }

    /** One counter drawn once into an image: a frame only stamps it, with no paths to tessellate. */
    private fun render(
        mark: CounterMark,
        bucket: Int,
    ): ImageBitmap {
        val image = ImageBitmap(bucket, bucket)
        CanvasDrawScope().draw(screen, LayoutDirection.Ltr, Canvas(image), Size(bucket.toFloat(), bucket.toFloat())) {
            drawCounter(mark, bucket)
        }
        return image
    }

    private fun DrawScope.drawCounter(
        mark: CounterMark,
        bucket: Int,
    ) {
        val side = style.side(mark.side)
        val unit = bucket / style.counterGrid
        val detail = CounterDetail.of(bucket / screen.density)
        val body = bodyPath(side, bucket.toFloat())
        drawPath(body, side.body)
        drawPath(body, side.border, style = Stroke(width = style.counterBorder * unit))
        if (side.shape == CounterShape.DASHED_INNER) {
            val inset = INNER_INSET * unit
            drawRect(
                color = side.border,
                topLeft = Offset(inset, inset),
                size = Size(bucket - 2 * inset, bucket - 2 * inset),
                style =
                    Stroke(
                        width = INNER_STROKE * unit,
                        pathEffect =
                            PathEffect.dashPathEffect(
                                floatArrayOf(
                                    3 * unit,
                                    2 * unit,
                                ),
                            ),
                    ),
            )
        }
        val silhouette = style.silhouette(mark.type)
        // Without the code there is room to centre the symbol in the body.
        val lift = if (detail == CounterDetail.FULL) 0f else SYMBOL_LIFT * unit
        withTransform({
            translate(0f, -lift)
            scale(unit, unit, pivot = Offset.Zero)
        }) {
            drawPath(silhouette.solid, side.ink)
            drawPath(silhouette.holes, side.body)
        }
        if (detail == CounterDetail.FULL) {
            val code =
                measurer.measure(
                    text = mark.nation.value,
                    style =
                        TextStyle(
                            color = side.ink,
                            fontSize =
                                with(screen) {
                                    (style.counterCode * unit).toSp()
                                },
                            fontWeight = FontWeight.Bold,
                        ),
                )
            drawText(
                code,
                topLeft = Offset(CODE_X * unit - code.size.width / 2f, CODE_Y * unit - code.size.height / 2f),
                drawStyle = Fill,
            )
        }
    }

    /** A dot of the side's colour: how counters look in the strategic view. */
    fun DrawScope.drawDot(
        stack: CounterStack,
        centre: Offset,
    ) {
        val side = style.side(stack.top.side)
        val r = style.counterDotRadius * screen.density
        drawCircle(side.body, r, centre)
        drawCircle(side.border, r, centre, style = Stroke(width = screen.density))
    }

    private fun DrawScope.drawCount(
        count: Int,
        centre: Offset,
        sizePx: Float,
        colors: Pair<Color, Color>,
        labels: HashMap<Int, TextLayoutResult>,
    ) {
        val (body, content) = colors
        val r = BADGE_RADIUS * screen.density
        val at = Offset(centre.x + sizePx / 2f - r / 2f, centre.y - sizePx / 2f + r / 2f)
        drawCircle(body, r, at)
        drawCircle(style.paper, r, at, style = badgeOutline)
        val label =
            labels.getOrPut(count) {
                measurer.measure(
                    count.toString(),
                    TextStyle(color = content, fontSize = BADGE_TEXT.sp, fontWeight = FontWeight.Bold),
                )
            }
        drawText(label, topLeft = Offset(at.x - label.size.width / 2f, at.y - label.size.height / 2f), drawStyle = Fill)
    }

    /** White badge with an arrow at the lower right corner: the counter has to fight this turn. */
    private fun DrawScope.drawMustFight(
        centre: Offset,
        sizePx: Float,
    ) {
        val (body, content) = style.mustFightBadge
        val r = BADGE_RADIUS * screen.density
        val at = Offset(centre.x + sizePx / 2f - r / 2f, centre.y + sizePx / 2f - r / 2f)
        drawCircle(body, r, at)
        drawCircle(style.ink, r, at, style = badgeOutline)
        val half = r * ARROW_HALF
        val width = ARROW_WIDTH * screen.density
        val tip = Offset(at.x + half, at.y)
        drawLine(content, Offset(at.x - half, at.y), tip, width, StrokeCap.Round)
        drawLine(content, tip, Offset(tip.x - half * 0.8f, at.y - half * 0.8f), width, StrokeCap.Round)
        drawLine(content, tip, Offset(tip.x - half * 0.8f, at.y + half * 0.8f), width, StrokeCap.Round)
    }

    private fun bodyPath(
        side: SideStyle,
        sizePx: Float,
    ): Path {
        val unit = sizePx / style.counterGrid
        val half = style.counterBorder * unit / 2f
        val box = Rect(half, half, sizePx - half, sizePx - half)
        val radius = side.radius * unit
        return Path().apply {
            when (side.shape) {
                CounterShape.CHAMFERED -> {
                    moveTo(box.left + radius, box.top)
                    lineTo(box.right - radius, box.top)
                    lineTo(box.right, box.top + radius)
                    lineTo(box.right, box.bottom - radius)
                    lineTo(box.right - radius, box.bottom)
                    lineTo(box.left + radius, box.bottom)
                    lineTo(box.left, box.bottom - radius)
                    lineTo(box.left, box.top + radius)
                    close()
                }
                CounterShape.ROUNDED, CounterShape.DASHED_INNER -> addRoundRect(RoundRect(box, CornerRadius(radius)))
            }
        }
    }

    private companion object {
        // Positions on the 64-unit grid (DESIGN, «Fichas»).
        const val CODE_X = 47f
        const val CODE_Y = 18f
        const val SYMBOL_LIFT = 10f
        const val INNER_INSET = 6f
        const val INNER_STROKE = 1.5f
        const val BADGE_RADIUS = 7f
        const val BADGE_TEXT = 10f
        const val ARROW_HALF = 0.55f
        const val ARROW_WIDTH = 1.5f
        const val SIZE_STEP = 2f
        const val MIN_SIZE = 8
        const val CACHE_SIZE = 256
    }
}

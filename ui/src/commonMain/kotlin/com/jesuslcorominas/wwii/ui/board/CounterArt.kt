package com.jesuslcorominas.wwii.ui.board

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * Draws provisional counters (DESIGN, «Fichas»): body with the shape and colours of the side, type
 * silhouette and nation code. Bodies and code layouts are cached by size, so a frame only draws.
 */
class CounterArt(
    private val style: BoardStyle,
    private val measurer: TextMeasurer,
    private val screen: Density,
) {
    private val bodies = HashMap<Pair<String, Int>, Path>()
    private val codes = HashMap<Triple<String, String, Int>, TextLayoutResult>()
    private val counts = HashMap<Pair<Int, Int>, TextLayoutResult>()

    /** Counter size in screen pixels for a hex [hexPx] wide. */
    fun sizeFor(hexPx: Float): Float = minOf(hexPx * style.counterHexRatio, style.counterMaxSize * screen.density)

    fun DrawScope.drawStack(
        stack: CounterStack,
        centre: Offset,
        sizePx: Float,
    ) {
        val mark = stack.top
        val sideKey = BoardStyle.keyOf(mark.side)
        val side = style.side(mark.side)
        val unit = sizePx / style.counterGrid
        val detail = CounterDetail.of(sizePx / screen.density)
        val bucket = sizePx.roundToInt()
        val body = bodies.getOrPut(sideKey to bucket) { bodyPath(side, bucket.toFloat()) }
        translate(centre.x - bucket / 2f, centre.y - bucket / 2f) {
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
                    codes.getOrPut(Triple(mark.nation.value, sideKey, bucket)) {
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
                    }
                drawText(
                    code,
                    topLeft =
                        Offset(
                            CODE_X * unit - code.size.width / 2f,
                            CODE_Y * unit - code.size.height / 2f,
                        ),
                    drawStyle = Fill,
                )
            }
        }
        if (stack.count > 1) drawCount(stack.count, centre, bucket.toFloat())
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
    ) {
        val r = BADGE_RADIUS * screen.density
        val at = Offset(centre.x + sizePx / 2f - r / 2f, centre.y - sizePx / 2f + r / 2f)
        drawCircle(style.ink, r, at)
        drawCircle(style.paper, r, at, style = Stroke(width = screen.density))
        val label =
            counts.getOrPut(count to r.roundToInt()) {
                measurer.measure(
                    count.toString(),
                    TextStyle(color = style.paper, fontSize = BADGE_TEXT.sp, fontWeight = FontWeight.Bold),
                )
            }
        drawText(label, topLeft = Offset(at.x - label.size.width / 2f, at.y - label.size.height / 2f), drawStyle = Fill)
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
    }
}

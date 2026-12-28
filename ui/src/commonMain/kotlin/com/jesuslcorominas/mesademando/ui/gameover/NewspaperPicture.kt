package com.jesuslcorominas.mesademando.ui.gameover

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.ui.theme.PaperColors

/**
 * The drawings of the front page, sketches of a map of the war with nobody's colors or symbols. The west is on
 * the left, as on the board; the sea is only in those that look at it.
 */
enum class Picture {
    /** The front breaks and the arrows go through it to the east. */
    ADVANCE_EAST,

    /** The front breaks and the arrows go through it to the west, where the sea is. */
    ADVANCE_WEST,

    /** The front holds, with the sea behind it, and the arrows that come from the east turn back. */
    DEFENCE_FROM_EAST,

    /** The front holds and the arrows that come from the west turn back. */
    DEFENCE_FROM_WEST,

    /** Two fronts break, one on each side, and the arrows close on the city between them. */
    TWO_FRONTS,

    /** Two still fronts and a white flag between them. */
    ARMISTICE,
}

/** [picture] in ink. Decorative: it says nothing the text does not, so a screen reader skips it. */
@Composable
internal fun NewspaperPicture(
    picture: Picture,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.fillMaxWidth().aspectRatio(WIDTH / HEIGHT).border(1.dp, PaperColors.ink)) {
        // Drawn on a sheet of WIDTH × HEIGHT, whatever the size of the screen.
        clipRect {
            scale(size.width / WIDTH, pivot = Offset.Zero) {
                when (picture) {
                    Picture.ADVANCE_EAST -> translate(left = -30f) { advance() }
                    Picture.ADVANCE_WEST -> {
                        sea()
                        mirrored { translate(left = -66f) { advance() } }
                    }
                    Picture.DEFENCE_FROM_EAST -> {
                        sea()
                        defence()
                    }
                    Picture.DEFENCE_FROM_WEST -> {
                        mirrored { defence() }
                        // Where the other defence has the sea.
                        town(278f, 54f)
                    }
                    Picture.TWO_FRONTS -> twoFronts()
                    Picture.ARMISTICE -> translate(left = -22f) { armistice() }
                }
            }
        }
    }
}

/** What [draw] draws, with the east and the west changed over. */
private fun DrawScope.mirrored(draw: DrawScope.() -> Unit) =
    scale(scaleX = -1f, scaleY = 1f, pivot = Offset(WIDTH / 2, HEIGHT / 2), block = draw)

private fun DrawScope.sea() {
    val coast =
        path {
            moveTo(66f, -2f)
            cubicTo(54f, 16f, 82f, 26f, 70f, 44f)
            cubicTo(60f, 60f, 36f, 58f, 41f, 78f)
            cubicTo(45f, 92f, 60f, 98f, 54f, HEIGHT + 2f)
        }
    for (line in 1..WATER_LINES) {
        translate(left = -line * WATER_GAP) {
            drawPath(coast, PaperColors.fadedInk, style = Stroke(width = 0.9f - line * 0.12f))
        }
    }
    drawPath(coast, PaperColors.ink, style = Stroke(width = 1.8f))
}

/** Towards the right, from the dashed front to the one it reaches. */
private fun DrawScope.advance() {
    val before = front(136f, bend = 6f)
    val after = front(214f, bend = 40f)
    hatch(
        path {
            addPath(after)
            lineTo(136f, HEIGHT + 2f)
            cubicTo(130f, 75f, 142f, 35f, 136f, -2f)
            close()
        },
    )
    drawPath(
        before,
        PaperColors.ink,
        style = Stroke(1.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f))),
    )
    wire(after, side = 1f)
    town(98f, 16f)
    town(170f, 32f)
    town(284f, 30f)
    town(292f, 86f)
    arrow(Offset(88f, 40f), Offset(150f, 10f), Offset(214f, 27f))
    arrow(Offset(82f, 62f), Offset(150f, 50f), Offset(238f, 56f), width = 10f)
    arrow(Offset(88f, 88f), Offset(140f, 104f), Offset(212f, 84f))
}

private fun DrawScope.twoFronts() {
    closingIn()
    mirrored { closingIn() }
    val city = Offset(WIDTH / 2, HEIGHT / 2)
    drawCircle(PaperColors.paper, radius = 12f, center = city)
    drawCircle(PaperColors.ink, radius = 10.5f, center = city, style = Stroke(width = 2f))
    drawCircle(PaperColors.ink, radius = 5f, center = city)
}

/** The advance on the left of the two that close on the city. */
private fun DrawScope.closingIn() {
    val after = front(84f, bend = 20f)
    hatch(
        path {
            addPath(after)
            lineTo(36f, HEIGHT + 2f)
            cubicTo(30f, 75f, 42f, 35f, 36f, -2f)
            close()
        },
    )
    drawPath(
        front(36f, bend = 6f),
        PaperColors.ink,
        style = Stroke(1.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f))),
    )
    wire(after, side = 1f)
    arrow(Offset(10f, 20f), Offset(66f, 12f), Offset(116f, 30f))
    arrow(Offset(6f, 55f), Offset(60f, 51f), Offset(112f, 55f), width = 10f)
    arrow(Offset(10f, 90f), Offset(66f, 98f), Offset(116f, 80f))
}

private fun DrawScope.defence() {
    val line = front(160f, bend = 14f)
    hatch(
        path {
            addPath(line)
            lineTo(118f, HEIGHT + 2f)
            cubicTo(112f, 75f, 124f, 35f, 118f, -2f)
            close()
        },
    )
    wire(line, side = 1f, width = 4f)
    town(96f, 30f)
    town(100f, 82f)
    town(140f, 56f)
    town(290f, 53f)
    turnBack(top = 16f)
    turnBack(top = 64f)
}

/** An arrow that comes from the right, does not reach the front and goes back the way it came. */
private fun DrawScope.turnBack(top: Float) {
    val way =
        path {
            moveTo(304f, top)
            lineTo(214f, top + 2f)
            cubicTo(192f, top + 4f, 192f, top + 26f, 214f, top + 27f)
            lineTo(262f, top + 26f)
        }
    drawPath(way, PaperColors.ink, style = Stroke(width = 6f, join = StrokeJoin.Round))
    head(Offset(262f, top + 26f), Offset(1f, 0f), 6f)
}

private fun DrawScope.armistice() {
    wire(front(126f, bend = 8f), side = 1f)
    wire(front(238f, bend = -8f), side = -1f)
    town(96f, 32f)
    town(92f, 84f)
    town(282f, 26f)
    town(276f, 82f)
    // The flag stands on a bit of ground, alone in no man's land.
    drawLine(PaperColors.ink, Offset(158f, 95f), Offset(204f, 95f), strokeWidth = 1.6f, cap = StrokeCap.Round)
    drawLine(PaperColors.ink, Offset(166f, 99f), Offset(194f, 99f), strokeWidth = 1f, cap = StrokeCap.Round)
    drawLine(PaperColors.ink, Offset(172f, 95f), Offset(166f, 14f), strokeWidth = 3f, cap = StrokeCap.Round)
    val flag =
        path {
            moveTo(167f, 17f)
            cubicTo(180f, 8f, 192f, 26f, 212f, 15f)
            cubicTo(209f, 28f, 214f, 36f, 215f, 47f)
            cubicTo(196f, 57f, 184f, 40f, 169.4f, 50f)
            close()
        }
    drawPath(flag, PaperColors.paper)
    drawPath(flag, PaperColors.ink, style = Stroke(width = 2f, join = StrokeJoin.Round))
    val fold =
        path {
            moveTo(183f, 18f)
            cubicTo(182f, 27f, 187f, 34f, 186f, 42f)
            moveTo(198f, 23f)
            cubicTo(196f, 31f, 201f, 38f, 200f, 46f)
        }
    drawPath(fold, PaperColors.fadedInk, style = Stroke(width = 1f, cap = StrokeCap.Round))
}

/** A front from top to bottom at [x], swollen by [bend] in the middle. */
private fun front(
    x: Float,
    bend: Float,
): Path =
    path {
        moveTo(x, -2f)
        cubicTo(x - 8f, 14f, x + bend, 22f, x + bend, 55f)
        cubicTo(x + bend, 88f, x - 8f, 94f, x, HEIGHT + 2f)
    }

/** The [line] of a front with its teeth, on its right with [side] 1 and on its left with -1. */
private fun DrawScope.wire(
    line: Path,
    side: Float,
    width: Float = 2.6f,
) {
    drawPath(line, PaperColors.ink, style = Stroke(width = width))
    val measure = PathMeasure().apply { setPath(line, forceClosed = false) }
    var at = TOOTH_GAP / 2
    while (at < measure.length) {
        val point = measure.getPosition(at)
        val along = measure.getTangent(at)
        val out = Offset(along.y, -along.x) * side
        drawPath(
            path {
                moveTo(point - along * TOOTH)
                lineTo(point + along * TOOTH)
                lineTo(point + out * (TOOTH * 1.7f))
                close()
            },
            PaperColors.ink,
        )
        at += TOOTH_GAP
    }
}

/** Slanted lines over [area], the shading of a woodcut. */
private fun DrawScope.hatch(area: Path) =
    clipPath(area) {
        var x = -HEIGHT
        while (x < WIDTH) {
            drawLine(PaperColors.fadedInk, Offset(x, HEIGHT), Offset(x + HEIGHT, 0f), strokeWidth = 0.7f)
            x += HATCH_GAP
        }
    }

private fun DrawScope.town(
    x: Float,
    y: Float,
) {
    drawCircle(PaperColors.paper, radius = 4.4f, center = Offset(x, y))
    drawCircle(PaperColors.ink, radius = 3.6f, center = Offset(x, y), style = Stroke(width = 1.2f))
    drawCircle(PaperColors.ink, radius = 1.5f, center = Offset(x, y))
}

private fun DrawScope.arrow(
    from: Offset,
    by: Offset,
    to: Offset,
    width: Float = 7f,
) {
    val way =
        path {
            moveTo(from)
            quadraticTo(by.x, by.y, to.x, to.y)
        }
    // The rim of paper keeps it apart from what it crosses.
    drawPath(way, PaperColors.paper, style = Stroke(width = width + 3f))
    drawPath(way, PaperColors.ink, style = Stroke(width = width))
    head(to, (to - by).let { it / it.getDistance() }, width)
}

private fun DrawScope.head(
    at: Offset,
    along: Offset,
    width: Float,
) {
    val across = Offset(along.y, -along.x) * (width * 1.35f)
    drawPath(
        path {
            moveTo(at - along + across)
            lineTo(at - along - across)
            lineTo(at + along * (width * 2f))
            close()
        },
        PaperColors.ink,
    )
}

private fun path(build: Path.() -> Unit): Path = Path().apply(build)

private fun Path.moveTo(point: Offset) = moveTo(point.x, point.y)

private fun Path.lineTo(point: Offset) = lineTo(point.x, point.y)

private const val WIDTH = 320f
private const val HEIGHT = 110f
private const val WATER_LINES = 5
private const val WATER_GAP = 7f
private const val HATCH_GAP = 5f
private const val TOOTH = 3f
private const val TOOTH_GAP = 13f

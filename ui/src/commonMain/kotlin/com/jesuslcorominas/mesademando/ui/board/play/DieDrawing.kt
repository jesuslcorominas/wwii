package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * What a die is made of: its [body], the lighter [edge] where use wore it down, and the [ink] of its numbers.
 * The two of a combat differ in lightness, not only in hue, so that they are told apart without colour.
 */
internal class DieMaterial(
    val body: Color,
    val edge: Color,
    val ink: Color,
) {
    /** The colour of a face lit with [light] (0 dark, 1 full light). */
    fun face(light: Float): Color = lerp(SHADE, body, light.coerceIn(0f, 1f))

    companion object {
        /** Old brass, for the attackers. */
        val BRASS = DieMaterial(body = Color(0xFFB8925A), edge = Color(0xFFE4C894), ink = Color(0xFF22180B))

        /** Old bone, for the defenders. */
        val BONE = DieMaterial(body = Color(0xFFE2D6BA), edge = Color(0xFFF6F0E0), ink = Color(0xFF26241F))

        private val SHADE = Color(0xFF1B1610)
    }
}

/** How much light a face with [normal] (already turned) gets: a fixed lamp a little from the top left, and some ambient. */
internal fun lightOn(normal: Vec3): Float = AMBIENT + (1 - AMBIENT) * (normal dot LAMP).coerceAtLeast(0f)

private const val AMBIENT = 0.5f
private val LAMP = Vec3(-0.3f, 0.35f, 0.89f).normalized()

/**
 * A die of the system with [faces], drawn with volume in [size], turned by [rotation] and moved by [shift] (a
 * fraction of its size). [value] is what a token shows; the dice with their own faces ignore it. [seat] gives each
 * die its own wear, always the same: it never draws from the game's generator.
 */
@Composable
internal fun Die3D(
    faces: List<Int>,
    rotation: Rotation,
    material: DieMaterial,
    seat: Int,
    value: Int,
    size: Dp = DIE_DP.dp,
    shift: Offset = Offset.Zero,
    modifier: Modifier = Modifier,
) {
    val mesh = DieMesh.of(faces.size)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val scale = with(density) { size.toPx() } / 2f / mesh.radius * DIE_FILL
    val numbers: Map<Int, TextLayoutResult> =
        remember(faces, scale, material, density) {
            val px = mesh.numberSize * scale
            val style =
                TextStyle(
                    color = material.ink,
                    fontSize = with(density) { px.toSp() },
                    fontWeight = FontWeight.Bold,
                    lineHeight = with(density) { (px * 1.1f).toSp() },
                )
            faces.distinct().associateWith { measurer.measure(it.toString(), style) }
        }
    val wear = remember(seat, faces.size) { Wear.of(seat, mesh) }
    val path = remember { Path() }
    val paint = remember { Paint() }
    Canvas(modifier.size(size)) {
        drawDie(mesh, faces, rotation, material, value, scale, shift, numbers, wear, path, paint)
    }
}

/** The side of a die in the combat panel; it goes down to [DIE_MIN_DP] when many have to fit. */
internal const val DIE_DP = 44

internal const val DIE_MIN_DP = 36

/** How much of its box a die fills at most, so that it does not touch the next when it tilts. */
private const val DIE_FILL = 0.9f

private fun DrawScope.drawDie(
    mesh: DieMesh,
    faces: List<Int>,
    rotation: Rotation,
    material: DieMaterial,
    value: Int,
    scale: Float,
    shift: Offset,
    numbers: Map<Int, TextLayoutResult>,
    wear: Wear,
    path: Path,
    paint: Paint,
) {
    val centre =
        Offset(
            this.size.width / 2 + shift.x * this.size.width,
            this.size.height / 2 + shift.y * this.size.height,
        )
    // The shadow on the table stays under the die, squashed, whatever it turns.
    val shadow = mesh.radius * scale
    drawOval(
        Color.Black.copy(alpha = 0.32f),
        topLeft = Offset(centre.x - shadow * 0.85f, this.size.height / 2 + shadow * 0.55f),
        size = Size(shadow * 1.7f, shadow * 0.42f),
    )
    val visible = mesh.faces.indices.filter { rotation.apply(mesh.faces[it].normal).z > 0.02f }
    val ordered = visible.sortedBy { rotation.apply(mesh.faces[it].centre).z }
    val round = if (mesh.faces.size == 6) 0.1f else 0.05f
    for (index in ordered) {
        val face = mesh.faces[index]
        val normal = rotation.apply(face.normal)
        path.rewind()
        face.corners.forEachIndexed { i, corner ->
            val p = rotation.apply(corner)
            val x = centre.x + p.x * scale
            val y = centre.y - p.y * scale
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        val light = lightOn(normal)
        drawIntoCanvas { canvas ->
            paint.style = PaintingStyle.Fill
            paint.color = material.face(light)
            paint.pathEffect = PathEffect.cornerPathEffect(round * scale)
            paint.strokeWidth = 0f
            canvas.drawPath(path, paint)
            // The worn edge: lighter where the lamp reaches it, with round corners.
            paint.style = PaintingStyle.Stroke
            paint.color = material.edge.copy(alpha = 0.25f + 0.45f * light)
            paint.strokeWidth = scale * 0.035f
            paint.strokeJoin = StrokeJoin.Round
            canvas.drawPath(path, paint)
        }
        if (!face.numbered || normal.z < 0.12f) continue
        val shown = if (mesh.showsCurrentValue) value else faces.getOrElse(index) { value }
        val right = rotation.apply(face.right)
        val up = rotation.apply(face.up)
        val at = rotation.apply(face.centre)
        val local =
            Matrix().apply {
                values[Matrix.ScaleX] = right.x
                values[Matrix.SkewY] = -right.y
                values[Matrix.SkewX] = -up.x
                values[Matrix.ScaleY] = up.y
                values[Matrix.TranslateX] = centre.x + at.x * scale
                values[Matrix.TranslateY] = centre.y - at.y * scale
            }
        // The numbers of the faces seen askew fade, so that the one in front reads as the result.
        val strength = ((normal.z - 0.7f) / 0.18f).coerceIn(0.25f, 1f)
        clipPath(path) {
            withTransform({ transform(local) }) {
                drawFace(shown, faces, material, scale, numbers, wear.marks[index % wear.marks.size], strength)
            }
        }
    }
}

/** The number of a face and its wear, in the plane of the face: x to the right, y down, 1 px = 1 px seen in front. */
private fun DrawScope.drawFace(
    shown: Int,
    faces: List<Int>,
    material: DieMaterial,
    scale: Float,
    numbers: Map<Int, TextLayoutResult>,
    marks: List<Mark>,
    strength: Float,
) {
    for (mark in marks) {
        if (mark.kind == Mark.Kind.GRIME) {
            drawCircle(Color.Black.copy(alpha = 0.10f), mark.width * scale, Offset(mark.x1 * scale, mark.y1 * scale))
        }
    }
    val text = numbers[shown]
    if (text != null) {
        val w = text.size.width.toFloat()
        val h = text.size.height.toFloat()
        // The paint of the numbers has faded with the years.
        drawText(text, topLeft = Offset(-w / 2, -h / 2), alpha = 0.9f * strength)
        // A 6 and a 9 are underlined, on a die that has both.
        if ((shown == 6 || shown == 9) && 6 in faces && 9 in faces) {
            drawLine(
                material.ink.copy(alpha = 0.85f * strength),
                Offset(-w * 0.3f, h * 0.42f),
                Offset(
                    w * 0.3f,
                    h * 0.42f,
                ),
                h * 0.07f,
                StrokeCap.Round,
            )
        }
    }
    for (mark in marks) {
        when (mark.kind) {
            Mark.Kind.SCRATCH ->
                drawLine(
                    material.edge.copy(alpha = 0.45f),
                    Offset(mark.x1 * scale, mark.y1 * scale),
                    Offset(mark.x2 * scale, mark.y2 * scale),
                    mark.width * scale,
                    StrokeCap.Round,
                )
            Mark.Kind.CHIP ->
                drawCircle(
                    material.face(0.95f).copy(alpha = 0.85f),
                    mark.width * scale,
                    Offset(
                        mark.x1 * scale,
                        mark.y1 * scale,
                    ),
                )
            Mark.Kind.GRIME -> Unit
        }
    }
}

/** A mark of use on a face, in units of the die: a scratch, a chip of the paint of the number, or grime. */
internal class Mark(
    val kind: Kind,
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val width: Float,
) {
    enum class Kind { SCRATCH, CHIP, GRIME }
}

/** The marks of every face of a die, always the same for a seat: a hash, never a generator. */
internal class Wear(
    val marks: List<List<Mark>>,
) {
    companion object {
        fun of(
            seat: Int,
            mesh: DieMesh,
        ): Wear =
            Wear(
                mesh.faces.indices.map { face ->
                    var k = 0

                    fun next() = noise(seat, face, k++)
                    val reach = mesh.numberSize * 0.9f
                    val marks = mutableListOf<Mark>()
                    repeat(2 + (next() * 3).toInt()) {
                        val x = (next() - 0.5f) * 2 * reach
                        val y = (next() - 0.5f) * 2 * reach
                        val len = 0.08f + next() * 0.22f
                        val dx = (next() - 0.5f) * len
                        val dy = (next() - 0.5f) * len
                        marks += Mark(Mark.Kind.SCRATCH, x, y, x + dx, y + dy, 0.008f + next() * 0.008f)
                    }
                    repeat(4 + (next() * 5).toInt()) {
                        val x = (next() - 0.5f) * mesh.numberSize * 0.7f
                        val y = (next() - 0.5f) * mesh.numberSize * 0.8f
                        marks += Mark(Mark.Kind.CHIP, x, y, x, y, 0.008f + next() * 0.014f)
                    }
                    repeat(2) {
                        val x = (next() - 0.5f) * 2 * reach
                        val y = (next() - 0.5f) * 2 * reach
                        marks += Mark(Mark.Kind.GRIME, x, y, x, y, 0.05f + next() * 0.08f)
                    }
                    marks
                },
            )
    }
}

/** A number from 0 to 1 that depends only on its arguments. */
internal fun noise(
    a: Int,
    b: Int,
    c: Int,
): Float {
    var h = a * 0x27D4EB2D + b * 0x165667B1 + c * 0x61C88647 + 0x3C6EF372
    h = (h xor (h ushr 15)) * 0x2C1B3C6D
    h = (h xor (h ushr 12)) * 0x297A2D39
    h = h xor (h ushr 15)
    return (h ushr 8) / 16777216f
}

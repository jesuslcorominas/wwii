package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.newspaper_headline
import org.jetbrains.compose.resources.Font
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * What a die is made of: bone of some age. [body] is its colour in full light and [shade] in none, [edge] the
 * polished rounding where the hands wore it, [deep] the dirt of its grain and its cracks, and [ink] the black of its
 * carved numbers. [age] (0 to 1) says how marked it is. The two of a combat differ in lightness, not only in hue, so
 * that they are told apart without colour.
 */
internal class DieMaterial(
    val body: Color,
    val shade: Color,
    val edge: Color,
    val deep: Color,
    val ink: Color,
    val age: Float,
) {
    /** The colour of a face lit with [light] (0 dark, 1 full light). */
    fun face(light: Float): Color = lerp(shade, body, light.coerceIn(0f, 1f))

    companion object {
        /** Old bone, darkened by the years and the hands, for the attackers. */
        val DARK_BONE =
            DieMaterial(
                body = Color(0xFFCDA060),
                shade = Color(0xFF4E3518),
                edge = Color(0xFFE9CE96),
                deep = Color(0xFF5A3C17),
                ink = Color(0xFF22160A),
                age = 1f,
            )

        /** Lighter bone, worn too, for the defenders. */
        val LIGHT_BONE =
            DieMaterial(
                body = Color(0xFFEDE3CC),
                shade = Color(0xFF5F5646),
                edge = Color(0xFFFFFBF0),
                deep = Color(0xFF8A775A),
                ink = Color(0xFF28231D),
                age = 0.7f,
            )
    }
}

/** How much light a face with [normal] (already turned) gets: a fixed lamp a little from the top left, and some ambient. */
internal fun lightOn(normal: Vec3): Float = AMBIENT + (1 - AMBIENT) * (normal dot LAMP).coerceAtLeast(0f)

private const val AMBIENT = 0.5f
private val LAMP = Vec3(-0.3f, 0.35f, 0.89f).normalized()

/**
 * A die of the system with [faces], drawn with volume in [size], turned by [rotation] and moved by [shift] (a
 * fraction of its size). [value] is what a token shows; the dice with their own faces ignore it. [seat] gives each
 * die its own grain and wear, always the same: it never draws from the game's generator.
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
    val font = Font(Res.font.newspaper_headline, FontWeight.ExtraBold)
    val family = remember(font) { FontFamily(font) }
    val scale = with(density) { size.toPx() } / 2f / mesh.radius * DIE_FILL
    val numbers: Map<Int, TextLayoutResult> =
        remember(faces, scale, material, density, family) {
            val px = mesh.numberSize * scale
            val style =
                TextStyle(
                    color = material.ink,
                    fontFamily = family,
                    fontSize = with(density) { px.toSp() },
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = with(density) { (px * 1.1f).toSp() },
                )
            faces.distinct().associateWith { measurer.measure(it.toString(), style) }
        }
    val wear = remember(seat, faces.size, material) { Wear.of(seat, mesh, material.age) }
    val tools = remember(mesh, scale, material, wear) { DrawingTools(mesh, scale, material, wear) }
    Canvas(modifier.size(size)) {
        drawDie(mesh, faces, rotation, material, value, scale, shift, numbers, wear, tools)
    }
}

/**
 * What drawing a die needs that does not change while it rolls, made once and not each frame: its paths and the
 * matrix of a face to fill again, and its gradients, around the centre of the die or of a face.
 */
private class DrawingTools(
    mesh: DieMesh,
    scale: Float,
    material: DieMaterial,
    wear: Wear,
) {
    val hull = Path()
    val inner = Path()
    val local = Matrix()
    val reach = mesh.radius * scale

    /** The shadow on the table, around its centre. */
    val shadow =
        Brush.radialGradient(
            listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent),
            Offset.Zero,
            reach * 0.95f,
        )

    /** Light from above and the table's shadow from below, around the centre of the die. */
    val shading =
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.08f),
            0.5f to Color.Transparent,
            1f to Color.Black.copy(alpha = 0.32f),
            startY = -reach,
            endY = reach,
        )

    /** A gleam of the polish at the top left of the die. */
    val gleamAt = Offset(-reach * 0.35f, -reach * 0.4f)
    val gleam = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent), gleamAt, reach * 0.7f)

    /** The stains of each face, where they lie on it. */
    val stains: List<List<Brush?>> =
        wear.marks.map { marks ->
            marks.map { mark ->
                if (mark.kind != Mark.Kind.STAIN) {
                    null
                } else {
                    Brush.radialGradient(
                        listOf(material.deep.copy(alpha = mark.alpha), Color.Transparent),
                        center = Offset(mark.x1 * scale, mark.y1 * scale),
                        radius = mark.width * scale,
                    )
                }
            }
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
    tools: DrawingTools,
) {
    val centre =
        Offset(
            this.size.width / 2 + shift.x * this.size.width,
            this.size.height / 2 + shift.y * this.size.height,
        )
    // The shadow on the table stays under the die, squashed and soft, whatever it turns.
    val shadow = tools.reach
    translate(centre.x, this.size.height / 2 + shadow * 0.78f) {
        drawOval(tools.shadow, Offset(-shadow * 0.95f, -shadow * 0.26f), Size(shadow * 1.9f, shadow * 0.52f))
    }
    val visible = mesh.faces.indices.filter { rotation.apply(mesh.faces[it].normal).z > 0.02f }
    val ordered = visible.sortedBy { rotation.apply(mesh.faces[it].centre).z }
    val cube = mesh.faces.size == 6

    fun project(v: Vec3): Offset {
        val p = rotation.apply(v)
        return Offset(centre.x + p.x * scale, centre.y - p.y * scale)
    }
    // The die is convex: its outline is the hull of its corners, rounded as the years rounded it.
    val hull = tools.hull
    hull.rewind()
    hull.roundedPolygon(
        convexHull(mesh.faces.flatMap { face -> face.corners.map(::project) }),
        (if (cube) 0.2f else 0.1f) * scale,
    )
    val innerRound = (if (cube) 0.13f else 0.05f) * scale
    val bevel = if (cube) 0.07f else 0.06f
    val inner = tools.inner
    // Around the die and not the box: when it hops or turns it goes out of its box.
    val around = Offset(centre.x - shadow, centre.y - shadow)
    val aroundSize = Size(shadow * 2, shadow * 2)
    clipPath(hull) {
        // The body under the faces: what shows between them is the rounded edge, polished by use.
        drawRect(lerp(material.face(0.85f), material.edge, 0.35f), around, aroundSize)
        for (index in ordered) {
            val face = mesh.faces[index]
            val normal = rotation.apply(face.normal)
            val points = face.corners.map(::project)
            val middle = points.reduce { a, b -> a + b } / points.size.toFloat()
            inner.rewind()
            inner.roundedPolygon(points.map { middle + (it - middle) * (1f - bevel) }, innerRound)
            drawPath(inner, material.face(lightOn(normal)))
            if (!face.numbered || normal.z < 0.15f) continue
            val shown = if (mesh.showsCurrentValue) value else faces.getOrElse(index) { value }
            val right = rotation.apply(face.right)
            val up = rotation.apply(face.up)
            val at = rotation.apply(face.centre)
            val local =
                tools.local.apply {
                    reset()
                    values[Matrix.ScaleX] = right.x
                    values[Matrix.SkewY] = -right.y
                    values[Matrix.SkewX] = -up.x
                    values[Matrix.ScaleY] = up.y
                    values[Matrix.TranslateX] = centre.x + at.x * scale
                    values[Matrix.TranslateY] = centre.y - at.y * scale
                }
            // The numbers of the faces seen askew fade a little, so that the one in front reads as the result; on a
            // face seen almost edge on, squashed to a line, they go.
            val strength =
                ((normal.z - 0.6f) / 0.25f).coerceIn(0.55f, 1f) * ((normal.z - 0.15f) / 0.25f).coerceIn(0f, 1f)
            clipPath(inner) {
                withTransform({ transform(local) }) {
                    val marks = index % wear.marks.size
                    drawFace(shown, faces, material, scale, numbers, wear.marks[marks], tools.stains[marks], strength)
                }
            }
        }
        // Light from above and a gleam of the polish at the top left; the table's shadow from below.
        translate(centre.x, centre.y) {
            drawRect(tools.shading, Offset(-shadow, -shadow), aroundSize)
            drawCircle(tools.gleam, shadow * 0.7f, tools.gleamAt)
        }
    }
}

/** The smallest convex polygon that holds [points], in order around it. */
private fun convexHull(points: List<Offset>): List<Offset> {
    val sorted =
        points
            .distinctBy { (it.x * 100).roundToInt() to (it.y * 100).roundToInt() }
            .sortedWith(compareBy({ it.x }, { it.y }))
    if (sorted.size < 3) return sorted

    fun turn(
        o: Offset,
        a: Offset,
        b: Offset,
    ) = (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
    val hull = mutableListOf<Offset>()
    for (chain in listOf(sorted, sorted.asReversed())) {
        val start = hull.size
        for (p in chain) {
            while (hull.size >= start + 2 && turn(hull[hull.size - 2], hull[hull.size - 1], p) <= 0f) {
                hull.removeAt(hull.size - 1)
            }
            hull += p
        }
        hull.removeAt(hull.size - 1)
    }
    return hull
}

/** A polygon through [points] with its corners rounded by [radius]. */
private fun Path.roundedPolygon(
    points: List<Offset>,
    radius: Float,
) {
    val n = points.size
    for (i in 0 until n) {
        val here = points[i]
        val toPrev = points[(i + n - 1) % n] - here
        val toNext = points[(i + 1) % n] - here
        val r = minOf(radius, toPrev.getDistance() * 0.45f, toNext.getDistance() * 0.45f)
        val a = here + toPrev / toPrev.getDistance() * r
        val b = here + toNext / toNext.getDistance() * r
        if (i == 0) moveTo(a.x, a.y) else lineTo(a.x, a.y)
        quadraticTo(here.x, here.y, b.x, b.y)
    }
    close()
}

/** The number of a face and its wear, in the plane of the face: x to the right, y down, 1 px = 1 px seen in front. */
private fun DrawScope.drawFace(
    shown: Int,
    faces: List<Int>,
    material: DieMaterial,
    scale: Float,
    numbers: Map<Int, TextLayoutResult>,
    marks: List<Mark>,
    stains: List<Brush?>,
    strength: Float,
) {
    fun at(
        x: Float,
        y: Float,
    ) = Offset(x * scale, y * scale)
    // The bone first: its stains and its grain, under the number.
    marks.forEachIndexed { i, mark ->
        when (mark.kind) {
            Mark.Kind.STAIN -> stains[i]?.let { drawCircle(it, mark.width * scale, at(mark.x1, mark.y1)) }
            Mark.Kind.GRAIN ->
                drawLine(
                    (if (mark.light) material.edge else material.deep).copy(alpha = mark.alpha),
                    at(mark.x1, mark.y1),
                    at(mark.x2, mark.y2),
                    mark.width * scale,
                    StrokeCap.Round,
                )
            else -> Unit
        }
    }
    val text = numbers[shown]
    if (text != null) {
        val w = text.size.width.toFloat()
        val h = text.size.height.toFloat()
        val corner = Offset(-w / 2, -h / 2)
        // Carved: the lower lip of the cut catches the light, and the cut holds the black.
        drawText(text, color = material.edge, topLeft = corner + Offset(0f, h * 0.035f), alpha = 0.55f * strength)
        drawText(text, topLeft = corner, alpha = 0.92f * strength)
        // A 6 and a 9 are underlined, on a die that has both.
        if ((shown == 6 || shown == 9) && 6 in faces && 9 in faces) {
            drawLine(
                material.ink.copy(alpha = 0.85f * strength),
                Offset(-w * 0.3f, h * 0.4f),
                Offset(w * 0.3f, h * 0.4f),
                h * 0.06f,
                StrokeCap.Round,
            )
        }
    }
    // Then what the years did on top: cracks, scratches and the black lost from the numbers.
    for (mark in marks) {
        when (mark.kind) {
            Mark.Kind.CRACK ->
                drawLine(
                    material.deep.copy(alpha = mark.alpha),
                    at(mark.x1, mark.y1),
                    at(mark.x2, mark.y2),
                    mark.width * scale,
                    StrokeCap.Round,
                )
            Mark.Kind.SCRATCH ->
                drawLine(
                    material.edge.copy(alpha = mark.alpha),
                    at(mark.x1, mark.y1),
                    at(mark.x2, mark.y2),
                    mark.width * scale,
                    StrokeCap.Round,
                )
            Mark.Kind.CHIP ->
                drawCircle(material.face(0.92f).copy(alpha = mark.alpha), mark.width * scale, at(mark.x1, mark.y1))
            else -> Unit
        }
    }
}

/**
 * A mark of a face, in units of the die: its grain, a stain, a crack, a scratch, or a chip of the black of its
 * number. [light] says whether a vein of grain is lighter than the bone or darker.
 */
internal class Mark(
    val kind: Kind,
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val width: Float,
    val alpha: Float,
    val light: Boolean = false,
) {
    enum class Kind { GRAIN, STAIN, CRACK, SCRATCH, CHIP }
}

/** The marks of every face of a die, always the same for a seat: a hash, never a generator. */
internal class Wear(
    val marks: List<List<Mark>>,
) {
    companion object {
        fun of(
            seat: Int,
            mesh: DieMesh,
            age: Float,
        ): Wear {
            // The grain of a die runs one way through all of it, as it came from the bone.
            val grain = noise(seat, 99, 0) * PI.toFloat()
            return Wear(mesh.faces.indices.map { face -> marksOf(seat, face, grain, mesh, age) })
        }

        private fun marksOf(
            seat: Int,
            face: Int,
            grain: Float,
            mesh: DieMesh,
            age: Float,
        ): List<Mark> {
            var k = 0

            fun next() = noise(seat, face, k++)

            fun spread(reach: Float) = (next() - 0.5f) * 2 * reach
            val marks = mutableListOf<Mark>()
            val angle = grain + (next() - 0.5f) * 0.5f
            val dx = cos(angle)
            val dy = sin(angle)
            repeat(14 + (next() * 9).toInt()) {
                val across = spread(0.55f)
                val along = spread(0.25f)
                val half = 0.06f + next() * 0.16f
                val cx = -dy * across + dx * along
                val cy = dx * across + dy * along
                marks +=
                    Mark(
                        Mark.Kind.GRAIN,
                        cx - dx * half,
                        cy - dy * half,
                        cx + dx * half,
                        cy + dy * half,
                        0.003f + next() * 0.006f,
                        (0.04f + next() * 0.07f) * (0.6f + 0.4f * age),
                        light = next() < 0.4f,
                    )
            }
            repeat(5 + (next() * 5).toInt()) {
                marks +=
                    Mark(
                        Mark.Kind.STAIN,
                        spread(0.45f),
                        spread(0.45f),
                        0f,
                        0f,
                        0.12f + next() * 0.25f,
                        (0.08f + next() * 0.16f) * (0.5f + 0.5f * age),
                    )
            }
            // A hairline crack, in a few broken steps.
            if (next() < 0.35f + 0.4f * age) {
                var x = spread(0.5f)
                var y = if (next() < 0.5f) -0.3f else 0.3f
                var heading = if (y < 0) PI.toFloat() / 2 else -PI.toFloat() / 2
                repeat(2 + (next() * 3).toInt()) {
                    heading += (next() - 0.5f) * 1.2f
                    val step = 0.05f + next() * 0.08f
                    val nx = x + cos(heading) * step
                    val ny = y + sin(heading) * step
                    marks += Mark(Mark.Kind.CRACK, x, y, nx, ny, 0.004f + next() * 0.003f, 0.16f + 0.2f * age)
                    x = nx
                    y = ny
                }
            }
            repeat(2 + (next() * 3).toInt()) {
                val x = spread(0.45f)
                val y = spread(0.45f)
                val len = 0.08f + next() * 0.22f
                marks +=
                    Mark(
                        Mark.Kind.SCRATCH,
                        x,
                        y,
                        x + (next() - 0.5f) * len,
                        y + (next() - 0.5f) * len,
                        0.006f + next() * 0.008f,
                        0.25f + next() * 0.25f,
                    )
            }
            repeat(3 + (next() * 4).toInt()) {
                val x = (next() - 0.5f) * mesh.numberSize * 0.6f
                val y = (next() - 0.5f) * mesh.numberSize * 0.8f
                marks += Mark(Mark.Kind.CHIP, x, y, x, y, 0.008f + next() * 0.012f, 0.6f + 0.3f * next())
            }
            return marks
        }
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

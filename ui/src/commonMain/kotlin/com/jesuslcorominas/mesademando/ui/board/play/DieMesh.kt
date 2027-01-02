package com.jesuslcorominas.mesademando.ui.board.play

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A vector of the space where the dice are drawn: x to the right, y up and z towards the viewer. */
internal data class Vec3(
    val x: Float,
    val y: Float,
    val z: Float,
) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)

    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)

    operator fun times(k: Float) = Vec3(x * k, y * k, z * k)

    infix fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z

    infix fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)

    fun length(): Float = sqrt(this dot this)

    fun normalized(): Vec3 = this * (1f / length())
}

/** A rotation of the space, as the 3 × 3 matrix whose rows are [r0], [r1] and [r2]. */
internal data class Rotation(
    val r0: Vec3,
    val r1: Vec3,
    val r2: Vec3,
) {
    fun apply(v: Vec3) = Vec3(r0 dot v, r1 dot v, r2 dot v)

    /** This rotation after [first]: `(this * first).apply(v) == apply(first.apply(v))`. */
    operator fun times(first: Rotation): Rotation {
        val c0 = Vec3(first.r0.x, first.r1.x, first.r2.x)
        val c1 = Vec3(first.r0.y, first.r1.y, first.r2.y)
        val c2 = Vec3(first.r0.z, first.r1.z, first.r2.z)

        fun row(r: Vec3) = Vec3(r dot c0, r dot c1, r dot c2)
        return Rotation(row(r0), row(r1), row(r2))
    }

    companion object {
        val IDENTITY = Rotation(Vec3(1f, 0f, 0f), Vec3(0f, 1f, 0f), Vec3(0f, 0f, 1f))

        /** A turn of [angle] radians around [axis], counterclockwise looking from its tip. */
        fun about(
            axis: Vec3,
            angle: Float,
        ): Rotation {
            val (x, y, z) = axis.normalized()
            val c = cos(angle)
            val s = sin(angle)
            val t = 1 - c
            return Rotation(
                Vec3(t * x * x + c, t * x * y - s * z, t * x * z + s * y),
                Vec3(t * x * y + s * z, t * y * y + c, t * y * z - s * x),
                Vec3(t * x * z - s * y, t * y * z + s * x, t * z * z + c),
            )
        }
    }
}

/**
 * A face of a die: its corners in order, the outward [normal], and where its number goes: centred on [centre],
 * reading along [right] with its top towards [up] (both on the face and of length 1).
 */
internal class DieFace(
    val corners: List<Vec3>,
    val normal: Vec3,
    val centre: Vec3,
    val right: Vec3,
    val up: Vec3,
    /** Whether the face carries a number (the rim of a token does not). */
    val numbered: Boolean = true,
)

/**
 * The solid of a die with [faces] physical faces, in face order: the face `i` carries the value `faces[i]` of the
 * system. Its size is 1 across ([radius] is the farthest corner from the centre). [numberSize] is the height of a
 * number, in the same units.
 */
internal class DieMesh(
    val faces: List<DieFace>,
    val radius: Float,
    val numberSize: Float,
    /** Whether all the faces show the number rolling at that moment (a token), instead of each its own. */
    val showsCurrentValue: Boolean = false,
    /** How much the die leans at rest, in radians from above and from the left. */
    private val lean: Float = 0.38f,
) {
    /** The tilt of the die at rest: a little from above (its top face shows) and from the left. */
    private val restTilt = Rotation.about(Vec3(1f, 0f, 0f), lean) * Rotation.about(Vec3(0f, 1f, 0f), lean * 0.85f)

    /**
     * The rotation that leaves face [index] resting towards the viewer, its number upright. A slight tilt shows
     * two other faces, so that the die has volume; the face still looks at the viewer more than any other.
     */
    fun restRotation(index: Int): Rotation {
        val face = faces[index]
        val facing = Rotation(face.right, face.up, face.normal)
        return restTilt * facing
    }

    companion object {
        /**
         * The solid for a die of [count] faces: a cube for 6, a pentagonal trapezohedron for 10 and, for any other
         * count, a token whose two faces show the value rolled.
         */
        fun of(count: Int): DieMesh =
            when (count) {
                6 -> CUBE
                10 -> D10
                else -> TOKEN
            }

        private val CUBE: DieMesh by lazy { cube() }
        private val D10: DieMesh by lazy { trapezohedron() }
        private val TOKEN: DieMesh by lazy { token() }

        private fun cube(): DieMesh {
            val h = 0.5f
            // Normal, right and up of each face; the corners follow from them.
            val axes =
                listOf(
                    Triple(Vec3(0f, 0f, 1f), Vec3(1f, 0f, 0f), Vec3(0f, 1f, 0f)),
                    Triple(Vec3(1f, 0f, 0f), Vec3(0f, 0f, -1f), Vec3(0f, 1f, 0f)),
                    Triple(Vec3(0f, 1f, 0f), Vec3(1f, 0f, 0f), Vec3(0f, 0f, -1f)),
                    Triple(Vec3(0f, -1f, 0f), Vec3(1f, 0f, 0f), Vec3(0f, 0f, 1f)),
                    Triple(Vec3(-1f, 0f, 0f), Vec3(0f, 0f, 1f), Vec3(0f, 1f, 0f)),
                    Triple(Vec3(0f, 0f, -1f), Vec3(-1f, 0f, 0f), Vec3(0f, 1f, 0f)),
                )
            val faces =
                axes.map { (n, r, u) ->
                    val c = n * h
                    DieFace(
                        listOf(c - r * h - u * h, c + r * h - u * h, c + r * h + u * h, c - r * h + u * h),
                        n,
                        c,
                        r,
                        u,
                    )
                }
            return DieMesh(faces, radius = sqrt(3f) * h, numberSize = 0.6f, lean = 0.5f)
        }

        /**
         * The die of ten faces: two apexes and two rings of five corners, the lower turned half a step. The apex
         * height makes every kite flat: for the ring at height ±[ring], `h = ring (1 + cos 36°) / (1 − cos 36°)`.
         */
        private fun trapezohedron(): DieMesh {
            val ring = 0.105f
            val c36 = cos(PI / 5).toFloat()
            val apex = ring * (1 + c36) / (1 - c36)
            val step = (2 * PI / 5).toFloat()
            val top = Vec3(0f, 0f, apex)
            val bottom = Vec3(0f, 0f, -apex)

            fun upper(k: Int) = Vec3(cos(k * step), sin(k * step), ring)

            fun lower(k: Int) = Vec3(cos(k * step + step / 2), sin(k * step + step / 2), -ring)
            val faces = mutableListOf<DieFace>()
            for (k in 0 until 5) {
                faces += kite(top, upper(k), lower(k), upper(k + 1))
                faces += kite(bottom, lower(k), upper(k + 1), lower(k + 1))
            }
            return DieMesh(faces, radius = maxOf(1f, apex), numberSize = 0.56f, lean = 0.2f)
        }

        /** A kite from its [apex], its two side corners and its [far] corner, with its number upright to the apex. */
        private fun kite(
            apex: Vec3,
            side1: Vec3,
            far: Vec3,
            side2: Vec3,
        ): DieFace {
            val corners = listOf(apex, side1, far, side2)
            val mid = (corners.reduce { a, b -> a + b }) * 0.25f
            var normal = ((side1 - apex) cross (far - apex)).normalized()
            if (normal dot mid < 0) normal = normal * -1f
            // The corners counterclockwise seen from outside.
            val ordered = if (((side1 - apex) cross (far - apex)) dot normal > 0) corners else corners.reversed()
            // The number sits between the middle of the kite and its far corner, where the face is widest.
            val centre = mid + (far - mid) * 0.06f
            val towardApex = apex - centre
            val up = (towardApex - normal * (towardApex dot normal)).normalized()
            return DieFace(ordered, normal, centre, (up cross normal).normalized(), up)
        }

        private fun token(): DieMesh {
            val sides = 16
            val thick = 0.14f
            val r = 0.5f
            val rim =
                (0 until sides).map { i ->
                    (2 * PI * i / sides).toFloat().let { Vec3(r * cos(it), r * sin(it), 0f) }
                }
            val front =
                DieFace(
                    rim.map { it + Vec3(0f, 0f, thick) },
                    Vec3(0f, 0f, 1f),
                    Vec3(0f, 0f, thick),
                    Vec3(1f, 0f, 0f),
                    Vec3(0f, 1f, 0f),
                )
            val back =
                DieFace(
                    rim.reversed().map { it - Vec3(0f, 0f, thick) },
                    Vec3(0f, 0f, -1f),
                    Vec3(0f, 0f, -thick),
                    Vec3(-1f, 0f, 0f),
                    Vec3(0f, 1f, 0f),
                )
            val edges =
                (0 until sides).map { i ->
                    val a = rim[i]
                    val b = rim[(i + 1) % sides]
                    val n = ((a + b) * 0.5f).normalized()
                    DieFace(
                        listOf(
                            a - Vec3(0f, 0f, thick),
                            b - Vec3(0f, 0f, thick),
                            b + Vec3(0f, 0f, thick),
                            a + Vec3(0f, 0f, thick),
                        ),
                        n,
                        (a + b) * 0.5f,
                        (b - a).normalized(),
                        Vec3(0f, 0f, 1f),
                        numbered = false,
                    )
                }
            return DieMesh(
                listOf(front, back) + edges,
                radius = sqrt(r * r + thick * thick),
                numberSize = 0.5f,
                showsCurrentValue = true,
            )
        }
    }
}

/**
 * The physical face where a die stops when the engine threw [value]: among the faces with that value (the
 * system can repeat values), one by [seat], so that two dice with the same value do not always look alike.
 * With a value that is not on the die, the first face.
 */
internal fun restingFace(
    faces: List<Int>,
    value: Int,
    seat: Int,
): Int {
    val matches = faces.indices.filter { faces[it] == value }
    return if (matches.isEmpty()) 0 else matches[seat % matches.size]
}

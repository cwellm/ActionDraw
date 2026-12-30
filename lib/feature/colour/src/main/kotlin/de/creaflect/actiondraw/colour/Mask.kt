package de.creaflect.actiondraw.colour

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** The shapes a gamut mask is cut in (James Gurney's colour wheel masking): a triangle, or a long diamond across the wheel. */
enum class MaskShape(val label: String, internal val corners: List<Pair<Float, Float>>) {
    /** Three colours and their mixes: one corner of the wheel, the corners short of the rim for a muted scene. */
    TRIANGLE("Triangle", listOf(0f to -1f, 0.866f to 0.5f, -0.866f to 0.5f)),

    /** Across the wheel, a pair of complements at its ends and their neighbours at its waist. */
    DIAMOND("Long diamond", listOf(0f to -1f, 0.38f to 0f, 0f to 1f, -0.38f to 0f)),
}

/**
 * A gamut mask laid on the wheel: a [shape] centred at ([x], [y]) on a wheel of radius 1 (x to
 * the right, y down), turned by [turn] degrees and [size] from its middle to its first corner.
 * What lies outside it is left out of the painting; its colours are what it shows.
 */
data class GamutMask(
    val shape: MaskShape = MaskShape.TRIANGLE,
    val x: Float = 0f,
    val y: Float = -0.25f,
    val turn: Float = 0f,
    val size: Float = 0.55f,
) {
    /** Its corners on the wheel, in order. */
    fun corners(): List<Pair<Float, Float>> {
        val a = Math.toRadians(turn.toDouble())
        val c = cos(a).toFloat()
        val s = sin(a).toFloat()
        return shape.corners.map { (px, py) -> x + size * (px * c - py * s) to y + size * (px * s + py * c) }
    }

    /** Whether the point ([px], [py]) lies inside the mask. */
    fun contains(px: Float, py: Float): Boolean {
        val pts = corners()
        var inside = false
        var j = pts.lastIndex
        for (i in pts.indices) {
            val (xi, yi) = pts[i]
            val (xj, yj) = pts[j]
            if ((yi > py) != (yj > py) && px < (xj - xi) * (py - yi) / (yj - yi) + xi) inside = !inside
            j = i
        }
        return inside
    }

    /** Whether [colour] — where it sits on [wheel] — lies inside the mask. */
    fun shows(colour: Hsv, wheel: Wheel): Boolean {
        val (px, py) = wheelPoint(wheel.angleOf(colour.h), colour.s)
        return contains(px, py)
    }

    /** Moved by ([dx], [dy]), its middle kept on the wheel. */
    fun moved(dx: Float, dy: Float): GamutMask {
        var nx = x + dx
        var ny = y + dy
        val d = hypot(nx, ny)
        if (d > 1f) {
            nx /= d
            ny /= d
        }
        return copy(x = nx, y = ny)
    }

    /** Its first corner dragged to ([px], [py]): turned and sized about its middle to follow it. */
    fun cornerAt(px: Float, py: Float): GamutMask {
        val (fx, fy) = shape.corners.first()
        val wanted = Math.toDegrees(atan2((py - y).toDouble(), (px - x).toDouble())).toFloat()
        val rest = Math.toDegrees(atan2(fy.toDouble(), fx.toDouble())).toFloat()
        return copy(turn = normalised(wanted - rest), size = hypot(px - x, py - y).coerceIn(MIN_SIZE, MAX_SIZE))
    }

    /**
     * The colours the mask shows, at [brightness] on [wheel]: its corners, the middles of its edges
     * and its middle — a corner past the rim taken at the rim.
     */
    fun colours(wheel: Wheel, brightness: Float): List<Hsv> {
        val pts = corners()
        val middles = pts.indices.map { i -> val (ax, ay) = pts[i]; val (bx, by) = pts[(i + 1) % pts.size]; (ax + bx) / 2f to (ay + by) / 2f }
        return (pts + middles + listOf(x to y)).map { (px, py) ->
            Hsv(wheel.hueAt(wheelAngle(px, py)), hypot(px, py).coerceAtMost(1f), brightness)
        }
    }

    companion object {
        const val MIN_SIZE = 0.12f
        const val MAX_SIZE = 1.2f
    }
}

package de.creaflect.actiondraw.practice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.creaflect.actiondraw.image.Attempt
import de.creaflect.actiondraw.image.Attempts
import de.creaflect.actiondraw.image.LineUp
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Comparing (F10.4): the person's drawing over its [picture] — or the picture over the drawing —
 * at a [strength], lined up by two points, the whole mirrored, or flickering between the two; and
 * every drawing of the picture, oldest first, to choose from: one subject over months.
 */
class CompareView(val picture: File, private val attempts: Attempts, chosen: Attempt? = null) {
    /** Every drawing of the picture, oldest first. */
    var all by mutableStateOf(attempts.of(picture))
        private set

    /** The drawing laid over the picture: the one asked for, else the newest. */
    var chosen by mutableStateOf(chosen ?: all.lastOrNull())
        private set

    /** How strongly what lies on top shows, 0..1. */
    var strength by mutableStateOf(0.5f)
        private set

    /** The drawing over the picture, or the picture over the drawing. */
    var drawingOnTop by mutableStateOf(true)
        private set

    /** The whole of it mirrored: your drawing — and the picture — seen with fresh eyes. */
    var mirrored by mutableStateOf(false)
        private set

    /** The two trading places, each alone in turn, rather than one over the other. */
    var flickering by mutableStateOf(false)
        private set

    /** While flickering: whether the drawing is the one up. */
    var flickerShowsDrawing by mutableStateOf(false)
        private set

    /** The points picked so far while lining up — two on the picture, then two on the drawing — or null while not. */
    var lining by mutableStateOf<List<Pair<Float, Float>>?>(null)
        private set

    fun choose(attempt: Attempt) {
        chosen = attempt
        lining = null
    }

    /** Keeps [drawing] as a drawing of the picture, and lays it over it. False where it could not be kept. */
    fun add(drawing: File, seconds: Int?): Boolean {
        val kept = attempts.add(picture, drawing, seconds) ?: return false
        all = attempts.of(picture)
        chosen = all.firstOrNull { it.drawing == kept.drawing } ?: kept
        return true
    }

    /** Takes [attempt] away, and the copy kept of it. */
    fun remove(attempt: Attempt) {
        attempts.remove(picture, attempt)
        all = attempts.of(picture)
        if (chosen?.drawing == attempt.drawing) chosen = all.lastOrNull()
    }

    fun stronger() {
        strength = (strength + STRENGTH_STEP).coerceAtMost(1f).roundTenths()
    }

    fun weaker() {
        strength = (strength - STRENGTH_STEP).coerceAtLeast(0f).roundTenths()
    }

    fun swapOrder() {
        drawingOnTop = !drawingOnTop
    }

    fun toggleMirror() {
        mirrored = !mirrored
    }

    fun toggleFlicker() {
        flickering = !flickering
        flickerShowsDrawing = false
    }

    /** The flicker's next turn: the other one alone. */
    fun flick() {
        if (flickering) flickerShowsDrawing = !flickerShowsDrawing
    }

    /** Starts lining the drawing up: two points on the picture, then the same two on the drawing. */
    fun startLining() {
        if (chosen != null) lining = emptyList()
    }

    fun cancelLining() {
        lining = null
    }

    /**
     * A point picked while lining up, as shares of what is shown — the picture for the first two,
     * the drawing for the next two. With the fourth the drawing is lined up, and kept so.
     */
    fun pick(x: Float, y: Float) {
        val points = (lining ?: return) + (x.coerceIn(0f, 1f) to y.coerceIn(0f, 1f))
        if (points.size < 4) {
            lining = points
            return
        }
        val attempt = chosen ?: return
        val lineUp = LineUp(points[0], points[1], points[2], points[3])
        lining = null
        attempts.lineUp(picture, attempt, lineUp)?.let { lined -> replace(attempt, lined) }
    }

    /** Lined up no longer: the drawing fitted over the picture again. */
    fun clearLineUp() {
        val attempt = chosen ?: return
        attempts.lineUp(picture, attempt, null)?.let { replace(attempt, it) }
    }

    private fun replace(was: Attempt, now: Attempt) {
        all = all.map { if (it.drawing == was.drawing) now else it }
        chosen = now
    }

    private fun Float.roundTenths(): Float = Math.round(this * 10f) / 10f

    companion object {
        const val STRENGTH_STEP = 0.1f
    }
}

/**
 * Where a drawing lies over its picture: a point of the drawing, in its pixels, is at
 * `scale · turned(point) + (dx, dy)` in the picture's pixels, turned by [degrees].
 */
data class Placement(val scale: Float, val degrees: Float, val dx: Float, val dy: Float) {
    fun place(x: Float, y: Float): Pair<Float, Float> {
        val a = Math.toRadians(degrees.toDouble())
        val c = cos(a).toFloat()
        val s = sin(a).toFloat()
        return (scale * (c * x - s * y) + dx) to (scale * (s * x + c * y) + dy)
    }
}

/** [content] fitted whole inside [container], centred, neither turned: how a drawing not lined up lies. */
fun fitInside(containerW: Float, containerH: Float, contentW: Float, contentH: Float): Placement {
    val scale = minOf(containerW / contentW, containerH / contentH)
    return Placement(scale, 0f, (containerW - contentW * scale) / 2f, (containerH - contentH * scale) / 2f)
}

/**
 * Where a drawing of [drawingW] × [drawingH] lies over a picture of [pictureW] × [pictureH]: lined up
 * so its two points fall on the picture's two — scaled, turned and moved — or, not lined up (or
 * its two points one), fitted whole inside the picture.
 */
fun placementOf(lineUp: LineUp?, pictureW: Float, pictureH: Float, drawingW: Float, drawingH: Float): Placement {
    val fitted = fitInside(pictureW, pictureH, drawingW, drawingH)
    lineUp ?: return fitted
    val (pax, pay) = lineUp.pictureA.let { (x, y) -> x * pictureW to y * pictureH }
    val (pbx, pby) = lineUp.pictureB.let { (x, y) -> x * pictureW to y * pictureH }
    val (dax, day) = lineUp.drawingA.let { (x, y) -> x * drawingW to y * drawingH }
    val (dbx, dby) = lineUp.drawingB.let { (x, y) -> x * drawingW to y * drawingH }
    val onDrawing = hypot(dbx - dax, dby - day)
    if (onDrawing < 1e-3f) return fitted
    val scale = hypot(pbx - pax, pby - pay) / onDrawing
    val degrees = Math.toDegrees((atan2(pby - pay, pbx - pax) - atan2(dby - day, dbx - dax)).toDouble()).toFloat()
    val turned = Placement(scale, degrees, 0f, 0f).place(dax, day)
    return Placement(scale, degrees, pax - turned.first, pay - turned.second)
}

package de.creaflect.actiondraw.image

import java.io.File

/**
 * One of the person's drawings of a picture (F10.4): the [drawing] kept beside the picture, when it
 * was made ([date], ms since the epoch), how long it took where that is known ([seconds]), the
 * file it came [from] — so a sketch saved again replaces its own attempt rather than adding
 * another — and how it was [linedUp] with the picture, if it was.
 */
data class Attempt(
    val drawing: File,
    val date: Long,
    val seconds: Int? = null,
    val from: String? = null,
    val linedUp: LineUp? = null,
)

/**
 * A drawing lined up with its picture by two points: where they are on the picture and on the
 * drawing, as shares of each one's width and height (0..1) — so the line-up holds whatever size
 * either is drawn at.
 */
data class LineUp(
    val pictureA: Pair<Float, Float>,
    val pictureB: Pair<Float, Float>,
    val drawingA: Pair<Float, Float>,
    val drawingB: Pair<Float, Float>,
)

/**
 * The person's drawings of each picture, kept beside the picture — in its folder, so they travel
 * with it, whether it is a drawing folder's or a board's. Best-effort as the seen and redo files
 * are: a folder that cannot be written to keeps no drawings.
 */
interface Attempts {
    /** The drawings of [picture], oldest first. */
    fun of(picture: File): List<Attempt>

    /**
     * Keeps [drawing] as an attempt at [picture]: copied beside the picture, dated now. One [from]
     * the same file as one kept before takes that one's place. The attempt, or null where it
     * could not be kept.
     */
    fun add(picture: File, drawing: File, seconds: Int? = null, from: File? = drawing): Attempt?

    /** Takes [attempt] away from [picture], and the copy kept of it. */
    fun remove(picture: File, attempt: Attempt)

    /** [attempt] lined up with [picture] as [lineUp] says — or no longer, for null. The attempt as it is now. */
    fun lineUp(picture: File, attempt: Attempt, lineUp: LineUp?): Attempt?

    /** No drawings kept anywhere: what a test that does not care gets. */
    object None : Attempts {
        override fun of(picture: File): List<Attempt> = emptyList()
        override fun add(picture: File, drawing: File, seconds: Int?, from: File?): Attempt? = null
        override fun remove(picture: File, attempt: Attempt) = Unit
        override fun lineUp(picture: File, attempt: Attempt, lineUp: LineUp?): Attempt? = null
    }
}

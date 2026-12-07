package de.creaflect.actiondraw.model

import kotlinx.serialization.Serializable

// How the person's drawings of a folder's pictures are stored: `.actiondraw_attempts.json` beside
// the pictures, each picture's file name to its drawings, the drawings themselves in `_drawings/`.
// A field added here must be optional.

@Serializable
data class AttemptJson(
    /** The drawing's path in the picture's folder: `_drawings/…`. */
    val path: String,
    /** When it was made, ms since the epoch. */
    val date: Long,
    val seconds: Int? = null,
    /** The file it came from, absolute: a sketch saved again replaces its own. */
    val from: String? = null,
    /** Lined up by two points: picture A, picture B, drawing A, drawing B, each x then y as shares. */
    val lineUp: List<Float>? = null,
)

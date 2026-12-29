package de.creaflect.actiondraw.colour

import java.io.File

/**
 * The palette files the Colour room saves — a GIMP or Krita palette, Adobe's swatch exchange,
 * Photoshop's swatches, CSS — as the room encodes them. Written whole or not at all.
 */
fun interface PaletteFiles {
    /** [bytes] into [target]; the file written, or null when it could not be. */
    fun write(target: File, bytes: ByteArray): File?
}

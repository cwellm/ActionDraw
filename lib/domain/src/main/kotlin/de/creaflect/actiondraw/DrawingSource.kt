package de.creaflect.actiondraw

import java.io.File

/**
 * One place the Practice room draws from (F12.4): a drawing folder — read as it is each time — or a
 * [board], whose pictures are its own copies. Switched [on] or off as a whole; the list of them is
 * kept from one run to the next, and the seen and redo of each stay in its own folder.
 */
data class DrawingSource(val dir: File, val board: Boolean = false, val on: Boolean = true) {
    /** The same place, whatever the case of its path or whether it is on. */
    fun isAt(other: DrawingSource): Boolean = board == other.board && dir.samePathAs(other.dir)
}

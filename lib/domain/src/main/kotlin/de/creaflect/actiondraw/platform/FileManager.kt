package de.creaflect.actiondraw.platform

import java.io.File

/**
 * Shows a folder in the host's own file manager — Explorer, Files. Swappable, so a test can see a
 * folder shown without a window opening.
 */
fun interface FileManager {
    /** True when the folder was handed over. */
    fun show(dir: File): Boolean

    companion object {
        /** No file manager: a folder is shown nowhere. Where a host has none, or a test wants none. */
        val None = FileManager { false }
    }
}

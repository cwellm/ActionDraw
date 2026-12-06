package de.creaflect.actiondraw.platform

import java.awt.Desktop
import java.io.File

/** The desktop's own file manager: a folder opened as Explorer opens it. */
object DesktopFileManager : FileManager {
    override fun show(dir: File): Boolean = dir.isDirectory && runCatching { Desktop.getDesktop().open(dir) }.isSuccess
}

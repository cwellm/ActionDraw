package de.creaflect.actiondraw.colour

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** [PaletteFiles] on the disk: the bytes go to a file of their own first, then take the name. */
object FilePaletteFiles : PaletteFiles {
    override fun write(target: File, bytes: ByteArray): File? = runCatching {
        target.absoluteFile.parentFile?.mkdirs()
        val temp = File(target.absoluteFile.parentFile, target.name + ".tmp")
        temp.writeBytes(bytes)
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        target
    }.getOrNull()
}

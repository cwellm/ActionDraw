package de.creaflect.actiondraw

import java.io.File

/**
 * Windows treats `C:\Boards\Test` and `c:\boards\test` as one folder, and so does this — a board
 * reached through a differently-cased path is still the same board. Every place that compares
 * two folders goes through here rather than spelling the rule out again.
 */
fun File.samePathAs(other: File): Boolean = absolutePath.equals(other.absolutePath, ignoreCase = true)

/**
 * True when this lies somewhere inside [folder]. The separator is part of the test on purpose:
 * `Drachen2` sits next to `Drachen`, not inside it, however much their names look alike.
 */
fun File.isInside(folder: File): Boolean {
    if (samePathAs(folder)) return false
    val prefix = folder.absolutePath.trimEnd(File.separatorChar) + File.separatorChar
    return absolutePath.startsWith(prefix, ignoreCase = true)
}

/**
 * A name Windows accepts for a file or a folder: its forbidden characters become `_`, and the
 * spaces and dots it would trim away are gone already. A board called "Wings: study" lives in
 * `Wings_ study`.
 */
fun safeFileName(name: String): String = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().trimEnd('.')

/**
 * Where [kept] is now, if the person's folders moved from [from] to [to] (F12.3): the same place
 * inside [to]. Only when [kept] is [from] or lies inside it, is gone, and is found there — null
 * when it was elsewhere, is still where it was, or is not in [to] either.
 */
fun followed(kept: File, from: File, to: File): File? {
    if (!kept.samePathAs(from) && !kept.isInside(from)) return null
    if (kept.exists()) return null
    val rest = kept.absolutePath.substring(from.absolutePath.trimEnd(File.separatorChar).length)
    return File(to.absolutePath.trimEnd(File.separatorChar) + rest).takeIf { it.exists() }
}

/**
 * What moved, when a folder once at [from] is found at [to]: the two with the names they end in
 * alike taken off. `D:\Library\Boards` found at `E:\Library\Boards` is the drive that moved —
 * `D:\` to `E:\` — and whatever else was on it is looked for there too.
 */
fun movedRoot(from: File, to: File): Pair<File, File> {
    var a = from.absoluteFile
    var b = to.absoluteFile
    while (a.name.isNotEmpty() && a.name.equals(b.name, ignoreCase = true)) {
        a = a.parentFile ?: break
        b = b.parentFile ?: break
    }
    return a to b
}

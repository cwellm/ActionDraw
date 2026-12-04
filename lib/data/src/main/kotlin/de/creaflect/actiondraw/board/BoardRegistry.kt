package de.creaflect.actiondraw.board

import de.creaflect.actiondraw.followed
import de.creaflect.actiondraw.isInside
import de.creaflect.actiondraw.model.BoardEntryJson
import de.creaflect.actiondraw.newId
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Which folder each board lives in.
 *
 * Boards used to be *found* by scanning the boards home, which quietly tied a board's identity to
 * its location: point the home somewhere else and yesterday's boards were gone from the list, and
 * a board's name had to be its folder's name, so a leftover folder could block its own name. The
 * registry records the mapping instead — a board keeps its folder wherever the home points, and
 * deleting a board deletes exactly the folder that board was in.
 *
 * Lives next to the settings file, and like it, all IO is best-effort: an unreadable registry
 * means the scan elsewhere is all we know, not a broken app.
 */
internal class BoardRegistry(private val dir: File) {
    private val file: File get() = File(dir, FILE_NAME)

    fun entries(): List<BoardEntry> = runCatching {
        file.takeIf { it.isFile }
            ?.readText()
            ?.removePrefix("")
            ?.let { json.decodeFromString(ListSerializer(BoardEntryJson.serializer()), it).map { e -> e.toEntry() } }
            .orEmpty()
    }.getOrDefault(emptyList())

    fun entryFor(folder: File): BoardEntry? = entries().firstOrNull { it.isAt(folder) }

    /** Records [folder] as a board, or updates the name of one already recorded there. */
    fun register(name: String, folder: File, ownsFolder: Boolean): BoardEntry {
        val existing = entryFor(folder)
        val entry = existing?.copy(name = name)
            ?: BoardEntry(
                id = newId(),
                name = name,
                path = folder.absolutePath,
                ownsFolder = ownsFolder,
            )
        save(entries().filterNot { it.isAt(folder) } + entry)
        return entry
    }

    fun forget(folder: File) = save(entries().filterNot { it.isAt(folder) })

    /**
     * The registered board [folder] sits inside — the nearest one, so a board two levels down
     * belongs to its immediate parent rather than to the top of the tree. Null when it stands
     * on its own.
     *
     * Nesting needs nothing stored: a sub-board is simply a board whose folder lies inside
     * another board's folder, which the recorded paths already say.
     */
    fun parentOf(folder: File): BoardEntry? =
        entries().filter { it.contains(folder) }.maxByOrNull { it.path.length }

    /** Every registered board below [folder], however deep — what deleting that folder takes. */
    fun descendantsOf(folder: File): List<BoardEntry> = entries().filter { it.isInside(folder) }

    /**
     * Follows a folder that has moved: the board at [from] is now at [to], and so is everything
     * nested inside it, since a folder takes its contents with it. One rewrite keeps the whole
     * subtree's records true rather than leaving descendants pointing into thin air.
     */
    fun repath(from: File, to: File) {
        val cut = from.absolutePath.trimEnd(File.separatorChar).length
        save(
            entries().map { entry ->
                when {
                    entry.isAt(from) -> entry.copy(path = to.absolutePath)
                    entry.isInside(from) -> entry.copy(path = to.absolutePath + entry.path.substring(cut))
                    else -> entry
                }
            },
        )
    }

    /**
     * Follows the person's folders from [from] to [to] (F12.3): every entry inside [from] whose
     * folder is gone, and is found at the same place inside [to], is recorded there now — its id,
     * name and owner kept. An entry already made there meanwhile gives way to the one followed.
     */
    fun follow(from: File, to: File) {
        val all = entries()
        val moved = all.mapNotNull { entry -> followed(entry.dir, from, to)?.let { entry to entry.copy(path = it.absolutePath) } }.toMap()
        if (moved.isEmpty()) return
        save(all.mapNotNull { entry -> moved[entry] ?: entry.takeIf { moved.values.none { m -> entry.isAt(m.dir) } } })
    }

    /**
     * Forgets the boards that were deleted: a folder gone from a folder that is still there, and
     * what was nested inside it. A board whose whole place is gone — a drive not connected, a home
     * moved — is kept: it may come back, or be followed ([follow]).
     */
    fun prune() {
        val all = entries()
        val deleted = all.filter { !it.dir.isDirectory && it.dir.parentFile?.isDirectory == true }
        val dropped = all.filter { entry -> deleted.any { entry.isAt(it.dir) || entry.isInside(it.dir) } }.toSet()
        if (dropped.isNotEmpty()) save(all - dropped)
    }

    private fun save(list: List<BoardEntry>) {
        runCatching {
            dir.mkdirs()
            file.writeText(json.encodeToString(ListSerializer(BoardEntryJson.serializer()), list.map { it.toJson() }))
        }
    }

    companion object {
        const val FILE_NAME = "boards.json"
        private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    }
}

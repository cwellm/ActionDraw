package de.creaflect.actiondraw.concept

import de.creaflect.actiondraw.board.toEntry
import de.creaflect.actiondraw.board.toJson
import de.creaflect.actiondraw.followed
import de.creaflect.actiondraw.isInside
import de.creaflect.actiondraw.model.ConceptEntryJson
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Which folder each concept lives in, keyed by the concept's id — because boards refer to a
 * concept by id and must still find it after its folder has moved. The same shape as
 * `BoardRegistry`, kept beside the settings file, all IO best-effort.
 */
internal class ConceptRegistry(private val dir: File) {
    private val file: File get() = File(dir, FILE_NAME)

    fun entries(): List<ConceptEntry> = runCatching {
        file.takeIf { it.isFile }
            ?.readText()
            ?.removePrefix("")
            ?.let { json.decodeFromString(ListSerializer(ConceptEntryJson.serializer()), it).map { e -> e.toEntry() } }
            .orEmpty()
    }.getOrDefault(emptyList())

    fun byId(id: String): ConceptEntry? = entries().firstOrNull { it.id == id }

    fun entryFor(folder: File): ConceptEntry? = entries().firstOrNull { it.isAt(folder) }

    /** Records [folder] as the concept [id], or refreshes the name and kind of one already there. */
    fun register(id: String, name: String, kind: String, folder: File): ConceptEntry {
        val entry = ConceptEntry(id = id, name = name, kind = kind, path = folder.absolutePath)
        save(entries().filterNot { it.isAt(folder) || it.id == id } + entry)
        return entry
    }

    fun forget(folder: File) = save(entries().filterNot { it.isAt(folder) })

    /** Follows a folder that has moved. */
    fun repath(from: File, to: File) {
        val cut = from.absolutePath.trimEnd(File.separatorChar).length
        save(
            entries().map { entry ->
                when {
                    entry.isAt(from) -> entry.copy(path = to.absolutePath)
                    entry.dir.isInside(from) -> entry.copy(path = to.absolutePath + entry.path.substring(cut))
                    else -> entry
                }
            },
        )
    }

    /** Follows the person's folders from [from] to [to], as `BoardRegistry.follow` does — ids kept. */
    fun follow(from: File, to: File) {
        val all = entries()
        val moved = all.mapNotNull { entry -> followed(entry.dir, from, to)?.let { entry to entry.copy(path = it.absolutePath) } }.toMap()
        if (moved.isEmpty()) return
        save(all.mapNotNull { entry -> moved[entry] ?: entry.takeIf { moved.values.none { m -> entry.isAt(m.dir) || entry.id == m.id } } })
    }

    /**
     * Forgets the concepts that were deleted — a folder gone from a folder still there — and keeps
     * those whose whole place is gone, a drive not connected, a home moved, as `BoardRegistry.prune`.
     */
    fun prune() {
        val all = entries()
        val deleted = all.filter { !it.dir.isDirectory && it.dir.parentFile?.isDirectory == true }
        val dropped = all.filter { entry -> deleted.any { entry.isAt(it.dir) || entry.dir.isInside(it.dir) } }.toSet()
        if (dropped.isNotEmpty()) save(all - dropped)
    }

    private fun save(list: List<ConceptEntry>) {
        runCatching {
            dir.mkdirs()
            file.writeText(json.encodeToString(ListSerializer(ConceptEntryJson.serializer()), list.map { it.toJson() }))
        }
    }

    companion object {
        const val FILE_NAME = "concepts.json"
        private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    }
}

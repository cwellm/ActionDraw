package de.creaflect.actiondraw.image

import de.creaflect.actiondraw.io.Folders
import de.creaflect.actiondraw.model.AttemptJson
import de.creaflect.actiondraw.samePathAs
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The [Attempts] over the files (F10.4): beside each picture, in its folder, `.actiondraw_attempts.json`
 * names each picture's drawings, and the drawings themselves are copies in `_drawings/` — so they
 * travel with the folder, and the drawing kept is the drawing as it was when it was brought in.
 * Best-effort, as the seen and redo files are.
 */
internal object FileAttempts : Attempts {
    const val FILE_NAME = ".actiondraw_attempts.json"
    const val DRAWINGS_DIR = "_drawings"

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    private val format = MapSerializer(String.serializer(), ListSerializer(AttemptJson.serializer()))
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm").withZone(ZoneId.systemDefault())

    override fun of(picture: File): List<Attempt> {
        val folder = picture.absoluteFile.parentFile ?: return emptyList()
        return read(folder)[picture.name].orEmpty().map { it.toAttempt(folder) }.sortedBy { it.date }
    }

    override fun add(picture: File, drawing: File, seconds: Int?, from: File?): Attempt? = runCatching {
        val folder = picture.absoluteFile.parentFile ?: return null
        if (!drawing.isFile) return null
        val now = System.currentTimeMillis()
        val all = read(folder)
        val kept = all[picture.name].orEmpty()
        // A drawing from the same file as one kept before — a sketch saved again — takes its place.
        val same = from?.let { f -> kept.firstOrNull { k -> k.from?.let { File(it).samePathAs(f) } == true } }
        val dir = File(folder, DRAWINGS_DIR).apply { mkdirs() }
        same?.let { File(folder, it.path).delete() }
        val name = "${picture.nameWithoutExtension} ${stamp.format(Instant.ofEpochMilli(now))}.${drawing.extension.ifEmpty { "png" }}"
        val copy = Folders.freeFile(File(dir, name))
        drawing.copyTo(copy)
        val entry = AttemptJson(
            path = "$DRAWINGS_DIR/${copy.name}",
            date = now,
            seconds = seconds,
            from = from?.absolutePath,
            lineUp = same?.lineUp,
        )
        write(folder, all + (picture.name to (kept.filterNot { it === same } + entry)))
        entry.toAttempt(folder)
    }.getOrNull()

    override fun remove(picture: File, attempt: Attempt) {
        runCatching {
            val folder = picture.absoluteFile.parentFile ?: return
            val all = read(folder)
            val kept = all[picture.name].orEmpty()
            val gone = kept.filter { File(folder, it.path).samePathAs(attempt.drawing) }
            if (gone.isEmpty()) return
            // Only ever a copy kept here: a drawing brought in from elsewhere is left where it was.
            gone.forEach { File(folder, it.path).takeIf { f -> f.isDirectlyIn(File(folder, DRAWINGS_DIR)) }?.delete() }
            val rest = kept - gone.toSet()
            write(folder, if (rest.isEmpty()) all - picture.name else all + (picture.name to rest))
        }
    }

    override fun lineUp(picture: File, attempt: Attempt, lineUp: LineUp?): Attempt? = runCatching {
        val folder = picture.absoluteFile.parentFile ?: return null
        val all = read(folder)
        val kept = all[picture.name].orEmpty()
        val at = kept.indexOfFirst { File(folder, it.path).samePathAs(attempt.drawing) }.takeIf { it >= 0 } ?: return null
        val changed = kept[at].copy(lineUp = lineUp?.let { listOf(it.pictureA, it.pictureB, it.drawingA, it.drawingB).flatMap { (x, y) -> listOf(x, y) } })
        write(folder, all + (picture.name to kept.toMutableList().also { it[at] = changed }))
        changed.toAttempt(folder)
    }.getOrNull()

    private fun read(folder: File): Map<String, List<AttemptJson>> = runCatching {
        File(folder, FILE_NAME).takeIf { it.isFile }?.readText()?.let { json.decodeFromString(format, it) }
    }.getOrNull().orEmpty()

    private fun write(folder: File, all: Map<String, List<AttemptJson>>) {
        val file = File(folder, FILE_NAME)
        if (all.isEmpty()) file.delete() else file.writeText(json.encodeToString(format, all))
    }

    private fun AttemptJson.toAttempt(folder: File): Attempt = Attempt(
        drawing = File(folder, path),
        date = date,
        seconds = seconds,
        from = from,
        linedUp = lineUp?.takeIf { it.size == 8 }?.let { p -> LineUp(p[0] to p[1], p[2] to p[3], p[4] to p[5], p[6] to p[7]) },
    )

    private fun File.isDirectlyIn(dir: File): Boolean = runCatching { canonicalFile.parentFile == dir.canonicalFile }.getOrDefault(false)
}

package de.creaflect.actiondraw

import de.creaflect.actiondraw.io.AppDirs
import java.io.File
import java.util.Properties

/**
 * The [Preferences], kept in `~/.actiondraw/settings.properties` — unlike the per-folder seen and
 * redo files they belong to the installation. All IO is best-effort: an unreadable or unwritable
 * file simply means "no memory".
 *
 * [dirs] is injectable so tests never touch the real user's.
 */
internal class Settings(private val dirs: AppDirs = AppDirs.current) : Preferences {
    private val file: File get() = File(dirs.config, FILE_NAME)

    override fun lastFolder(): File? = runCatching {
        read().getProperty(KEY_LAST_FOLDER)
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.isDirectory } // not there today -> not offered, but kept (lastFolderKept)
    }.getOrNull()

    override fun lastFolderKept(): File? = folder(KEY_LAST_FOLDER)

    override fun setLastFolder(folder: File) = set(KEY_LAST_FOLDER, folder.absolutePath)

    override fun reducedMotion(): Boolean? = runCatching { read().getProperty(KEY_REDUCED_MOTION)?.toBooleanStrictOrNull() }.getOrNull()

    override fun setReducedMotion(on: Boolean) = set(KEY_REDUCED_MOTION, on.toString())

    override fun practiceBoard(): File? = runCatching { read().getProperty(KEY_PRACTICE_BOARD)?.takeIf { it.isNotBlank() }?.let(::File) }.getOrNull()

    override fun setPracticeBoard(dir: File?) {
        val props = read()
        if (dir == null) props.remove(KEY_PRACTICE_BOARD) else props.setProperty(KEY_PRACTICE_BOARD, dir.absolutePath)
        write(props)
    }

    override fun drawingSources(): List<DrawingSource>? = runCatching {
        val props = read()
        val count = props.getProperty(KEY_DRAWING_SOURCES)?.toIntOrNull() ?: return null
        (0 until count).mapNotNull { i ->
            val path = props.getProperty("$KEY_DRAWING_SOURCE.$i")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            DrawingSource(
                File(path),
                board = props.getProperty("$KEY_DRAWING_SOURCE.$i.board")?.toBooleanStrictOrNull() ?: false,
                on = props.getProperty("$KEY_DRAWING_SOURCE.$i.on")?.toBooleanStrictOrNull() ?: true,
            )
        }
    }.getOrNull()

    override fun setDrawingSources(sources: List<DrawingSource>) {
        val props = read()
        props.stringPropertyNames().filter { it.startsWith("$KEY_DRAWING_SOURCE.") }.forEach(props::remove)
        props.setProperty(KEY_DRAWING_SOURCES, sources.size.toString())
        sources.forEachIndexed { i, source ->
            props.setProperty("$KEY_DRAWING_SOURCE.$i", source.dir.absolutePath)
            props.setProperty("$KEY_DRAWING_SOURCE.$i.board", source.board.toString())
            props.setProperty("$KEY_DRAWING_SOURCE.$i.on", source.on.toString())
        }
        write(props)
    }

    override fun practiceSetup(): SessionSetup? = runCatching {
        val props = read()
        val interval = props.getProperty(KEY_SETUP_INTERVAL)?.toIntOrNull() ?: return null
        SessionSetup(
            plan = SessionPlans.resolve(props.getProperty(KEY_SETUP_PLAN), props.getProperty(KEY_SETUP_PLAN_TEXT)),
            intervalSeconds = interval,
            autoAdvance = props.getProperty(KEY_SETUP_AUTO_ADVANCE)?.toBooleanStrictOrNull() ?: true,
            viewMode = props.getProperty(KEY_SETUP_VIEW)?.let { name -> ViewMode.entries.firstOrNull { it.name == name } } ?: ViewMode.NONE,
            gridMode = props.getProperty(KEY_SETUP_GRID)?.let { name -> GridMode.entries.firstOrNull { it.name == name } } ?: GridMode.OFF,
            temperature = props.getProperty(KEY_SETUP_TEMPERATURE)?.toFloatOrNull() ?: 0f,
        )
    }.getOrNull()

    override fun setPracticeSetup(setup: SessionSetup) {
        val props = read()
        // Not `plan?.let { setProperty } ?: remove`: setProperty answers with the value before, null
        // the first time — and that took the plan straight out again.
        val plan = setup.plan
        if (plan == null) {
            props.remove(KEY_SETUP_PLAN)
            props.remove(KEY_SETUP_PLAN_TEXT)
        } else {
            props.setProperty(KEY_SETUP_PLAN, plan.name)
            props.setProperty(KEY_SETUP_PLAN_TEXT, PlanText.of(plan))
        }
        props.setProperty(KEY_SETUP_INTERVAL, setup.intervalSeconds.toString())
        props.setProperty(KEY_SETUP_AUTO_ADVANCE, setup.autoAdvance.toString())
        props.setProperty(KEY_SETUP_VIEW, setup.viewMode.name)
        props.setProperty(KEY_SETUP_GRID, setup.gridMode.name)
        props.setProperty(KEY_SETUP_TEMPERATURE, setup.temperature.toString())
        write(props)
    }

    override fun tiltShading(): Boolean = runCatching { read().getProperty(KEY_TILT_SHADING)?.toBooleanStrictOrNull() }.getOrNull() ?: true

    override fun setTiltShading(on: Boolean) = set(KEY_TILT_SHADING, on.toString())

    override fun lastRoom(): String? = runCatching { read().getProperty(KEY_LAST_ROOM)?.takeIf { it.isNotBlank() } }.getOrNull()

    override fun setLastRoom(room: String) = set(KEY_LAST_ROOM, room)

    override fun conceptsHome(): File = folder(KEY_CONCEPTS_HOME) ?: dirs.defaultConceptsHome

    override fun setConceptsHome(dir: File) = set(KEY_CONCEPTS_HOME, dir.absolutePath)

    override fun sketchesHome(): File = folder(KEY_SKETCHES_HOME) ?: dirs.defaultSketchesHome

    override fun setSketchesHome(dir: File) = set(KEY_SKETCHES_HOME, dir.absolutePath)

    override fun collagesHome(): File = folder(KEY_COLLAGES_HOME) ?: dirs.defaultCollagesHome

    override fun setCollagesHome(dir: File) = set(KEY_COLLAGES_HOME, dir.absolutePath)

    override fun snapByDefault(): Boolean = runCatching { read().getProperty(KEY_SNAP)?.toBoolean() }.getOrNull() ?: false

    override fun setSnapByDefault(on: Boolean) = set(KEY_SNAP, on.toString())

    override fun boardsHome(): File = folder(KEY_BOARDS_HOME) ?: dirs.defaultBoardsHome

    override fun setBoardsHome(dir: File) = set(KEY_BOARDS_HOME, dir.absolutePath)

    override fun recentBoards(): List<File> = kept(KEY_RECENT_BOARD, MAX_RECENT_BOARDS).filter { it.isDirectory }

    // Written from the list as kept, not as found: a board on a drive not connected today is
    // still one of the recent ones when it is back (F12.3).
    override fun addRecentBoard(dir: File) =
        setRecentBoards(listOf(dir.absoluteFile) + kept(KEY_RECENT_BOARD, MAX_RECENT_BOARDS).filter { !it.samePathAs(dir) })

    override fun removeRecentBoard(dir: File) = setRecentBoards(kept(KEY_RECENT_BOARD, MAX_RECENT_BOARDS).filter { !it.samePathAs(dir) })

    private fun setRecentBoards(boards: List<File>) {
        val props = read()
        (0 until MAX_RECENT_BOARDS).forEach { props.remove("$KEY_RECENT_BOARD.$it") }
        boards.take(MAX_RECENT_BOARDS).forEachIndexed { i, f -> props.setProperty("$KEY_RECENT_BOARD.$i", f.absolutePath) }
        write(props)
    }

    override fun recentSketches(): List<File> = kept(KEY_RECENT_SKETCH, MAX_RECENT_SKETCHES).filter { it.isFile }

    override fun addRecentSketch(file: File) {
        val next = (listOf(file.absoluteFile) + kept(KEY_RECENT_SKETCH, MAX_RECENT_SKETCHES).filter { it.absoluteFile != file.absoluteFile })
            .take(MAX_RECENT_SKETCHES)
        val props = read()
        (0 until MAX_RECENT_SKETCHES).forEach { props.remove("$KEY_RECENT_SKETCH.$it") }
        next.forEachIndexed { i, f -> props.setProperty("$KEY_RECENT_SKETCH.$i", f.absolutePath) }
        write(props)
    }

    override fun recentCollages(): List<File> = kept(KEY_RECENT_COLLAGE, MAX_RECENT_COLLAGES).filter { it.isFile }

    override fun addRecentCollage(file: File) {
        val next = (listOf(file.absoluteFile) + kept(KEY_RECENT_COLLAGE, MAX_RECENT_COLLAGES).filter { !it.samePathAs(file) })
            .take(MAX_RECENT_COLLAGES)
        val props = read()
        (0 until MAX_RECENT_COLLAGES).forEach { props.remove("$KEY_RECENT_COLLAGE.$it") }
        next.forEachIndexed { i, f -> props.setProperty("$KEY_RECENT_COLLAGE.$i", f.absolutePath) }
        write(props)
    }

    override fun leadPresetsJson(): String? = runCatching { read().getProperty(KEY_LEAD_PRESETS)?.takeIf { it.isNotBlank() } }.getOrNull()

    override fun setLeadPresetsJson(json: String) = set(KEY_LEAD_PRESETS, json)

    override fun colourRoomJson(): String? = runCatching { read().getProperty(KEY_COLOUR_ROOM)?.takeIf { it.isNotBlank() } }.getOrNull()

    override fun setColourRoomJson(json: String) = set(KEY_COLOUR_ROOM, json)

    override fun glass(): GlassSetting? = runCatching {
        val props = read()
        val optic = props.getProperty(KEY_GLASS_OPTIC)?.takeIf { it.isNotBlank() } ?: return null
        GlassSetting(
            optic,
            props.getProperty(KEY_GLASS_MAGNIFICATION).toFloat(),
            props.getProperty(KEY_GLASS_RADIUS).toFloat(),
            props.getProperty(KEY_GLASS_BEND)?.toFloatOrNull() ?: 1f,
        )
    }.getOrNull()

    override fun setGlass(setting: GlassSetting) {
        val props = read()
        props.setProperty(KEY_GLASS_OPTIC, setting.optic)
        props.setProperty(KEY_GLASS_MAGNIFICATION, setting.magnification.toString())
        props.setProperty(KEY_GLASS_RADIUS, setting.radius.toString())
        props.setProperty(KEY_GLASS_BEND, setting.bend.toString())
        write(props)
    }

    // ---- Where the person's things are (F12.3) ----

    override fun homeChosen(home: Home): Boolean = folder(keyOf(home)) != null

    override fun libraryAsked(): Boolean = runCatching { read().getProperty(KEY_LIBRARY_ASKED)?.toBooleanStrictOrNull() }.getOrNull() ?: false

    override fun setLibraryAsked() = set(KEY_LIBRARY_ASKED, true.toString())

    override fun followHome(from: File, to: File) {
        val props = read()
        // A place, not what is said of it: `recentBoard.3`, `drawingSource.0` — not `drawingSource.0.on`.
        val followed = props.stringPropertyNames()
            .filter { key -> FOLLOWED.any { key == it || (key.startsWith("$it.") && key.substringAfter("$it.").all(Char::isDigit)) } }
            .mapNotNull { key ->
                val kept = props.getProperty(key)?.takeIf { it.isNotBlank() }?.let(::File) ?: return@mapNotNull null
                followed(kept, from, to)?.let { key to it }
            }
        if (followed.isEmpty()) return
        followed.forEach { (key, there) -> props.setProperty(key, there.absolutePath) }
        write(props)
    }

    private fun keyOf(home: Home): String = when (home) {
        Home.BOARDS -> KEY_BOARDS_HOME
        Home.CONCEPTS -> KEY_CONCEPTS_HOME
        Home.SKETCHES -> KEY_SKETCHES_HOME
        Home.COLLAGES -> KEY_COLLAGES_HOME
    }

    /** A recent list as it is kept — what is not there today, a drive not connected, included. */
    private fun kept(key: String, max: Int): List<File> = runCatching {
        val props = read()
        (0 until max)
            .mapNotNull { props.getProperty("$key.$it")?.takeIf { p -> p.isNotBlank() } }
            .map(::File)
    }.getOrDefault(emptyList())

    private fun folder(key: String): File? = runCatching { read().getProperty(key)?.takeIf { it.isNotBlank() }?.let(::File) }.getOrNull()

    private fun set(key: String, value: String) {
        val props = read()
        props.setProperty(key, value)
        write(props)
    }

    private fun read(): Properties = Properties().also { props ->
        runCatching { file.takeIf { it.isFile }?.inputStream()?.use(props::load) }
    }

    private fun write(props: Properties) {
        runCatching {
            dirs.config.mkdirs()
            file.outputStream().use { props.store(it, "ActionDraw settings") }
        }
    }

    companion object {
        const val FILE_NAME = "settings.properties"
        private const val KEY_LAST_FOLDER = "lastFolder"
        private const val KEY_LAST_ROOM = "lastRoom"
        private const val KEY_TILT_SHADING = "tiltShading"
        private const val KEY_PRACTICE_BOARD = "practiceBoard"
        private const val KEY_REDUCED_MOTION = "reducedMotion"
        private const val KEY_BOARDS_HOME = "boardsHome"
        private const val KEY_SNAP = "snapByDefault"
        private const val KEY_CONCEPTS_HOME = "conceptsHome"
        private const val KEY_SKETCHES_HOME = "sketchesHome"
        private const val KEY_RECENT_SKETCH = "recentSketch"
        private const val MAX_RECENT_SKETCHES = 12
        private const val KEY_COLLAGES_HOME = "collagesHome"
        private const val KEY_RECENT_COLLAGE = "recentCollage"
        private const val MAX_RECENT_COLLAGES = 12
        private const val KEY_LEAD_PRESETS = "leadPresets"
        private const val KEY_COLOUR_ROOM = "colourRoom"
        private const val KEY_RECENT_BOARD = "recentBoard"
        private const val MAX_RECENT_BOARDS = 5
        private const val KEY_GLASS_OPTIC = "glassOptic"
        private const val KEY_GLASS_MAGNIFICATION = "glassMagnification"
        private const val KEY_GLASS_RADIUS = "glassRadius"
        private const val KEY_GLASS_BEND = "glassBend"
        private const val KEY_LIBRARY_ASKED = "libraryAsked"
        private const val KEY_DRAWING_SOURCES = "drawingSources"
        private const val KEY_DRAWING_SOURCE = "drawingSource"
        private const val KEY_SETUP_PLAN = "practicePlan"
        private const val KEY_SETUP_PLAN_TEXT = "practicePlanText"
        private const val KEY_SETUP_INTERVAL = "practiceInterval"
        private const val KEY_SETUP_AUTO_ADVANCE = "practiceAutoAdvance"
        private const val KEY_SETUP_VIEW = "practiceView"
        private const val KEY_SETUP_GRID = "practiceGrid"
        private const val KEY_SETUP_TEMPERATURE = "practiceTemperature"

        /** What a moved home takes along: the remembered places that may lie inside it. */
        private val FOLLOWED =
            listOf(KEY_LAST_FOLDER, KEY_PRACTICE_BOARD, KEY_RECENT_BOARD, KEY_RECENT_SKETCH, KEY_RECENT_COLLAGE, KEY_DRAWING_SOURCE)
    }
}

package de.creaflect.actiondraw

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.creaflect.actiondraw.board.BoardState
import de.creaflect.actiondraw.concept.ConceptState
import de.creaflect.actiondraw.platform.FileDialogs
import de.creaflect.actiondraw.platform.FileManager
import de.creaflect.actiondraw.practice.PracticeState
import java.io.File

/** How a place on *Where your things are* stands. */
enum class Whereabouts {
    /** It is there. */
    FOUND,

    /** Not there yet, and nothing lost: a home left as it came is made when it is first used; no drawing folder chosen yet. */
    NOT_YET,

    /** Chosen, and not found — a drive not connected, a folder moved or renamed. Nothing of it is forgotten. */
    MISSING,
}

/**
 * One place on the page: a home ([home]), or — [home] null — a folder Practice draws from
 * ([source]; none while there is none yet). [tag] tells the rows apart.
 */
data class Place(
    val name: String,
    val home: Home?,
    val dir: File?,
    val where: Whereabouts,
    val source: DrawingSource? = null,
    val tag: String = home?.name ?: "DRAWING-0",
)

/**
 * *Where your things are* (F12.3): every home the person's things live in, and the folder Practice
 * draws from, in one place — each changed there, each opened in the file manager; and the library,
 * one folder with a folder for each home inside, chosen once. All of it is kept where the settings
 * are kept (`~/.actiondraw`), so the app can be moved, updated or reinstalled and still finds it.
 *
 * A home chosen and not found says so and can be looked for; what was kept inside it is followed
 * to where it is found ([moveHome]). Nothing is forgotten for being out of reach.
 */
class LibraryState(
    private val lib: Lib,
    private val dialogs: FileDialogs,
    private val files: FileManager,
    private val boards: BoardState,
    private val concepts: ConceptState,
    private val practice: PracticeState,
) {
    private val preferences: Preferences get() = lib.preferences

    /** Bumped on every change, so the page reads the places again. */
    var tick by mutableStateOf(0)
        private set

    /** Until the person was asked, once, where their things should live: then the page opens by itself, asking. */
    var asking by mutableStateOf(!preferences.libraryAsked())
        private set

    /** What went wrong last, said on the page; null when nothing did. */
    var problem by mutableStateOf<String?>(null)
        private set

    /** The homes, then the drawing folders, as they stand now. */
    fun places(): List<Place> = Home.entries.map { home ->
        val dir = preferences.home(home)
        val where = when {
            dir.isDirectory -> Whereabouts.FOUND
            preferences.homeChosen(home) -> Whereabouts.MISSING
            else -> Whereabouts.NOT_YET
        }
        Place(home.label, home, dir, where)
    } + drawingFolders()

    /**
     * The folders Practice draws from, on or off (F12.4) — its boards live in the boards' home —
     * or, while there is none, one row to choose the first.
     */
    private fun drawingFolders(): List<Place> {
        val folders = practice.sources.filter { !it.board }
        if (folders.isEmpty()) return listOf(Place(DRAWING_FOLDER, null, null, Whereabouts.NOT_YET))
        return folders.mapIndexed { i, source ->
            val where = if (source.dir.isDirectory) Whereabouts.FOUND else Whereabouts.MISSING
            Place(DRAWING_FOLDER, null, source.dir, where, source, "DRAWING-$i")
        }
    }

    /** The places chosen and not found: what the palette says, quietly, until they are. */
    fun missing(): List<Place> = places().filter { it.where == Whereabouts.MISSING }

    /** Shows [place] in the file manager. False when it is not there, or could not be shown. */
    fun open(place: Place): Boolean = place.dir?.takeIf { it.isDirectory }?.let(files::show) ?: false

    /**
     * Changes where [place] is — for one not found, looks for it: a folder chosen, the dialog
     * opened as near to where it was as is still there.
     */
    fun change(place: Place) {
        val title = if (place.where == Whereabouts.MISSING) "Where is “${place.name}” now?" else "${place.name}: choose a folder"
        val dir = dialogs.chooseFolder(place.dir?.let(::nearestThere), title) ?: return
        if (place.home == null) {
            // A folder found where it moved, or another in its place; the first one, added.
            place.source?.let { practice.replace(it, dir) } ?: practice.addFolder(dir)
            changed()
        } else {
            setHome(place.home, dir)
        }
    }

    /** [home] lives in [dir] from now on; what was kept in the old one, gone and found there, follows. */
    fun setHome(home: Home, dir: File) {
        val moved = lib.moveHome(home, dir)
        if (Home.BOARDS in moved) boards.homeMoved()
        if (Home.CONCEPTS in moved) concepts.homeMoved()
        practice.lookAgain()
        changed()
    }

    /** Asks for the library folder, and puts everything in it. */
    fun chooseLibrary() {
        val start = Home.entries.map { preferences.home(it).parentFile }.firstOrNull { it?.isDirectory == true }
        val root = dialogs.chooseFolder(start, "Your library: one folder for all your things") ?: return
        putEverythingIn(root)
    }

    /**
     * The library: [root] with a folder for each home inside — *Boards*, *Concepts*, *Sketches*,
     * *Collages*. One there already is taken as it is (also as *ActionDraw Boards*, …, as the
     * homes are called beside the person's own folders); the others are made. False, with the
     * [problem] said, when one could not be made: then no home is pointed into [root].
     */
    fun putEverythingIn(root: File): Boolean {
        val homes = Home.entries.associateWith { inLibrary(root, it) }
        val unmade = homes.values.firstOrNull { !it.isDirectory && !it.mkdirs() }
        if (unmade != null) {
            problem = "Could not make ${unmade.path} — is the folder writable?"
            return false
        }
        homes.forEach { (home, dir) -> setHome(home, dir) }
        settle()
        return true
    }

    /** The person keeps their things where they are: not asked again. */
    fun keepAsItIs() = settle()

    /** The page closed: asked once, never again. */
    fun closed() {
        problem = null
        settle()
    }

    private fun settle() {
        if (!asking) return
        preferences.setLibraryAsked()
        asking = false
        changed()
    }

    private fun changed() {
        problem = null
        tick++
    }

    companion object {
        const val DRAWING_FOLDER = "Drawing folder"

        /** Where [home] lives in a library at [root]: the folder there already, else the one to make. */
        fun inLibrary(root: File, home: Home): File =
            listOf(File(root, home.label), File(root, "ActionDraw ${home.label}")).firstOrNull { it.isDirectory } ?: File(root, home.label)

        /** [dir], or the nearest folder above it still there: where to start looking for it. */
        fun nearestThere(dir: File): File? = generateSequence(dir.absoluteFile) { it.parentFile }.firstOrNull { it.isDirectory }
    }
}

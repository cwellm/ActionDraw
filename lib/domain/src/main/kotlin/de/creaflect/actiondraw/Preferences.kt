package de.creaflect.actiondraw

import java.io.File

/**
 * What the person chose, kept for the next run: the folders things go in, the room and the
 * source they used last, how the app should behave. It belongs to the installation, not to a
 * board. Remembering is best-effort: what cannot be kept is simply not remembered.
 */
interface Preferences {
    /** The folder Practice drew from last time, or null if unknown or no longer a folder. */
    fun lastFolder(): File?

    /** The folder Practice drew from last time as it is kept — there or not, a drive not connected. */
    fun lastFolderKept(): File?

    fun setLastFolder(folder: File)

    /** Reduced motion as chosen in ActionDraw; null until chosen, when the system's preference counts. */
    fun reducedMotion(): Boolean?

    fun setReducedMotion(on: Boolean)

    /** The board the Practice room draws from, or null while a folder is the source. */
    fun practiceBoard(): File?

    fun setPracticeBoard(dir: File?)

    /**
     * The folders and boards the Practice room draws from, and which are on (F12.4) — as kept,
     * there or not; null until they were first kept, when the [lastFolder] and [practiceBoard] of
     * before are what it drew from.
     */
    fun drawingSources(): List<DrawingSource>?

    fun setDrawingSources(sources: List<DrawingSource>)

    /** The timing and the lens the last session in the Practice room started with; null before the first. */
    fun practiceSetup(): SessionSetup?

    fun setPracticeSetup(setup: SessionSetup)

    /** Whether a tilted pen shades with the side of the lead; on unless it was turned off. */
    fun tiltShading(): Boolean

    fun setTiltShading(on: Boolean)

    /** The room the app was in when it was last used, by name. */
    fun lastRoom(): String?

    fun setLastRoom(room: String)

    /** Where new concepts go. Need not exist yet. */
    fun conceptsHome(): File

    fun setConceptsHome(dir: File)

    /** Where sketches are saved unless another folder is chosen. Need not exist yet. */
    fun sketchesHome(): File

    fun setSketchesHome(dir: File)

    /** Where new collages are kept. Need not exist yet. */
    fun collagesHome(): File

    fun setCollagesHome(dir: File)

    /** Align dragged cards to their neighbours' centre lines. Off unless switched on. */
    fun snapByDefault(): Boolean

    fun setSnapByDefault(on: Boolean)

    /** Where new top-level boards go. Need not exist yet. */
    fun boardsHome(): File

    fun setBoardsHome(dir: File)

    /** Board folders opened lately, most recent first; vanished ones are left out. */
    fun recentBoards(): List<File>

    fun addRecentBoard(dir: File)

    /** Forgets a board — when it is deleted or has moved, so it stops showing up as recent. */
    fun removeRecentBoard(dir: File)

    /** Sketch documents saved or opened lately, anywhere; vanished ones are left out. */
    fun recentSketches(): List<File>

    fun addRecentSketch(file: File)

    /** Collage documents kept or opened lately, anywhere; vanished ones are left out. */
    fun recentCollages(): List<File>

    fun addRecentCollage(file: File)

    /** The Tune panel's leads, as the sketch side encodes them; null when there are none. */
    fun leadPresetsJson(): String?

    fun setLeadPresetsJson(json: String)

    /** The Colour room as it was left — its wheel, palettes and checker — as the room encodes it; null until it first changed. */
    fun colourRoomJson(): String?

    fun setColourRoomJson(json: String)

    /** The glass as it was last settled — chosen or put away — or null until it first was. */
    fun glass(): GlassSetting?

    fun setGlass(setting: GlassSetting)

    // ---- Where the person's things are (F12.3) ----

    /** [home]'s folder: as chosen, or the default beside the user's own folders. Need not exist. */
    fun home(home: Home): File = when (home) {
        Home.BOARDS -> boardsHome()
        Home.CONCEPTS -> conceptsHome()
        Home.SKETCHES -> sketchesHome()
        Home.COLLAGES -> collagesHome()
    }

    fun setHome(home: Home, dir: File) = when (home) {
        Home.BOARDS -> setBoardsHome(dir)
        Home.CONCEPTS -> setConceptsHome(dir)
        Home.SKETCHES -> setSketchesHome(dir)
        Home.COLLAGES -> setCollagesHome(dir)
    }

    /** Whether [home] was chosen, rather than left at its default — a chosen one not found is missing, a default one is merely not made yet. */
    fun homeChosen(home: Home): Boolean

    /** Whether the person has been asked, once, where their things should live. */
    fun libraryAsked(): Boolean

    fun setLibraryAsked()

    /**
     * The person's folders moved from [from] to [to] — found again elsewhere, a drive with a new
     * letter: what is remembered inside [from] and gone there — recent boards, sketches and
     * collages, the folder and the board Practice draws from — is remembered inside [to] where it
     * is found there.
     */
    fun followHome(from: File, to: File)
}

/**
 * The glass held over a picture, as it is kept between runs: its optic by name, how much larger it
 * shows, its radius in dp, and how much it bends laid over the whole picture.
 */
data class GlassSetting(val optic: String, val magnification: Float, val radius: Float, val bend: Float = 1f)

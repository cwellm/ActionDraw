package de.creaflect.actiondraw

import de.creaflect.actiondraw.board.Board
import de.creaflect.actiondraw.board.BoardCreation
import de.creaflect.actiondraw.platform.Browser
import de.creaflect.actiondraw.platform.FileDialogs
import de.creaflect.actiondraw.platform.FileManager
import de.creaflect.actiondraw.platform.HostPreferences
import de.creaflect.actiondraw.platform.SystemClipboard
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * *Where your things are* (F12.3): each home and the drawing folder as they stand, the library set
 * once, a home not found looked for — and what was kept in it found with it.
 */
class LibraryStateTest {
    private val root: File = Files.createTempDirectory("library").toFile()

    @AfterTest
    fun cleanup() {
        root.deleteRecursively()
    }

    /** The folder dialog answers with [next], and remembers where it was asked to start. */
    private val dialogs = object : FileDialogs by FileDialogs.None {
        var next: File? = null
        val starts = mutableListOf<File?>()
        override fun chooseFolder(start: File?, title: String): File? {
            starts += start
            return next
        }
    }

    private val shown = mutableListOf<File>()
    private val files = FileManager { shown += it; true }

    private fun rooms(): Rooms =
        Rooms(FileLib(root), HostServices(SystemClipboard.None, Browser.None, dialogs, HostPreferences { false }, files))

    private fun Rooms.place(home: Home?): Place = library.places().single { it.home == home }

    @Test
    fun theFirstStartAsksOnceAndNeverAgain() {
        val first = rooms()
        assertTrue(first.library.asking, "not asked yet: the page opens by itself")
        first.library.keepAsItIs()
        assertFalse(first.library.asking)
        assertFalse(rooms().library.asking, "and on the next start it does not ask again")
    }

    @Test
    fun closingThePageCountsAsAsked() {
        rooms().library.closed()
        assertFalse(rooms().library.asking)
    }

    @Test
    fun homesLeftAsTheyCameAreNotYetMadeNotMissing() {
        val rooms = rooms()
        Home.entries.forEach { assertEquals(Whereabouts.NOT_YET, rooms.place(it).where, it.label) }
        assertEquals(Whereabouts.NOT_YET, rooms.place(null).where, "no drawing folder chosen yet")
        assertNull(rooms.place(null).dir)
        assertTrue(rooms.library.missing().isEmpty(), "nothing to say on the palette")
    }

    @Test
    fun theLibraryTakesTheFoldersThereAndMakesTheRest() {
        val library = File(root, "Library")
        val boards = File(library, "Boards").apply { mkdirs() }
        val concepts = File(library, "ActionDraw Concepts").apply { mkdirs() }
        val rooms = rooms()

        assertTrue(rooms.library.putEverythingIn(library))

        assertEquals(boards.absolutePath, rooms.place(Home.BOARDS).dir?.absolutePath, "taken as it is")
        assertEquals(concepts.absolutePath, rooms.place(Home.CONCEPTS).dir?.absolutePath, "taken as it is, by the name the homes go by")
        assertEquals(File(library, "Sketches").absolutePath, rooms.place(Home.SKETCHES).dir?.absolutePath, "made")
        assertEquals(File(library, "Collages").absolutePath, rooms.place(Home.COLLAGES).dir?.absolutePath, "made")
        Home.entries.forEach { assertEquals(Whereabouts.FOUND, rooms.place(it).where, it.label) }
        assertFalse(rooms.library.asking, "the question answered")
        assertEquals(boards.absolutePath, rooms().lib.preferences.boardsHome().absolutePath, "and kept for the next start")
    }

    @Test
    fun aLibraryThatCannotBeMadeSaysSoAndPointsNothingThere() {
        val notAFolder = File(root, "file").apply { writeText("") }
        val rooms = rooms()

        assertFalse(rooms.library.putEverythingIn(notAFolder))

        assertNotNull(rooms.library.problem)
        Home.entries.forEach { assertFalse(rooms.lib.preferences.homeChosen(it), it.label) }
        assertTrue(rooms.library.asking, "still to be answered")
    }

    @Test
    fun aHomeNotFoundSaysSoIsLookedForNearbyAndFoundWithWhatWasInIt() {
        val d = File(root, "D/Library")
        val first = rooms()
        assertTrue(first.library.putEverythingIn(d))
        val board = assertIs<BoardCreation.Created>(first.lib.boards.create(File(d, "Boards"), Board(name = "Drachen"))).dir
        first.lib.preferences.setLastFolder(File(root, "D/Pictures").apply { mkdirs() })

        assertTrue(File(root, "D").renameTo(File(root, "E"))) // the drive is back under another letter
        val rooms = rooms()
        Home.entries.forEach { assertEquals(Whereabouts.MISSING, rooms.place(it).where, it.label) }
        assertEquals(Whereabouts.MISSING, rooms.place(null).where, "the drawing folder too")
        assertEquals(5, rooms.library.missing().size, "said on the palette")
        assertNull(rooms.practice.folder)

        dialogs.next = File(root, "E/Library/Boards")
        rooms.library.change(rooms.place(Home.BOARDS))

        assertEquals(root.absolutePath, dialogs.starts.single()?.absolutePath, "looked for from the nearest folder still there")
        assertTrue(rooms.library.missing().isEmpty(), "one found, all found: ${rooms.library.missing()}")
        assertTrue(rooms.boards.available().any { it.dir.absolutePath == File(root, "E/Library/Boards/${board.name}").absolutePath }, "the board with it")
        assertEquals(File(root, "E/Pictures").absolutePath, rooms.practice.folder?.absolutePath, "and Practice draws from its folder again")
    }

    @Test
    fun aPlaceIsShownInTheFileManagerOnlyWhenItIsThere() {
        val rooms = rooms()
        assertFalse(rooms.library.open(rooms.place(Home.BOARDS)), "not made yet")
        assertTrue(shown.isEmpty())

        val boards = File(root, "Boards").apply { mkdirs() }
        rooms.library.setHome(Home.BOARDS, boards)
        assertTrue(rooms.library.open(rooms.place(Home.BOARDS)))
        assertEquals(listOf(boards.absolutePath), shown.map { it.absolutePath })
    }

    @Test
    fun theDrawingFolderIsChosenHereForPractice() {
        val pictures = File(root, "Pictures").apply { mkdirs() }
        val rooms = rooms()
        dialogs.next = pictures

        rooms.library.change(rooms.place(null))

        assertEquals(pictures.absolutePath, rooms.practice.folder?.absolutePath)
        assertEquals(Whereabouts.FOUND, rooms.place(null).where)
    }

    @Test
    fun aChangeCancelledChangesNothing() {
        val rooms = rooms()
        val before = rooms.library.tick
        rooms.library.change(rooms.place(Home.SKETCHES))
        assertEquals(before, rooms.library.tick)
        assertFalse(rooms.lib.preferences.homeChosen(Home.SKETCHES))
    }

    @Test
    fun aDrawingFolderNotFoundIsLookedForAndTakesItsOwnPlace() {
        val rooms = rooms()
        val gone = File(root, "Old pictures")
        rooms.practice.addFolder(File(root, "Hands").apply { mkdirs() })
        rooms.practice.addFolder(gone)
        val missing = rooms.library.places().single { it.dir?.absolutePath == gone.absolutePath }
        assertEquals(Whereabouts.MISSING, missing.where)
        assertEquals(listOf("DRAWING-0", "DRAWING-1"), rooms.library.places().filter { it.home == null }.map { it.tag }, "a row each")

        dialogs.next = File(root, "New pictures").apply { mkdirs() }
        rooms.library.change(missing)
        assertEquals(listOf("Hands", "New pictures"), rooms.practice.sources.map { it.dir.name }, "in its own place, not beside it")
    }
}

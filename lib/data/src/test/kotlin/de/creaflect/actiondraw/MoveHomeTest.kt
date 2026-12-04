package de.creaflect.actiondraw

import de.creaflect.actiondraw.board.Board
import de.creaflect.actiondraw.board.BoardCreation
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

/** A home pointed somewhere else (F12.3): what moved with it is followed, what stayed is left. */
class MoveHomeTest {
    private val home: File = Files.createTempDirectory("move-home").toFile()

    @AfterTest
    fun cleanup() {
        home.deleteRecursively()
    }

    @Test
    fun oneHomeFoundFindsTheOthersThatMovedWithIt() {
        val lib = FileLib(home)
        val d = File(home, "D/Library")
        Home.entries.forEach { lib.preferences.setHome(it, File(d, it.label).apply { mkdirs() }) }
        lib.preferences.setLastFolder(File(home, "D/Pictures/Hands").apply { mkdirs() })
        val board = assertIs<BoardCreation.Created>(lib.boards.create(File(d, "Boards"), Board(name = "Drachen"))).dir

        File(home, "D").renameTo(File(home, "E")) // the drive came back with another letter
        val e = File(home, "E/Library")
        val moved = FileLib(home).moveHome(Home.BOARDS, File(e, "Boards"))

        val after = FileLib(home)
        assertEquals(Home.entries.toList(), moved, "the boards' home first, then the others found with it")
        Home.entries.forEach { assertEquals(File(e, it.label).absolutePath, after.preferences.home(it).absolutePath, it.label) }
        assertEquals(File(home, "E/Pictures/Hands").absolutePath, after.preferences.lastFolder()?.absolutePath, "the drawing folder: it was on that drive too")
        assertNotNull(after.boards.entryFor(File(e, "Boards/${board.name}")), "the board recorded is recorded where it is")
    }

    @Test
    fun aHomeChangedWhileTheOldOneIsThereTakesNothingAlong() {
        val lib = FileLib(home)
        val old = File(home, "Boards").apply { mkdirs() }
        val board = assertIs<BoardCreation.Created>(lib.boards.create(old, Board(name = "Drachen"))).dir
        File(home, "Library/Boards/${board.name}").mkdirs() // something of the same name in the new place

        assertEquals(listOf(Home.BOARDS), lib.moveHome(Home.BOARDS, File(home, "Library/Boards")))
        assertNotNull(FileLib(home).boards.entryFor(board), "the board stays where it is")
        assertEquals(File(home, "Library/Boards").absolutePath, FileLib(home).preferences.boardsHome().absolutePath)
    }
}

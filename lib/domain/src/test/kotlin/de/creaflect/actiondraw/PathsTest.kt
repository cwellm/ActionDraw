package de.creaflect.actiondraw

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The domain's rules on names and paths: what a folder may be called, and which lies inside which. */
class PathsTest {
    @Test
    fun safeNamesHaveNothingWindowsRefuses() {
        assertEquals("a_b_c_d", safeFileName("a/b\\c:d"))
        assertEquals("Wings_ study", safeFileName("Wings: study"))
        assertEquals("Drachen", safeFileName("  Drachen.. "), "nor the spaces and dots Windows would trim")
        assertEquals("_______", safeFileName("*?\"<>|/"))
    }

    @Test
    fun aFolderIsTheSameWhateverItsCase() {
        assertTrue(File("C:\\Boards\\Test").samePathAs(File("c:\\boards\\test")))
        assertFalse(File("C:\\Boards\\Test").samePathAs(File("C:\\Boards\\Test2")))
    }

    @Test
    fun aNeighbourWithALongerNameIsNotInside() {
        val board = File("C:\\Boards\\Drachen")
        assertTrue(File(board, "Wings").isInside(board))
        assertFalse(File("C:\\Boards\\Drachen2").isInside(board), "beside it, however alike the names")
        assertFalse(board.isInside(board), "a folder is not inside itself")
    }

    @Test
    fun whatIsGoneFromAFolderThatMovedIsFollowedWhereItIsFound() {
        val tmp = Files.createTempDirectory("followed").toFile()
        try {
            val from = File(tmp, "D/Library")
            val to = File(tmp, "E/Library")
            val there = File(to, "Boards/Drachen").apply { mkdirs() }
            assertEquals(there.absolutePath, followed(File(from, "Boards/Drachen"), from, to)?.absolutePath)
            assertEquals(to.absolutePath, followed(from, from, to)?.absolutePath, "the folder itself, too")
            assertNull(followed(File(from, "Boards/Wings"), from, to), "not found there either: left as it was")
            assertNull(followed(File(tmp, "Else/Boards/Drachen"), from, to), "not in the folder that moved")

            val still = File(from, "Boards/Still").apply { mkdirs() }
            File(to, "Boards/Still").mkdirs()
            assertNull(followed(still, from, to), "still where it was: not touched, whatever is found elsewhere")
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun whatMovedIsWhatTheTwoPlacesDoNotShare() {
        assertEquals(File("D:\\") to File("E:\\"), movedRoot(File("D:\\Library\\Boards"), File("E:\\Library\\Boards")), "the drive")
        assertEquals(File("D:\\") to File("E:\\"), movedRoot(File("D:\\library\\boards"), File("E:\\Library\\Boards")), "whatever the case")
        assertEquals(File("D:\\Art") to File("D:\\Art2"), movedRoot(File("D:\\Art\\Boards"), File("D:\\Art2\\Boards")))
        val from = File("C:\\Users\\me\\ActionDraw Boards")
        val to = File("D:\\Library\\Boards")
        assertEquals(from to to, movedRoot(from, to), "names unalike: the two themselves")
    }
}

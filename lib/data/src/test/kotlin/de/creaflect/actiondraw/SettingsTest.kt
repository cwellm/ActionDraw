package de.creaflect.actiondraw

import de.creaflect.actiondraw.io.AppDirs
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * What is kept in `~/.actiondraw` of where the person's things are (F12.3): out of reach is not
 * forgotten, a moved home takes the places inside it along, and the library is asked for once.
 */
class SettingsTest {
    private val home: File = Files.createTempDirectory("settings").toFile()

    @AfterTest
    fun cleanup() {
        home.deleteRecursively()
    }

    private fun settings() = Settings(AppDirs(home))

    private fun paths(files: List<File>) = files.map { it.absolutePath }

    @Test
    fun aRecentBoardOutOfReachIsKeptWhenAnotherIsOpened() {
        val settings = settings()
        val away = File(home, "X/Boards/Drachen") // on a drive not connected
        val here = File(home, "Boards/Wings").apply { mkdirs() }
        settings.addRecentBoard(away)
        settings.addRecentBoard(here)
        assertEquals(paths(listOf(here)), paths(settings.recentBoards()), "only what is there is offered")

        away.mkdirs() // the drive is back
        assertEquals(paths(listOf(here, away)), paths(settings().recentBoards()), "and what was out of reach is back with it")
    }

    @Test
    fun aRecentSketchOutOfReachIsKeptWhenAnotherIsSaved() {
        val settings = settings()
        val away = File(home, "X/Sketches/a.adsketch")
        val here = File(home, "Sketches/b.adsketch").apply { parentFile.mkdirs(); writeText("") }
        settings.addRecentSketch(away)
        settings.addRecentSketch(here)
        away.parentFile.mkdirs()
        away.writeText("")
        assertEquals(paths(listOf(here, away)), paths(settings().recentSketches()))
    }

    @Test
    fun aMovedFolderTakesTheRememberedPlacesInsideItAlong() {
        val settings = settings()
        val from = File(home, "D")
        val to = File(home, "E")
        settings.setLastFolder(File(from, "Pictures/Hands"))
        settings.addRecentBoard(File(from, "Library/Boards/Drachen"))
        val outside = File(home, "Else/Board").apply { mkdirs() }
        settings.addRecentBoard(outside)
        settings.addRecentSketch(File(from, "Library/Sketches/a.adsketch"))
        settings.addRecentCollage(File(from, "Library/Collages/c.adcollage"))
        settings.setPracticeBoard(File(from, "Library/Boards/Drachen"))

        val pictures = File(to, "Pictures/Hands").apply { mkdirs() }
        val board = File(to, "Library/Boards/Drachen").apply { mkdirs() }
        val sketch = File(to, "Library/Sketches/a.adsketch").apply { parentFile.mkdirs(); writeText("") }
        val collage = File(to, "Library/Collages/c.adcollage").apply { parentFile.mkdirs(); writeText("") }
        settings.followHome(from, to)

        val after = settings()
        assertEquals(pictures.absolutePath, after.lastFolder()?.absolutePath, "the folder Practice draws from")
        assertEquals(paths(listOf(outside, board)), paths(after.recentBoards()), "in their order; what was elsewhere stays")
        assertEquals(paths(listOf(sketch)), paths(after.recentSketches()))
        assertEquals(paths(listOf(collage)), paths(after.recentCollages()))
        assertEquals(board.absolutePath, after.practiceBoard()?.absolutePath, "the board Practice draws from")
    }

    @Test
    fun aHomeIsChosenOnceItIsSet() {
        val settings = settings()
        assertFalse(settings.homeChosen(Home.SKETCHES), "left as it came")
        assertEquals(File(home, "ActionDraw Sketches").absolutePath, settings.home(Home.SKETCHES).absolutePath)

        val dir = File(home, "Library/Sketches")
        settings.setHome(Home.SKETCHES, dir)
        assertTrue(settings().homeChosen(Home.SKETCHES))
        assertEquals(dir.absolutePath, settings().home(Home.SKETCHES).absolutePath)
        assertFalse(settings().homeChosen(Home.COLLAGES), "one home chosen is not all of them")
    }

    @Test
    fun theLibraryIsAskedForOnce() {
        assertFalse(settings().libraryAsked())
        settings().setLibraryAsked()
        assertTrue(settings().libraryAsked())
    }
}

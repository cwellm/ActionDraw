package de.creaflect.actiondraw.image

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The person's drawings, kept beside their pictures (F10.4): copied in, found again, lined up, taken away, moved along. */
class FileAttemptsTest {
    private val root: File = Files.createTempDirectory("attempts").toFile()
    private val folder = File(root, "Hands").apply { mkdirs() }
    private val picture = File(folder, "hand.png").apply { writeText("picture") }

    @AfterTest
    fun cleanup() {
        root.deleteRecursively()
    }

    private fun drawing(name: String, text: String = name) = File(root, name).apply { writeText(text) }

    @Test
    fun aDrawingIsCopiedBesideItsPictureAndFoundAgainOldestFirst() {
        val photo = drawing("photo.jpg")
        val first = assertNotNull(FileAttempts.add(picture, photo, seconds = 120))
        Thread.sleep(5)
        FileAttempts.add(picture, drawing("scan.png"))

        assertEquals(File(folder, "_drawings"), first.drawing.parentFile, "beside the picture, in its folder")
        assertEquals("photo.jpg", photo.readText(), "the drawing brought in is left as it was")
        assertEquals("photo.jpg", first.drawing.readText(), "and a copy kept")
        assertTrue(File(folder, FileAttempts.FILE_NAME).isFile)
        val kept = FileAttempts.of(picture)
        assertEquals(listOf(120, null), kept.map { it.seconds }, "oldest first")
        assertTrue(FileAttempts.of(File(folder, "other.png")).isEmpty(), "another picture has none")
    }

    @Test
    fun aSketchSavedAgainTakesItsOwnPlace() {
        val sketch = drawing("sketch.png", "first")
        val before = assertNotNull(FileAttempts.add(picture, sketch))
        FileAttempts.lineUp(picture, before, LineUp(0.1f to 0.1f, 0.9f to 0.9f, 0.2f to 0.2f, 0.8f to 0.8f))
        sketch.writeText("second")
        FileAttempts.add(picture, sketch)

        val kept = FileAttempts.of(picture).single()
        assertEquals("second", kept.drawing.readText(), "the sketch as it is now")
        assertEquals(1, File(folder, "_drawings").listFiles()!!.size, "the copy before replaced, not kept beside it")
        assertNotNull(kept.linedUp, "lined up as it was")
    }

    @Test
    fun aLineUpIsKeptAndTakenOffAgain() {
        val attempt = assertNotNull(FileAttempts.add(picture, drawing("photo.jpg")))
        val lineUp = LineUp(0.25f to 0.1f, 0.5f to 0.9f, 0.3f to 0.2f, 0.6f to 0.8f)
        assertEquals(lineUp, FileAttempts.lineUp(picture, attempt, lineUp)?.linedUp)
        assertEquals(lineUp, FileAttempts.of(picture).single().linedUp, "read back")
        FileAttempts.lineUp(picture, attempt, null)
        assertNull(FileAttempts.of(picture).single().linedUp)
    }

    @Test
    fun aDrawingTakenAwayTakesItsCopyAlongAndNothingElse() {
        val photo = drawing("photo.jpg")
        val attempt = assertNotNull(FileAttempts.add(picture, photo))
        FileAttempts.remove(picture, attempt)
        assertTrue(FileAttempts.of(picture).isEmpty())
        assertFalse(attempt.drawing.exists(), "the copy gone")
        assertTrue(photo.exists(), "the drawing it was brought in from untouched")
        assertFalse(File(folder, FileAttempts.FILE_NAME).exists(), "nothing left to keep: no file")
    }

    @Test
    fun theDrawingsMoveWithTheirFolder() {
        FileAttempts.add(picture, drawing("photo.jpg"))
        val moved = File(root, "Hands, moved")
        assertTrue(folder.renameTo(moved))
        val found = FileAttempts.of(File(moved, "hand.png")).single()
        assertTrue(found.drawing.isFile, "found where the folder is now: ${found.drawing}")
    }

    @Test
    fun nothingIsKeptOfADrawingThatIsNotThere() {
        assertNull(FileAttempts.add(picture, File(root, "gone.png")))
        assertTrue(FileAttempts.of(picture).isEmpty())
    }
}

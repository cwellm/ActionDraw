package de.creaflect.actiondraw

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import de.creaflect.actiondraw.handoff.Handed
import de.creaflect.actiondraw.image.LineUp
import de.creaflect.actiondraw.platform.FileDialogs
import de.creaflect.actiondraw.practice.CompareView
import de.creaflect.actiondraw.practice.PracticePage
import de.creaflect.actiondraw.practice.PracticeState
import de.creaflect.actiondraw.practice.fitInside
import de.creaflect.actiondraw.practice.placementOf
import de.creaflect.actiondraw.ui.CompareScreen
import de.creaflect.actiondraw.ui.Exercise
import de.creaflect.actiondraw.ui.ProvideAtelier
import de.creaflect.actiondraw.ui.SummaryScreen
import de.creaflect.actiondraw.ui.chooseExercise
import de.creaflect.actiondraw.ui.exercise
import de.creaflect.actiondraw.ui.handleCompareKey
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Compare (F10.4): the person's drawing brought in beside its picture and laid over it — lined up
 * by two points, mirrored, flickering; at the end of a Compare pose, on every summary, and from
 * any room that hands a picture on.
 */
class CompareTest {
    @get:Rule
    val rule = createComposeRule()

    private val root: File = Files.createTempDirectory("compare").toFile()
    private val pictures = File(root, "Hands").apply { mkdirs() }
    private val config = File(root, "config").apply { mkdirs() }

    @After
    fun cleanup() {
        root.deleteRecursively()
    }

    private fun png(file: File, w: Int = 40, h: Int = 30, rgb: Int = 0xE0E0E0): File {
        val image = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply { paint = java.awt.Color(rgb); fillRect(0, 0, w, h); dispose() }
        file.parentFile.mkdirs()
        ImageIO.write(image, "png", file)
        return file
    }

    private val photo by lazy { png(File(root, "photo of the paper.png"), rgb = 0x101010) }

    /** File dialogs that give [photo] when asked for a file. */
    private val dialogs = object : FileDialogs by FileDialogs.None {
        override fun chooseFile(start: File?, title: String, description: String, accepts: (File) -> Boolean): File? = photo.takeIf(accepts)
    }

    private fun state(left: () -> Unit = {}): PracticeState {
        png(File(pictures, "a.png"))
        png(File(pictures, "b.png"))
        return PracticeState(FileLib(config), dialogs = dialogs, leave = left).also { it.selectFolder(pictures) }
    }

    // ---- Lining up: the geometry ----

    @Test
    fun aDrawingNotLinedUpIsFittedWholeOverThePicture() {
        val fit = fitInside(200f, 100f, 50f, 50f)
        assertEquals(2f, fit.scale)
        assertEquals(50f to 0f, fit.dx to fit.dy, "centred")
        assertEquals(fit, placementOf(null, 200f, 100f, 50f, 50f))
    }

    @Test
    fun twoPointsOnTheDrawingFallOnTheTwoOnThePicture() {
        // The drawing half the size, turned a quarter, somewhere else.
        val lineUp = LineUp(0.2f to 0.2f, 0.8f to 0.2f, 0.5f to 0.1f, 0.5f to 0.4f)
        val placed = placementOf(lineUp, 100f, 100f, 50f, 100f)
        fun close(a: Pair<Float, Float>, b: Pair<Float, Float>) = abs(a.first - b.first) < 0.01f && abs(a.second - b.second) < 0.01f
        assertTrue(close(20f to 20f, placed.place(25f, 10f)), "A on A: ${placed.place(25f, 10f)}")
        assertTrue(close(80f to 20f, placed.place(25f, 40f)), "B on B: ${placed.place(25f, 40f)}")
        assertEquals(2f, placed.scale, 0.001f)
        assertEquals(-90f, placed.degrees, 0.01f)
        val one = LineUp(0.2f to 0.2f, 0.8f to 0.2f, 0.5f to 0.5f, 0.5f to 0.5f)
        assertEquals(fitInside(100f, 100f, 50f, 100f), placementOf(one, 100f, 100f, 50f, 100f), "its two points one: fitted, not blown up")
    }

    // ---- The comparison's own rules ----

    @Test
    fun aComparisonShowsTheNewestStepsItsStrengthAndIsLinedUpByFourClicks() {
        state() // the pictures
        val picture = File(pictures, "a.png")
        val attempts = FileLib(config).attempts
        attempts.add(picture, png(File(root, "older.png")))
        Thread.sleep(5)
        attempts.add(picture, photo)
        val view = CompareView(picture, attempts)
        assertEquals(2, view.all.size)
        assertTrue(view.chosen!!.drawing.name.startsWith("a "), "a copy beside the picture")
        assertEquals(view.all.last(), view.chosen, "the newest laid over")

        repeat(7) { view.stronger() }
        assertEquals(1f, view.strength, "never over fully")
        repeat(12) { view.weaker() }
        assertEquals(0f, view.strength, "nor under nothing")

        view.startLining()
        listOf(0.2f to 0.2f, 0.8f to 0.2f, 0.3f to 0.3f).forEach { (x, y) -> view.pick(x, y) }
        assertEquals(3, view.lining?.size, "three of four")
        view.pick(0.7f, 0.3f)
        assertNull(view.lining, "the fourth lines it up")
        val lined = assertNotNull(view.chosen?.linedUp)
        assertEquals(lined, CompareView(picture, attempts).chosen?.linedUp, "and it is kept")
        view.clearLineUp()
        assertNull(view.chosen?.linedUp)

        view.remove(view.chosen!!)
        assertEquals(1, view.all.size)
        assertEquals(view.all.single(), view.chosen, "the one before laid over now")
    }

    @Test
    fun theCompareKeysMirrorStrengthenFlickerAndGoBack() {
        val state = state()
        state.openCompare(File(pictures, "a.png"))
        val view = state.compareView!!
        handleCompareKey(androidx.compose.ui.input.key.Key.M, state)
        assertTrue(view.mirrored)
        handleCompareKey(androidx.compose.ui.input.key.Key.DirectionUp, state)
        assertEquals(0.6f, view.strength)
        handleCompareKey(androidx.compose.ui.input.key.Key.F, state)
        assertTrue(view.flickering)
        handleCompareKey(androidx.compose.ui.input.key.Key.S, state)
        assertFalse(view.drawingOnTop)
        handleCompareKey(androidx.compose.ui.input.key.Key.Escape, state)
        assertEquals(PracticePage.Menu, state.page, "back where it was opened")
        assertNull(state.compareView)
    }

    // ---- In the room ----

    @Test
    fun aComparePoseWaitsAtItsEndForTheDrawingAndTheSessionForTheComparison() {
        val state = state()
        state.chooseExercise(Exercise.COMPARE)
        assertEquals(SessionPlans.COMPARE, state.rampPlan)
        assertEquals(Exercise.COMPARE, state.exercise)
        state.rampPlan = SessionPlan("Compare · short", listOf(RampStep(5, 2, compare = true)))
        state.start()
        val picture = state.currentImage!!
        assertFalse(state.compareBeat)
        repeat(5) { state.tick() }
        assertTrue(state.compareBeat, "its time up: the beat for the drawing")
        repeat(10) { state.tick() }
        assertEquals(picture, state.currentImage, "it waits — never on to the next by itself")

        assertTrue(state.addDrawing(picture, seconds = 5))
        assertEquals(PracticePage.Compare, state.page, "the drawing laid over at once")
        assertTrue(state.isPaused, "the session waiting for it")
        assertEquals(1, state.drawingsOf(picture))
        assertEquals(5, FileLib(config).attempts.of(picture).single().seconds, "how long it took")
        state.closeCompare()
        assertEquals(PracticePage.Session, state.page, "back to the pose")
    }

    @Test
    fun theSummaryOffersEveryPictureDrawnToBringTheDrawingIn() {
        val state = state()
        state.start()
        val first = state.currentImage!!
        repeat(3) { state.tick() }
        state.next()
        state.stop()
        assertEquals(listOf(first.name to 3), state.drawnThisSession.take(1).map { (f, s) -> f.name to s }, "each with the time spent on it")

        rule.setContent { ProvideAtelier { SummaryScreen(state, state.pictures) } }
        rule.waitForIdle()
        rule.onNodeWithTag("summary-add-" + first.name, useUnmergedTree = true).performClick()
        rule.waitForIdle()
        assertEquals(PracticePage.Compare, state.page)
        assertEquals(first, state.compareView?.picture)
        assertEquals(3, FileLib(config).attempts.of(first).single().seconds)
    }

    @Test
    fun anotherRoomHandsAPictureToCompareAndBackGoesBackThere() {
        var left = 0
        val state = state { left++ }
        val picture = File(pictures, "b.png")
        assertEquals("Compare with my drawings", state.offer(Handed.Picture(picture)))
        assertNull(state.offer(Handed.Drawn("page") { ByteArray(0) }), "a page that is no file: nothing to compare it with")
        state.take(Handed.Picture(picture))
        assertEquals(PracticePage.Compare, state.page)
        state.closeCompare()
        assertEquals(1, left, "back to the room that handed it")
        assertEquals(PracticePage.Menu, state.page, "the room as it was")
    }

    // ---- On screen ----

    @Test
    fun theDrawingLiesOverThePictureAtItsStrengthAndIsLinedUpByClicks() {
        val state = state()
        val picture = png(File(pictures, "white.png"), rgb = 0xFFFFFF)
        FileLib(config).attempts.add(picture, photo) // nearly black
        state.openCompare(picture)
        rule.setContent { ProvideAtelier { CompareScreen(state, state.pictures) } }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(300)

        fun middle(): Float {
            val map = rule.onNodeWithTag("compare-overlay").captureToImage().toPixelMap()
            val p = map[map.width / 2, map.height / 2]
            return (p.red + p.green + p.blue) / 3f
        }
        val half = middle()
        assertTrue(half in 0.35f..0.65f, "the drawing at half over white: $half")
        rule.onNodeWithTag("compare-stronger").performClick()
        repeat(4) { rule.onNodeWithTag("compare-stronger").performClick() }
        rule.waitForIdle()
        assertTrue(middle() < 0.15f, "the drawing fully over: ${middle()}")
        rule.onNodeWithTag("compare-picture-on-top").performClick()
        rule.waitForIdle()
        assertTrue(middle() > 0.85f, "the picture fully over: ${middle()}")

        rule.onNodeWithTag("compare-line-up").performClick()
        rule.waitForIdle()
        val size = rule.onNodeWithTag("compare-overlay").fetchSemanticsNode().size
        listOf(0.4f to 0.4f, 0.6f to 0.4f, 0.4f to 0.6f, 0.6f to 0.6f).forEach { (x, y) ->
            rule.onNodeWithTag("compare-overlay").performTouchInput { click(androidx.compose.ui.geometry.Offset(size.width * x, size.height * y)) }
            rule.waitForIdle()
        }
        assertNotNull(state.compareView?.chosen?.linedUp, "four clicks: lined up")
        assertNotNull(FileLib(config).attempts.of(picture).single().linedUp, "and kept")
    }
}

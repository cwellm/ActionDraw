package de.creaflect.actiondraw

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.creaflect.actiondraw.practice.PracticeState
import de.creaflect.actiondraw.ui.Exercise
import de.creaflect.actiondraw.ui.PracticeScreen
import de.creaflect.actiondraw.ui.ProvideAtelier
import de.creaflect.actiondraw.ui.SessionScreen
import de.creaflect.actiondraw.ui.chooseExercise
import de.creaflect.actiondraw.ui.exercise
import de.creaflect.actiondraw.ui.handleSessionShortcut
import de.creaflect.actiondraw.ui.phaseNote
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
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Flicker (F10.2): the picture and its partner — the next picture, its mirror, its notan — trading
 * places at an interval, cut or faded; pairs of pictures seen together; the flicker set on the
 * timing panel and stepped faster or slower in a pose.
 */
class FlickerTest {
    @get:Rule
    val rule = createComposeRule()

    private val pictures: File = Files.createTempDirectory("flicker-pics").toFile()
    private val config: File = Files.createTempDirectory("flicker-cfg").toFile()

    @After
    fun cleanup() {
        pictures.deleteRecursively()
        config.deleteRecursively()
    }

    /** A pose of ten seconds, twice, flickering [how]. */
    private fun plan(how: Showing.Flicker) = SessionPlan("Flicker · test", listOf(RampStep(10, 2, listOf(PosePhase(10, how)))))

    private fun state(vararg names: String = arrayOf("a.png", "b.png", "c.png", "d.png")): PracticeState {
        names.forEachIndexed { i, name ->
            val image = BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB)
            image.createGraphics().apply {
                paint = java.awt.Color(40 + i * 60, 140, 120) // each picture its own: one in the other's place shows
                fillRect(0, 0, 40, 30)
                paint = java.awt.Color(20, 20, 20)
                fillRect(4, 4, 10, 22) // dark on the left: a mirror moves it
                dispose()
            }
            ImageIO.write(image, "png", File(pictures, name))
        }
        return PracticeState(FileLib(config)).also { it.selectFolder(pictures) }
    }

    // ---- In a pose ----

    @Test
    fun twoPicturesTradePlacesAndThePoolMovesOnByTwoBothSeen() {
        val state = state()
        state.rampPlan = plan(Showing.Flicker(Partner.NEXT))
        state.start()
        val (first, second) = state.pool
        assertEquals(first, state.shownImage, "the pose's own picture first")
        assertEquals(second, state.partnerImage, "it trades places with the next")
        state.swap()
        assertEquals(second, state.shownImage)
        state.swap()
        assertEquals(first, state.shownImage)

        repeat(10) { state.tick() } // the pose is up: on to the next
        assertEquals(2, state.index, "two pictures a pose")
        assertFalse(state.partnerShown, "the new pose starts on its own picture")
        val seen = FileLib(config).practice.seen(pictures)
        assertTrue(first.name in seen && second.name in seen, "both drawn: $seen")
        state.previous()
        assertEquals(0, state.index, "and back by two")
    }

    @Test
    fun aPictureTradesPlacesWithItsMirrorOrItsNotanAndTheSessionsOwnComeBack() {
        val state = state()
        state.rampPlan = plan(Showing.Flicker(Partner.MIRROR))
        state.lens.mirror = true // the session's own: mirrored already
        state.start()
        state.swap()
        assertFalse(state.lens.mirror, "its mirror: the other way round from the session's own")
        state.swap()
        assertTrue(state.lens.mirror)

        state.rampPlan = plan(Showing.Flicker(Partner.NOTAN))
        state.lens.mirror = false
        state.lens.viewMode = ViewMode.SEPIA
        state.start()
        state.swap()
        assertEquals(ViewMode.NOTAN, state.lens.viewMode)
        assertEquals(ViewMode.SEPIA, state.currentSetup().viewMode, "a board remembers the session's own, never the notan frame")
        state.next() // left with the notan up
        assertEquals(ViewMode.SEPIA, state.lens.viewMode, "a new pose: the session's own lens again")
    }

    @Test
    fun onePictureAloneTradesPlacesWithItsMirror() {
        val state = state("only.png")
        state.rampPlan = plan(Showing.Flicker(Partner.NEXT))
        state.start()
        assertEquals(Partner.MIRROR, state.flicker?.partner, "no next to trade with")
        state.swap()
        assertTrue(state.lens.mirror)
        assertEquals("Flicker with its mirror, every 1 s — ↑ faster · ↓ slower", phaseNote(state))
    }

    @Test
    fun aFlickerPosePastItsTimeStopsTradingPlaces() {
        val state = state()
        state.rampPlan = plan(Showing.Flicker(Partner.NEXT))
        state.autoAdvance = false
        state.start()
        state.swap()
        repeat(10) { state.tick() } // its time up; manual, so it stays
        assertNull(state.flicker, "past the pose's time: no flicker")
        assertFalse(state.partnerShown, "and its own picture up")
        assertEquals(state.pool.first(), state.shownImage)
    }

    @Test
    fun redoFlagsThePictureThatIsUp() {
        val state = state()
        state.rampPlan = plan(Showing.Flicker(Partner.NEXT))
        state.start()
        state.swap()
        state.toggleRedoCurrent()
        assertEquals(setOf(state.pool[1].name), FileLib(config).practice.redo(pictures), "the next picture, as it was up")
        assertTrue(state.isCurrentRedo)
    }

    @Test
    fun theArrowsStepTheFlickerFasterAndSlowerAndItIsKept() {
        val state = state()
        state.rampPlan = SessionPlans.FLICKER
        state.start()
        val noFullscreen: (Boolean) -> Unit = {}
        assertTrue(handleSessionShortcut(androidx.compose.ui.input.key.Key.DirectionUp, state, false, noFullscreen))
        assertEquals(750, state.flicker?.everyMs)
        assertEquals("Flicker · next · 0.75 s · cut", state.rampPlan?.name)
        assertEquals(state.rampPlan, PracticeState(FileLib(config)).rampPlan, "kept as last set")
        handleSessionShortcut(androidx.compose.ui.input.key.Key.DirectionDown, state, false, noFullscreen)
        assertEquals(SessionPlans.FLICKER, state.rampPlan, "back to the built-in")

        repeat(10) { state.flickerFaster() }
        assertEquals(Showing.Flicker.FASTEST_MS, state.flicker?.everyMs, "never faster than under three swaps a second")

        state.rampPlan = SessionPlans.CLASSIC_GESTURE
        state.start()
        assertFalse(state.flickerFaster(), "nothing flickers: the key is nobody's")

        state.rampPlan = SessionPlans.FLICKER_WARMUP
        state.start()
        repeat(4) { state.next() } // past the flickers, into the ordinary poses
        assertFalse(state.flickerFaster(), "an ordinary pose of a plan that flickers elsewhere: nobody's either")
        assertEquals(SessionPlans.FLICKER_WARMUP, state.rampPlan, "and the plan left as it was")
    }

    // ---- In the room ----

    @Test
    fun theCardIsAFlickerAndLeavesForTheOthers() {
        val state = state()
        state.chooseExercise(Exercise.FLICKER)
        assertEquals(SessionPlans.FLICKER, state.rampPlan)
        assertEquals(Exercise.FLICKER, state.exercise)
        state.chooseExercise(Exercise.ACTION)
        assertNull(SessionPlans.flickerOf(state.rampPlan), "action drawing leaves the flicker behind")
    }

    @Test
    fun theFlickerIsSetOnTheTimingPanelAndKept() {
        val state = state()
        rule.setContent { ProvideAtelier { PracticeScreen(state, onHome = {}) } }
        rule.waitForIdle()
        rule.onNodeWithTag("exercise-flicker").performClick()
        rule.waitForIdle()
        assertEquals(Exercise.FLICKER, state.exercise, "the card is no longer coming")
        // The timing panel scrolls; the flicker's settings may lie below what a test's window shows.
        rule.onNodeWithTag("flicker-partner-notan").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("flicker-every-500").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("flicker-fade").performScrollTo().performClick()
        rule.waitForIdle()
        val chosen = Showing.Flicker(Partner.NOTAN, 500, fade = true)
        assertEquals(chosen, SessionPlans.flickerOf(state.rampPlan))
        state.start()
        assertEquals(chosen, SessionPlans.flickerOf(PracticeState(FileLib(config)).rampPlan), "the next start: as it was set")
    }

    // ---- On screen ----

    private fun onScreen(how: Showing.Flicker): PracticeState {
        val state = state()
        state.rampPlan = plan(how)
        state.autoAdvance = false
        state.start()
        rule.mainClock.autoAdvance = false // a running pose ticks for ever
        rule.setContent { ProvideAtelier { SessionScreen(state, onToggleFullscreen = {}, isFullscreen = false) } }
        rule.mainClock.advanceTimeBy(300)
        return state
    }

    private fun brightness(): Float {
        val map = rule.onNodeWithTag("reference").captureToImage().toPixelMap()
        var sum = 0f
        for (y in 0 until map.height step 3) for (x in 0 until map.width step 3) map[x, y].let { sum += (it.red + it.green + it.blue) / 3f }
        return sum / (((map.height + 2) / 3) * ((map.width + 2) / 3))
    }

    @Test
    fun theFramesTradePlacesOnTheirOwnAndStayWhilePaused() {
        val state = onScreen(Showing.Flicker(Partner.NEXT, everyMs = 500))
        val before = state.swaps
        repeat(11) { rule.mainClock.advanceTimeBy(100) } // in steps: the swap's delay runs on the test clock
        assertTrue(state.swaps - before >= 2, "about two swaps in a second: ${state.swaps - before}")
        state.togglePause()
        rule.mainClock.advanceTimeBy(100)
        val paused = state.swaps
        repeat(15) { rule.mainClock.advanceTimeBy(100) }
        assertEquals(paused, state.swaps, "paused, the frame up stays")
    }

    @Test
    fun theNextPictureIsWhatIsShownInItsTurn() {
        val state = onScreen(Showing.Flicker(Partner.NEXT, everyMs = 5000))
        val own = brightness()
        state.swap()
        rule.mainClock.advanceTimeBy(300) // decoded beside it already: no wait
        assertTrue(abs(brightness() - own) > 0.03f, "the next picture in its place: $own, then ${brightness()}")
        rule.onNodeWithTag("reference").assertContentDescriptionEquals(state.pool[1].name)
    }

    @Test
    fun aCutShowsTheOtherFrameAtOnceAFadeGoesOverToIt() {
        val cut = onScreen(Showing.Flicker(Partner.NOTAN, everyMs = 5000, fade = false))
        val own = brightness()
        cut.swap()
        rule.mainClock.advanceTimeByFrame()
        val notan = brightness()
        assertNotEquals(own, notan, "the notan frame looks otherwise")
        rule.mainClock.advanceTimeBy(500)
        assertTrue(abs(brightness() - notan) < 0.02f, "a cut: there at once, and it stays")

        cut.swap() // back to the own frame
        rule.mainClock.advanceTimeBy(500)
        cut.rampPlan = plan(Showing.Flicker(Partner.NOTAN, everyMs = 5000, fade = true))
        rule.mainClock.advanceTimeBy(100)
        cut.swap()
        rule.mainClock.advanceTimeByFrame()
        val early = brightness()
        assertTrue(abs(early - own) < abs(notan - own) * 0.7f, "a fade: just after the swap, mostly the frame before ($own → $early, notan $notan)")
        rule.mainClock.advanceTimeBy(600)
        assertTrue(abs(brightness() - notan) < 0.02f, "and then the new frame alone")
    }
}

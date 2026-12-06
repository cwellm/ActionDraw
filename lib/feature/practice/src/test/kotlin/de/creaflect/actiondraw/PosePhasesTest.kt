package de.creaflect.actiondraw

import de.creaflect.actiondraw.practice.PracticeState
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Poses in phases: a pose's own clock says what it shows — the picture, nothing, or the picture
 * through a lens — and the session follows it, giving the person's own lens back after.
 */
class PosePhasesTest {
    private val dir: File = Files.createTempDirectory("phases-pics").toFile()
    private val config: File = Files.createTempDirectory("phases-cfg").toFile()

    @AfterTest
    fun cleanup() {
        dir.deleteRecursively()
        config.deleteRecursively()
    }

    /** Notan for 2 s, edge for 2 s, then the picture for 2 s — twice. */
    private val staged = SessionPlan(
        "Staged",
        listOf(
            RampStep(
                6, 2,
                listOf(PosePhase(2, Showing.Through(ViewMode.NOTAN)), PosePhase(2, Showing.Through(ViewMode.EDGE)), PosePhase(2, Showing.Picture)),
            ),
        ),
    )

    private fun session(plan: SessionPlan, ownLens: ViewMode = ViewMode.SEPIA): PracticeState {
        listOf("a.jpg", "b.jpg", "c.jpg").forEach { File(dir, it).createNewFile() }
        val state = PracticeState(FileLib(config))
        state.selectFolder(dir)
        state.rampPlan = plan
        state.lens.viewMode = ownLens
        state.start()
        return state
    }

    private fun PracticeState.runFor(seconds: Int) = repeat(seconds) { tick() }

    @Test
    fun aPhaseShowsThePictureThroughItsLensAndTheSessionsOwnComesBack() {
        val state = session(staged)
        assertEquals(ViewMode.NOTAN, state.lens.viewMode, "the first phase, from the first second")
        assertEquals(0, state.currentPhase?.index)
        state.runFor(2)
        assertEquals(ViewMode.EDGE, state.lens.viewMode)
        state.runFor(2)
        assertEquals(ViewMode.SEPIA, state.lens.viewMode, "the picture: through the session's own lens")
        assertEquals(ViewMode.SEPIA, state.currentSetup().viewMode, "and that is the lens a board remembers")

        state.runFor(2) // the pose is up, the next begins
        assertEquals(1, state.rampPose)
        assertEquals(ViewMode.NOTAN, state.lens.viewMode, "each pose runs its phases again")
        assertEquals(ViewMode.SEPIA, state.currentSetup().viewMode, "never a phase's lens")

        state.stop()
        assertEquals(ViewMode.SEPIA, state.lens.viewMode, "over: the session's own lens")
    }

    @Test
    fun aLensPickedWithinAPhaseStaysUntilTheNextPhase() {
        val state = session(staged)
        state.lens.viewMode = ViewMode.GRAYSCALE
        state.runFor(1)
        assertEquals(ViewMode.GRAYSCALE, state.lens.viewMode, "not overruled every second")
        state.runFor(1)
        assertEquals(ViewMode.EDGE, state.lens.viewMode, "the next phase brings its own")

        state.previous() // the same pose from the top, its first phase again
        state.lens.viewMode = ViewMode.GRAYSCALE
        state.next()
        assertEquals(ViewMode.NOTAN, state.lens.viewMode, "a new pose sets its phases afresh, though it is in its first phase too")
    }

    @Test
    fun theClockFromTheTopStartsThePhasesAgain() {
        val state = session(staged)
        state.runFor(3)
        assertEquals(ViewMode.EDGE, state.lens.viewMode)
        state.clockFromTheTop()
        assertEquals(ViewMode.NOTAN, state.lens.viewMode)
        state.runFor(3)
        assertEquals(ViewMode.EDGE, state.lens.viewMode)
        state.previous()
        assertEquals(ViewMode.NOTAN, state.lens.viewMode, "and so does a step back")
    }

    @Test
    fun theReferenceCanGoAwayAndComeBackWithinAPose() {
        val away = SessionPlan(
            "Away and back",
            listOf(RampStep(6, 1, listOf(PosePhase(2, Showing.Picture), PosePhase(2, Showing.Away), PosePhase(2, Showing.Picture)))),
        )
        val state = session(away, ownLens = ViewMode.NONE)
        assertFalse(state.referenceHidden)
        assertEquals(2, state.studyRemainingSeconds, "it says when it will go")
        state.runFor(2)
        assertTrue(state.referenceHidden)
        state.runFor(2)
        assertFalse(state.referenceHidden, "back before the pose is up")
        assertEquals(0, state.studyRemainingSeconds, "and not going again")
        assertFalse(state.comparing, "the pose still runs")
        state.runFor(2)
        assertTrue(state.comparing, "its time up: the comparison")
    }

    @Test
    fun aBoardsSessionClosedEarlyGivesTheLensBack() {
        listOf("w1.jpg", "w2.jpg").forEach { File(dir, it).createNewFile() }
        val state = PracticeState(FileLib(config))
        state.startBoardSession(dir, dir.listFiles()!!.toList(), SessionSetup(staged, 60, true, ViewMode.SQUINT, GridMode.OFF))
        assertEquals(ViewMode.NOTAN, state.lens.viewMode)
        state.abortBoardSession()
        assertEquals(ViewMode.SQUINT, state.lens.viewMode, "the window closed mid-phase: the board's own lens again")
    }
}

package de.creaflect.actiondraw

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.creaflect.actiondraw.practice.PracticeState
import de.creaflect.actiondraw.ui.Exercise
import de.creaflect.actiondraw.ui.PracticeScreen
import de.creaflect.actiondraw.ui.ProvideAtelier
import de.creaflect.actiondraw.ui.addStage
import de.creaflect.actiondraw.ui.changeSoon
import de.creaflect.actiondraw.ui.chooseExercise
import de.creaflect.actiondraw.ui.exercise
import de.creaflect.actiondraw.ui.phaseName
import de.creaflect.actiondraw.ui.relens
import de.creaflect.actiondraw.ui.removeStage
import de.creaflect.actiondraw.ui.reshare
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Staged studies (F10.3): one pose through its stages — notan for the masses, edge for the
 * contour, then the full picture — each a share of the pose, the stages chosen on the timing panel.
 */
class StagedStudyTest {
    @get:Rule
    val rule = createComposeRule()

    private val pictures: File = Files.createTempDirectory("staged-pics").toFile()
    private val config: File = Files.createTempDirectory("staged-cfg").toFile()

    @After
    fun cleanup() {
        pictures.deleteRecursively()
        config.deleteRecursively()
    }

    private val thirds = SessionPlans.STAGES

    private fun state(): PracticeState {
        listOf("a.jpg", "b.jpg").forEach { File(pictures, it).createNewFile() }
        return PracticeState(FileLib(config)).also { it.selectFolder(pictures) }
    }

    // ---- The stages changed: shares in tenths, every stage at least one ----

    @Test
    fun aShareGrowsAtItsNeighboursCostAndNeverBelowATenth() {
        assertEquals(listOf(44, 23, 33), reshare(thirds, 0, 10).map { it.percent }, "taken from the next")
        assertEquals(listOf(34, 43, 23), reshare(thirds, 2, -10).map { it.percent }, "the last gives to the one before")
        val thin = listOf(Stage(ViewMode.NOTAN, 80), Stage(ViewMode.EDGE, 10), Stage(ViewMode.NONE, 10))
        assertEquals(thin, reshare(thin, 0, 10), "the next would go under a tenth")
        assertEquals(thin, reshare(thin, 1, -10), "and so would this one")
        assertTrue((-3..3).all { by -> reshare(thirds, 1, by * 10).sumOf { it.percent } == 100 }, "always the whole pose")
    }

    @Test
    fun aStageIsAddedTakenOutAndGivenAnotherLens() {
        val four = addStage(thirds)
        assertEquals(listOf(34, 33, 13, 20), four.map { it.percent }, "split off the last")
        assertEquals(ViewMode.NONE, four.last().lens, "the new one shows the picture until a lens is chosen")
        assertEquals(thirds, removeStage(four, 3), "and taken out again, it gives the share straight back")
        assertEquals(four, addStage(four), "four at most")
        val thinLast = listOf(Stage(ViewMode.NOTAN, 90), Stage(ViewMode.NONE, 10))
        assertEquals(thinLast, addStage(thinLast), "too little to split")
        assertEquals(listOf(34, 66), removeStage(thirds, 1).map { it.percent }, "its share to the next")
        assertEquals(listOf(Stage(ViewMode.NOTAN, 34), Stage(ViewMode.EDGE, 66)), removeStage(thirds, 2), "the last's to the one before")
        assertEquals(removeStage(thirds, 1).let { removeStage(it, 0) }, removeStage(thirds, 1), "two at least")
        assertEquals(ViewMode.SQUINT, relens(thirds, 1, ViewMode.SQUINT)[1].lens)
        assertEquals("The picture", phaseName(Showing.Through(ViewMode.NONE)), "no lens is the picture itself")
    }

    // ---- In the room ----

    @Test
    fun theCardIsAStagedStudyAndKeepsAStagedPlanOfItsOwn() {
        val state = state()
        state.chooseExercise(Exercise.STAGED)
        assertEquals(SessionPlans.STAGED, state.rampPlan)
        assertEquals(Exercise.STAGED, state.exercise)
        val mine = SessionPlans.staged(reshare(thirds, 0, 10))
        state.rampPlan = mine
        state.chooseExercise(Exercise.STAGED)
        assertEquals(mine, state.rampPlan, "the card again: the stages as they were changed")
    }

    @Test
    fun aStagedPoseGoesThroughItsStagesAndGivesTheSessionsLensBack() {
        val state = state()
        state.rampPlan = SessionPlans.staged(listOf(Stage(ViewMode.NOTAN, 40), Stage(ViewMode.EDGE, 30), Stage(ViewMode.NONE, 30)), legs = listOf(10 to 2))
        state.lens.viewMode = ViewMode.SEPIA
        state.start()
        assertEquals(ViewMode.NOTAN, state.lens.viewMode, "the masses first")
        assertFalse(changeSoon(state), "four seconds to go: not yet")
        state.tick()
        assertTrue(changeSoon(state), "three seconds before the change, the note lights up")
        repeat(3) { state.tick() }
        assertEquals(ViewMode.EDGE, state.lens.viewMode, "then the contour")
        repeat(3) { state.tick() }
        assertEquals(ViewMode.NONE, state.lens.viewMode, "then the full picture — not the session's sepia")
        assertFalse(changeSoon(state), "the last stage changes to nothing")
        state.stop()
        assertEquals(ViewMode.SEPIA, state.lens.viewMode, "over: the session's own lens again")
    }

    @Test
    fun theStagesAreChosenOnTheTimingPanelAndKeptForNextTime() {
        val state = state()
        rule.setContent { ProvideAtelier { PracticeScreen(state, onHome = {}) } }
        rule.waitForIdle()
        rule.onNodeWithTag("exercise-staged").performClick()
        rule.waitForIdle()
        assertEquals(Exercise.STAGED, state.exercise, "the card is no longer coming")
        rule.onNodeWithTag("start-lens-notan").assertDoesNotExist() // a staged study's lenses are its stages'

        // The timing panel scrolls; its stages may lie below what a test's window shows.
        rule.onNodeWithTag("stage-more-0").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("stage-share-0").assertTextEquals("44 %")
        rule.onNodeWithTag("stage-lens-1").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("stage-lens-1-squint").performClick()
        rule.waitForIdle()
        val chosen = listOf(Stage(ViewMode.NOTAN, 44), Stage(ViewMode.SQUINT, 23), Stage(ViewMode.NONE, 33))
        assertEquals(chosen, SessionPlans.stagesOf(state.rampPlan))
        assertEquals(SessionPlans.STAGED_LEGS, SessionPlans.legsOf(state.rampPlan!!), "the poses as they were")

        rule.onNodeWithTag("stage-add").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("stage-remove-3").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(chosen.size, SessionPlans.stagesOf(state.rampPlan)!!.size, "a stage more, and out again")

        state.start()
        assertEquals(chosen, SessionPlans.stagesOf(PracticeState(FileLib(config)).rampPlan), "the next start: the stages as they were chosen")
    }
}

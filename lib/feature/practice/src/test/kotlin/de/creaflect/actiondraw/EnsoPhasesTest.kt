package de.creaflect.actiondraw

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import de.creaflect.actiondraw.practice.PracticeState
import de.creaflect.actiondraw.ui.Exercise
import de.creaflect.actiondraw.ui.ProvideAtelier
import de.creaflect.actiondraw.ui.SessionScreen
import de.creaflect.actiondraw.ui.chooseExercise
import de.creaflect.actiondraw.ui.ensoStretches
import de.creaflect.actiondraw.ui.exercise
import de.creaflect.actiondraw.ui.exerciseOf
import de.creaflect.actiondraw.ui.phaseBounds
import de.creaflect.actiondraw.ui.phaseName
import de.creaflect.actiondraw.ui.phaseNote
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A pose in phases, read off the ensō (the groundwork for staged studies and flicker): open where
 * its phases meet, the phase named under it, and the room telling a staged plan for what it is.
 */
class EnsoPhasesTest {
    @get:Rule
    val rule = createComposeRule()

    private val pictures: File = Files.createTempDirectory("enso-pics").toFile()
    private val config: File = Files.createTempDirectory("enso-cfg").toFile()

    @After
    fun cleanup() {
        pictures.deleteRecursively()
        config.deleteRecursively()
    }

    private val staged = SessionPlan(
        "Staged",
        listOf(
            RampStep(
                9, 2,
                listOf(PosePhase(3, Showing.Through(ViewMode.NOTAN)), PosePhase(3, Showing.Through(ViewMode.EDGE)), PosePhase(3, Showing.Picture)),
            ),
        ),
    )

    // ---- The ensō's geometry and words ----

    @Test
    fun theGapsAreWherePhasesMeet() {
        assertEquals(listOf(1f / 3, 2f / 3), phaseBounds(staged.steps.single().phases))
        assertEquals(listOf(20f / 60), phaseBounds(RampStep.memory(60, 1, study = 20).phases))
        assertEquals(emptyList(), phaseBounds(emptyList()), "a pose of one piece is one stroke")
    }

    @Test
    fun theStrokeStopsShortOfEachGapAndGoesOnAfterIt() {
        val all = ensoStretches(upTo = 1f, bounds = listOf(0.5f), gap = 0.1f)
        assertEquals(listOf(0f..0.45f, 0.55f..1f), all)
        assertEquals(listOf(0f..0.3f), ensoStretches(0.3f, listOf(0.5f), 0.1f), "drawn only as far as the pose has gone")
        assertEquals(listOf(0f..0.45f), ensoStretches(0.5f, listOf(0.5f), 0.1f), "inside the gap: nothing more yet")
        assertEquals(listOf(0f..0.45f, 0.55f..0.7f), ensoStretches(0.7f, listOf(0.5f), 0.1f))
        assertEquals(listOf(0f..1f), ensoStretches(1f, emptyList(), 0.1f))
    }

    @Test
    fun aPhaseIsNamedByWhatItShows() {
        assertEquals("Notan", phaseName(Showing.Through(ViewMode.NOTAN)))
        assertEquals("The picture", phaseName(Showing.Picture))
        assertEquals("From memory", phaseName(Showing.Away))
    }

    @Test
    fun aStagedPlanIsAStagedStudyAndLeavesForTheOthers() {
        assertEquals(Exercise.STAGED, exerciseOf(staged, ViewMode.NONE))
        assertEquals(Exercise.MEMORY, exerciseOf(SessionPlans.FROM_MEMORY, ViewMode.NOTAN), "memory first")
        val state = PracticeState(FileLib(config))
        state.rampPlan = staged
        state.chooseExercise(Exercise.ACTION)
        assertEquals(SessionPlans.CLASSIC_GESTURE, state.rampPlan, "action drawing leaves the stages behind")
        state.rampPlan = staged
        state.chooseExercise(Exercise.LENS)
        assertEquals(null, state.rampPlan, "and so does a lens study")
        assertEquals(Exercise.LENS, state.exercise)
    }

    // ---- On screen ----

    private fun pose(plan: SessionPlan): PracticeState {
        repeat(2) { i ->
            val image = BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB)
            image.createGraphics().apply { paint = java.awt.Color(235, 230 - i * 20, 220); fillRect(0, 0, 40, 30); dispose() }
            ImageIO.write(image, "png", File(pictures, "pose$i.png"))
        }
        val state = PracticeState(FileLib(config)).also { it.selectFolder(pictures) }
        state.rampPlan = plan
        state.start()
        rule.mainClock.autoAdvance = false // a running pose ticks for ever
        rule.setContent { ProvideAtelier { SessionScreen(state, onToggleFullscreen = {}, isFullscreen = false) } }
        rule.mainClock.advanceTimeBy(300)
        return state
    }

    @Test
    fun theEnsoIsOpenWhereThePhasesMeetAndClosedElsewhere() {
        pose(staged)
        // Inside the ensō's clickable, which merges what is in it: found in the unmerged tree.
        val ring = rule.onNodeWithTag("enso-ring", useUnmergedTree = true)
        val shot = ring.captureToImage().toPixelMap()
        val size = ring.fetchSemanticsNode().size
        // The ring as the ensō draws it: inset by the stroke's width from the edge of its box.
        val width = 9f * rule.density.density
        val r = size.width / 2f - width
        fun at(share: Float): Float {
            val a = Math.toRadians(-100.0 + 356.0 * share)
            val p = shot[(size.width / 2f + r * cos(a)).toInt(), (size.height / 2f + r * sin(a)).toInt()]
            return (p.red + p.green + p.blue) / 3f
        }
        // The track ahead of the brush is the same dark stroke all round, except in the gaps.
        val track = at(1f / 6)
        assertTrue(abs(at(0.5f) - track) < 0.05f, "the track is closed within a phase: ${at(0.5f)} vs $track")
        assertTrue(abs(at(1f / 3) - track) > 0.05f, "and open where notan meets edge: ${at(1f / 3)} vs $track")
        assertTrue(abs(at(2f / 3) - track) > 0.05f, "and where edge meets the picture: ${at(2f / 3)} vs $track")
    }

    @Test
    fun thePhaseIsNamedUnderTheEnsoWithTheOneToCome() {
        val state = pose(staged)
        assertEquals("Notan — Edge in 3s", phaseNote(state))
        rule.onNodeWithTag("enso").assertExistsWithText("Notan — Edge in 3s")
        repeat(7) { state.tick() }
        assertEquals("The picture — to the end", phaseNote(state))
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertExistsWithText(text: String) {
        val texts = fetchSemanticsNode().let { node ->
            fun all(n: androidx.compose.ui.semantics.SemanticsNode): List<String> =
                n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }.map { it.text } + n.children.flatMap(::all)
            all(node)
        }
        assertTrue(text in texts, "under the ensō: $texts")
    }
}

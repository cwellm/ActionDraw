package de.creaflect.actiondraw

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionPlanTest {
    @Test
    fun totalsAreSummedAcrossSteps() {
        val plan = SessionPlan("t", listOf(RampStep(30, 2), RampStep(60, 3)))
        assertEquals(5, plan.totalPoses)
        assertEquals(30 * 2 + 60 * 3, plan.totalSeconds)
    }

    @Test
    fun presetsAreWellFormed() {
        assertTrue(SessionPlans.ALL.isNotEmpty())
        assertTrue(SessionPlans.ALL.all { it.steps.isNotEmpty() && it.totalPoses > 0 })
    }

    // ---- Poses in phases ----

    @Test
    fun thePhasesFillThePoseExactly() {
        val picture = PosePhase(5, Showing.Picture)
        RampStep(10, 1, listOf(picture, PosePhase(5, Showing.Away)))
        assertFailsWith<IllegalArgumentException>("short of the pose") { RampStep(10, 1, listOf(picture, PosePhase(4, Showing.Away))) }
        assertFailsWith<IllegalArgumentException>("past it") { RampStep(10, 1, listOf(picture, PosePhase(6, Showing.Away))) }
        assertFailsWith<IllegalArgumentException>("a phase of no time") { PosePhase(0, Showing.Picture) }
    }

    @Test
    fun aPoseKnowsWhichPhaseItIsInAndHowLongItHasLeft() {
        val staged = RampStep(
            10, 1,
            listOf(PosePhase(3, Showing.Through(ViewMode.NOTAN)), PosePhase(3, Showing.Through(ViewMode.EDGE)), PosePhase(4, Showing.Picture)),
        )
        assertEquals(PhaseNow(0, staged.phases[0], 3), staged.phaseAt(0))
        assertEquals(1, staged.phaseAt(2)?.remainingSeconds)
        assertEquals(1, staged.phaseAt(3)?.index, "the second begins where the first ends")
        assertEquals(PhaseNow(2, staged.phases[2], 1), staged.phaseAt(9))
        assertNull(staged.phaseAt(10), "the time is up: past the phases")
        assertNull(RampStep(10, 1).phaseAt(0), "a pose of one piece has none")
    }

    @Test
    fun memoryDrawingIsTwoPhasesTheStudyAndTheRestAway() {
        val memory = RampStep.memory(60, 4, study = 20)
        assertEquals(listOf(PosePhase(20, Showing.Picture), PosePhase(40, Showing.Away)), memory.phases)
        assertEquals(20, memory.studySeconds)
        assertTrue(memory.fromMemory)
        val staged = RampStep(10, 1, listOf(PosePhase(5, Showing.Through(ViewMode.NOTAN)), PosePhase(5, Showing.Picture)))
        assertFalse(staged.fromMemory, "a lens hides nothing")
        assertNull(staged.studySeconds)
    }
}

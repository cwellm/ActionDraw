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

    // ---- Kept by what a plan is, not only its name ----

    /** A staged study of its own: notan, edge, then the picture, its shares adjusted. */
    private val mine = SessionPlan(
        "Staged · mine",
        listOf(
            RampStep(300, 2, listOf(PosePhase(120, Showing.Through(ViewMode.NOTAN)), PosePhase(80, Showing.Through(ViewMode.EDGE)), PosePhase(100, Showing.Picture))),
            RampStep(60, 1),
        ),
    )

    @Test
    fun aPlanIsKeptAsTextAndReadBackAsItWas() {
        (SessionPlans.ALL + mine).forEach { plan -> assertEquals(plan, PlanText.parse(PlanText.of(plan)), plan.name) }
        assertEquals("60x4=20 picture,40 away;120x3=40 picture,80 away;240x2=80 picture,160 away|From memory", PlanText.of(SessionPlans.FROM_MEMORY))
    }

    @Test
    fun textThatSaysNoPlanIsNone() {
        listOf(
            "",
            "garbage",
            "60x4",
            "|no legs",
            "60x4=10 picture|phases short of the pose",
            "60x4=60 BLURRED|a lens there is not",
            "60y4|no times sign",
        ).forEach { assertNull(PlanText.parse(it), it) }
    }

    @Test
    fun aBuiltInIsFoundByItsNameAndAPlanOfItsOwnByItsText() {
        val olderMemory = SessionPlan("From memory", listOf(RampStep.memory(30, 2, study = 10)))
        assertEquals(SessionPlans.FROM_MEMORY, SessionPlans.resolve("From memory", PlanText.of(olderMemory)), "a built-in as this version has it")
        assertEquals(SessionPlans.FROM_MEMORY, SessionPlans.resolve(null, PlanText.of(olderMemory)), "named in the text alone, too")
        assertEquals(SessionPlans.CLASSIC_GESTURE, SessionPlans.resolve("Classic gesture", null), "kept before there was text")
        assertEquals(mine, SessionPlans.resolve(mine.name, PlanText.of(mine)), "its own, by what it says")
        assertNull(SessionPlans.resolve("Gone", null), "a name of no plan, and nothing more")
        assertNull(SessionPlans.resolve(null, null))
    }

    @Test
    fun aPlanKnowsWhenItsPosesGoThroughLensesOfTheirOwn() {
        assertTrue(mine.hasLensPhases)
        assertFalse(SessionPlans.FROM_MEMORY.hasLensPhases, "hiding the picture is not a lens")
        assertFalse(SessionPlans.CLASSIC_GESTURE.hasLensPhases)
    }
}

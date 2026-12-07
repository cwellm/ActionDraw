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

    // ---- Staged studies (F10.3) ----

    @Test
    fun theStagedStudyRunsNotanEdgeAndThePictureThroughEveryPose() {
        assertTrue(SessionPlans.STAGED in SessionPlans.ALL, "offered, and a board can name it")
        assertEquals(SessionPlans.STAGED_NAME, SessionPlans.STAGED.name)
        SessionPlans.STAGED.steps.forEach { step ->
            assertEquals(listOf(ViewMode.NOTAN, ViewMode.EDGE, ViewMode.NONE), step.phases.map { (it.showing as Showing.Through).lens })
        }
        assertEquals(listOf(61, 59, 60), SessionPlans.STAGED.steps.first().phases.map { it.seconds }, "a third each of three minutes, the last taking the rest")
        assertEquals(SessionPlans.STAGES, SessionPlans.stagesOf(SessionPlans.STAGED))
    }

    @Test
    fun aStagedStudyOfItsOwnIsNamedByItsStagesAndKeptAsItIs() {
        val stages = listOf(Stage(ViewMode.NOTAN, 40), Stage(ViewMode.EDGE, 30), Stage(ViewMode.NONE, 30))
        val mine = SessionPlans.staged(stages, legs = listOf(300 to 2))
        assertEquals("Staged studies · notan 40 · edge 30 · picture 30", mine.name)
        assertEquals(listOf(120, 90, 90), mine.steps.single().phases.map { it.seconds })
        assertEquals(stages, SessionPlans.stagesOf(mine))
        assertEquals(listOf(300 to 2), SessionPlans.legsOf(mine))
        assertEquals(mine, SessionPlans.resolve(mine.name, PlanText.of(mine)), "kept by its text")
        assertNull(SessionPlans.stagesOf(SessionPlans.FROM_MEMORY), "memory drawing has phases, not stages")
        assertNull(SessionPlans.stagesOf(SessionPlans.CLASSIC_GESTURE))
    }

    @Test
    fun theStagesShareAWholePose() {
        assertFailsWith<IllegalArgumentException>("short of the pose") { SessionPlans.staged(listOf(Stage(ViewMode.NOTAN, 50), Stage(ViewMode.EDGE, 40))) }
        assertFailsWith<IllegalArgumentException>("one stage is no stages") { SessionPlans.staged(listOf(Stage(ViewMode.NOTAN, 100))) }
        assertFailsWith<IllegalArgumentException>("a stage of nothing") { SessionPlans.staged(listOf(Stage(ViewMode.NOTAN, 100), Stage(ViewMode.EDGE, 0))) }
    }

    // ---- Flicker (F10.2) ----

    @Test
    fun theFlickerPlansFlickerAndOneMixesWithOrdinaryPoses() {
        assertTrue(SessionPlans.FLICKER in SessionPlans.ALL && SessionPlans.FLICKER_WARMUP in SessionPlans.ALL)
        assertEquals(SessionPlans.FLICKER_DEFAULT, SessionPlans.flickerOf(SessionPlans.FLICKER))
        assertEquals(Showing.Flicker(Partner.NEXT, 1000, fade = false), SessionPlans.FLICKER_DEFAULT, "the next picture, every second, cut")
        assertTrue(SessionPlans.FLICKER_WARMUP.hasFlicker)
        assertEquals(emptyList(), SessionPlans.FLICKER_WARMUP.steps.last().phases, "then ordinary poses: flicker among poses")
        assertNull(SessionPlans.flickerOf(SessionPlans.CLASSIC_GESTURE))
        assertFalse(SessionPlans.FLICKER.hasLensPhases, "a flicker is no staged study")
        assertNull(SessionPlans.stagesOf(SessionPlans.FLICKER))
    }

    @Test
    fun aFlickerSwapsNoFasterThanUnderThreeTimesASecond() {
        assertFailsWith<IllegalArgumentException> { Showing.Flicker(Partner.NEXT, everyMs = 349) }
        assertFailsWith<IllegalArgumentException> { Showing.Flicker(Partner.NEXT, everyMs = 5001) }
        assertTrue(Showing.Flicker.STEPS_MS.all { it in Showing.Flicker.FASTEST_MS..Showing.Flicker.SLOWEST_MS })
        assertEquals(listOf("0.35 s", "0.5 s", "1 s", "1.5 s", "5 s"), listOf(350, 500, 1000, 1500, 5000).map(SessionPlans::seconds))
    }

    @Test
    fun aFlickerChangedIsAPlanOfItsOwnAndBackToTheBuiltInAgain() {
        val mirror = Showing.Flicker(Partner.MIRROR, 500, fade = true)
        val changed = SessionPlans.withFlicker(SessionPlans.FLICKER_WARMUP, mirror)
        assertEquals("Flicker warm-up · mirror · 0.5 s · fade", changed.name)
        assertEquals(mirror, SessionPlans.flickerOf(changed))
        assertEquals(SessionPlans.FLICKER_WARMUP.steps.last(), changed.steps.last(), "the ordinary poses as they were")
        assertEquals(changed, PlanText.parse(PlanText.of(changed)), "kept by its text")
        assertEquals(SessionPlans.FLICKER_WARMUP, SessionPlans.withFlicker(changed, SessionPlans.FLICKER_DEFAULT), "as it comes: the built-in again")
        listOf("120x4=120 flicker/NEXT/100/cut|too fast", "120x4=120 flicker/NEXT/1000/blink|neither", "120x4=120 flicker/SIDEWAYS/1000/cut|no partner")
            .forEach { assertNull(PlanText.parse(it), it) }
    }

    // ---- Compare (F10.4) ----

    @Test
    fun theComparePlanEndsEveryPoseWithTheDrawing() {
        assertTrue(SessionPlans.COMPARE in SessionPlans.ALL)
        assertTrue(SessionPlans.COMPARE.hasCompare && SessionPlans.COMPARE.steps.all { it.compare })
        assertFalse(SessionPlans.CLASSIC_GESTURE.hasCompare)
        assertEquals("300x3+compare;600x1+compare|Compare", PlanText.of(SessionPlans.COMPARE))
        val mixed = SessionPlan("Mine", listOf(RampStep.memory(60, 2, study = 20).copy(compare = true), RampStep(30, 4)))
        assertEquals(mixed, PlanText.parse(PlanText.of(mixed)), "with phases too")
        assertNull(PlanText.parse("60x2+blink|a mark nobody knows"))
    }
}

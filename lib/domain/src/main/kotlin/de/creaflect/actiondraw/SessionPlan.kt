package de.creaflect.actiondraw

/** What a pose shows during one phase of it. */
sealed interface Showing {
    /** The picture, through whatever lens the session has. */
    data object Picture : Showing

    /** Nothing: the reference is away, and what is drawn now comes from memory. */
    data object Away : Showing

    /** The picture through [lens] while the phase lasts — a staged study's masses, its contour. */
    data class Through(val lens: ViewMode) : Showing
}

/** One phase of a pose: [seconds] long, showing [showing]. */
data class PosePhase(val seconds: Int, val showing: Showing) {
    init {
        require(seconds > 0) { "a phase lasts a while: $seconds s" }
    }
}

/** The phase a pose is in: its place among the step's phases, and the seconds it has left. */
data class PhaseNow(val index: Int, val phase: PosePhase, val remainingSeconds: Int)

/**
 * One leg of a gesture ramp: show [count] images, [seconds] each.
 *
 * [phases] split each pose into what it shows when — the picture, nothing, the picture through a
 * lens — filling the pose exactly. None, the default, is a pose that shows the picture throughout.
 * Memory drawing is two of them ([memory]): the picture to study, then nothing to draw from
 * memory; when the time is up the picture comes back to compare, after the phases.
 */
data class RampStep(val seconds: Int, val count: Int, val phases: List<PosePhase> = emptyList()) {
    init {
        require(phases.isEmpty() || phases.sumOf { it.seconds } == seconds) {
            "the phases fill the pose: ${phases.sumOf { it.seconds }} of $seconds s"
        }
    }

    /** True when this leg hides the reference part-way through. */
    val fromMemory: Boolean get() = phases.any { it.showing == Showing.Away }

    /** How long the picture is there to study before it first goes away; null when it never does. */
    val studySeconds: Int? get() = if (fromMemory) phases.takeWhile { it.showing != Showing.Away }.sumOf { it.seconds } else null

    /** The phase [elapsed] seconds into a pose; null for a pose of one piece, or once its time is up. */
    fun phaseAt(elapsed: Int): PhaseNow? {
        var start = 0
        phases.forEachIndexed { i, phase ->
            if (elapsed < start + phase.seconds) return PhaseNow(i, phase, start + phase.seconds - elapsed)
            start += phase.seconds
        }
        return null
    }

    companion object {
        /** Memory drawing: the picture for [study] seconds, then nothing for the rest of the pose. */
        fun memory(seconds: Int, count: Int, study: Int): RampStep =
            RampStep(seconds, count, listOf(PosePhase(study, Showing.Picture), PosePhase(seconds - study, Showing.Away)))
    }
}

/** A finite gesture-drawing sequence that ramps from short poses to longer ones. */
data class SessionPlan(val name: String, val steps: List<RampStep>) {
    val totalPoses: Int get() = steps.sumOf { it.count }
    val totalSeconds: Int get() = steps.sumOf { it.seconds * it.count }

    /** True when any leg draws from memory — the menu says so before you start. */
    val hasMemorySteps: Boolean get() = steps.any { it.fromMemory }
}

/** Built-in ramp presets, from a quick warm-up to long studies. */
object SessionPlans {
    val QUICK_WARMUP = SessionPlan(
        "Quick warm-up",
        listOf(RampStep(30, 8), RampStep(60, 4), RampStep(120, 2)),
    )
    val CLASSIC_GESTURE = SessionPlan(
        "Classic gesture",
        listOf(RampStep(60, 10), RampStep(120, 5), RampStep(300, 2), RampStep(600, 1)),
    )
    val LONG_STUDIES = SessionPlan(
        "Long studies",
        listOf(RampStep(300, 3), RampStep(600, 2), RampStep(1200, 1)),
    )

    /**
     * Study, then draw without it. A third of each pose to look, two thirds to work from memory —
     * the exercise that matters when the thing you are drawing does not exist to be photographed.
     */
    val FROM_MEMORY = SessionPlan(
        "From memory",
        listOf(
            RampStep.memory(60, 4, study = 20),
            RampStep.memory(120, 3, study = 40),
            RampStep.memory(240, 2, study = 80),
        ),
    )
    val ALL: List<SessionPlan> = listOf(QUICK_WARMUP, CLASSIC_GESTURE, LONG_STUDIES, FROM_MEMORY)
}

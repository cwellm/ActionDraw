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

    /** True when any pose shows the picture through a lens of its own for a while: a staged study. */
    val hasLensPhases: Boolean get() = steps.any { step -> step.phases.any { it.showing is Showing.Through } }
}

/**
 * One stage of a staged study: the picture through [lens] for [percent] of each pose — `NONE`,
 * the picture itself, whatever lens the session started with.
 */
data class Stage(val lens: ViewMode, val percent: Int)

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

    const val STAGED_NAME = "Staged studies"

    /** The stages a staged study starts with: notan for the masses, edge for the contour, then the picture — a third each. */
    val STAGES: List<Stage> = listOf(Stage(ViewMode.NOTAN, 34), Stage(ViewMode.EDGE, 33), Stage(ViewMode.NONE, 33))

    /** The poses a staged study runs, seconds × how many: three of three minutes, then two of six. */
    val STAGED_LEGS: List<Pair<Int, Int>> = listOf(180 to 3, 360 to 2)

    /** One pose in stages (F10.3): notan for the masses, edge for the contour, then the full picture. */
    val STAGED: SessionPlan = staged(STAGES)

    val ALL: List<SessionPlan> = listOf(QUICK_WARMUP, CLASSIC_GESTURE, LONG_STUDIES, FROM_MEMORY, STAGED)

    /**
     * A staged study: each pose of [legs] (seconds × how many) through [stages], each a share of it
     * — the last taking what the others leave, so the stages fill every pose. The stages as they
     * come and the poses as they come are [STAGED] itself; any other is a plan of its own, named
     * by its stages, and kept by its text.
     */
    fun staged(stages: List<Stage>, legs: List<Pair<Int, Int>> = STAGED_LEGS): SessionPlan {
        require(stages.size >= 2 && stages.all { it.percent > 0 } && stages.sumOf { it.percent } == 100) { "stages share a whole pose: $stages" }
        val steps = legs.map { (seconds, count) ->
            val cuts = stages.dropLast(1).map { seconds * it.percent / 100 }
            RampStep(seconds, count, stages.mapIndexed { i, stage -> PosePhase(cuts.getOrNull(i) ?: (seconds - cuts.sum()), Showing.Through(stage.lens)) })
        }
        val own = stages != STAGES || legs != STAGED_LEGS
        return SessionPlan(if (own) STAGED_NAME + " · " + stages.joinToString(" · ") { "${stageWord(it.lens)} ${it.percent}" } else STAGED_NAME, steps)
    }

    /** The stages [plan] runs, read off its first leg; null when it is no staged study. */
    fun stagesOf(plan: SessionPlan?): List<Stage>? {
        val step = plan?.steps?.firstOrNull() ?: return null
        if (step.phases.size < 2 || step.phases.any { it.showing !is Showing.Through }) return null
        val shares = step.phases.dropLast(1).map { Math.round(it.seconds * 100f / step.seconds) }
        return step.phases.mapIndexed { i, phase -> Stage((phase.showing as Showing.Through).lens, shares.getOrNull(i) ?: (100 - shares.sum())) }
    }

    /** The poses [plan] runs, seconds × how many: what a staged study keeps when its stages change. */
    fun legsOf(plan: SessionPlan): List<Pair<Int, Int>> = plan.steps.map { it.seconds to it.count }

    private fun stageWord(lens: ViewMode): String = if (lens == ViewMode.NONE) "picture" else lens.name.lowercase()

    /**
     * The plan kept as [name] and [text] ([PlanText]): a built-in by its name — so it is always the
     * plan as this version of the app has it — and a plan of its own, a staged study's adjusted
     * shares, by what its text says. Null when neither names a plan.
     */
    fun resolve(name: String?, text: String?): SessionPlan? {
        val parsed = text?.let(PlanText::parse)
        return ALL.firstOrNull { it.name == (name ?: parsed?.name) } ?: parsed
    }
}

/**
 * A plan as one line of text, so a plan of its own is kept as it is, not only by its name — in the
 * settings and in a board's recipe. Its legs, then its name:
 * `60x4=20 picture,40 away;120x3=40 picture,80 away|From memory` — a leg is seconds × poses, its
 * phases after `=`, each seconds and what it shows: `picture`, `away`, or a lens (`NOTAN`).
 */
object PlanText {
    fun of(plan: SessionPlan): String = plan.steps.joinToString(";") { step ->
        "${step.seconds}x${step.count}" + if (step.phases.isEmpty()) "" else "=" + step.phases.joinToString(",") { "${it.seconds} ${word(it.showing)}" }
    } + "|" + plan.name

    /** The plan [text] says, or null when it says none — written by hand, by another version, cut short. */
    fun parse(text: String): SessionPlan? = runCatching {
        val bar = text.indexOf('|')
        if (bar <= 0) return null
        val steps = text.substring(0, bar).split(';').map { leg ->
            val (pose, phases) = leg.split('=', limit = 2).let { it[0] to it.getOrNull(1) }
            val (seconds, count) = pose.split('x').map(String::toInt).let { it[0] to it[1] }
            RampStep(seconds, count, phases?.split(',')?.map { phase -> phase.trim().split(' ').let { PosePhase(it[0].toInt(), showing(it[1])) } }.orEmpty())
        }
        SessionPlan(text.substring(bar + 1), steps)
    }.getOrNull()

    private fun word(showing: Showing): String = when (showing) {
        Showing.Picture -> "picture"
        Showing.Away -> "away"
        is Showing.Through -> showing.lens.name
    }

    private fun showing(word: String): Showing = when (word) {
        "picture" -> Showing.Picture
        "away" -> Showing.Away
        else -> Showing.Through(ViewMode.valueOf(word))
    }
}

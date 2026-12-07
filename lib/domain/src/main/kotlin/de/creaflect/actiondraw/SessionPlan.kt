package de.creaflect.actiondraw

/** What a pose shows during one phase of it. */
sealed interface Showing {
    /** The picture, through whatever lens the session has. */
    data object Picture : Showing

    /** Nothing: the reference is away, and what is drawn now comes from memory. */
    data object Away : Showing

    /** The picture through [lens] while the phase lasts — a staged study's masses, its contour. */
    data class Through(val lens: ViewMode) : Showing

    /**
     * The picture and its [partner] trading places every [everyMs] (F10.2): the next picture, or
     * the picture's own mirror or notan — cut from one to the other, or [fade]d. What stays is
     * what to draw.
     */
    data class Flicker(val partner: Partner, val everyMs: Int = DEFAULT_MS, val fade: Boolean = false) : Showing {
        init {
            require(everyMs in FASTEST_MS..SLOWEST_MS) { "a flicker swaps no faster than $FASTEST_MS ms, no slower than $SLOWEST_MS: $everyMs" }
        }

        companion object {
            /** Not faster: under three swaps a second, so a flicker never flashes. */
            const val FASTEST_MS = 350
            const val SLOWEST_MS = 5000
            const val DEFAULT_MS = 1000

            /** The swaps the panel offers, and that the arrow keys step through in a pose. */
            val STEPS_MS = listOf(350, 500, 750, 1000, 1500, 2000, 3000, 5000)
        }
    }
}

/** What a flicker's picture trades places with. */
enum class Partner {
    /** The next picture of the pool: two pictures, a pose. */
    NEXT,

    /** The picture mirrored: where it leans, and where you do. */
    MIRROR,

    /** The picture in notan: the masses against the detail. */
    NOTAN,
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
 *
 * [compare] ends every pose with the person's drawing (F10.4): when the time is up the pose waits
 * for it to be brought in and laid over the picture.
 */
data class RampStep(val seconds: Int, val count: Int, val phases: List<PosePhase> = emptyList(), val compare: Boolean = false) {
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

    /** True when any pose flickers: two frames trading places. */
    val hasFlicker: Boolean get() = steps.any { step -> step.phases.any { it.showing is Showing.Flicker } }

    /** True when any pose ends with the person's drawing laid over the picture. */
    val hasCompare: Boolean get() = steps.any { it.compare }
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

    const val FLICKER_NAME = "Flicker"

    /** How a flicker starts: the next picture, every second, cut. */
    val FLICKER_DEFAULT = Showing.Flicker(Partner.NEXT)

    /** Two pictures trading places every second (F10.2): four poses of two minutes, two of four. Draw what stays. */
    val FLICKER: SessionPlan = SessionPlan(FLICKER_NAME, listOf(flickerLeg(120, 4, FLICKER_DEFAULT), flickerLeg(240, 2, FLICKER_DEFAULT)))

    /** A flicker warm-up: four minute-long flickers, then three ordinary poses of two minutes — flicker among poses. */
    val FLICKER_WARMUP: SessionPlan = SessionPlan("Flicker warm-up", listOf(flickerLeg(60, 4, FLICKER_DEFAULT), RampStep(120, 3)))

    /**
     * Your drawing over the picture (F10.4): three poses of five minutes and one of ten, each
     * ending with the drawing brought in and laid over its picture — how proportion errors are
     * found.
     */
    val COMPARE: SessionPlan = SessionPlan("Compare", listOf(RampStep(300, 3, compare = true), RampStep(600, 1, compare = true)))

    val ALL: List<SessionPlan> = listOf(QUICK_WARMUP, CLASSIC_GESTURE, LONG_STUDIES, FROM_MEMORY, STAGED, FLICKER, FLICKER_WARMUP, COMPARE)

    private fun flickerLeg(seconds: Int, count: Int, how: Showing.Flicker) = RampStep(seconds, count, listOf(PosePhase(seconds, how)))

    /** How [plan] flickers, read off its first flickering phase; null when it does not. */
    fun flickerOf(plan: SessionPlan?): Showing.Flicker? =
        plan?.steps?.firstNotNullOfOrNull { step -> step.phases.firstNotNullOfOrNull { it.showing as? Showing.Flicker } }

    /**
     * [plan] with every flicker in it flickering [how], its other poses as they are: a built-in as
     * this version has it where that is what comes out, else a plan of its own, named by how it
     * flickers.
     */
    fun withFlicker(plan: SessionPlan, how: Showing.Flicker): SessionPlan {
        val steps = plan.steps.map { step -> step.copy(phases = step.phases.map { if (it.showing is Showing.Flicker) it.copy(showing = how) else it }) }
        val base = plan.name.substringBefore(" · ")
        ALL.firstOrNull { it.name == base && it.steps == steps }?.let { return it }
        return SessionPlan("$base · ${flickerWords(how)}", steps)
    }

    /** How a flicker goes, in words: "mirror · 0.5 s · fade". */
    fun flickerWords(how: Showing.Flicker): String =
        listOf(how.partner.name.lowercase(), seconds(how.everyMs), if (how.fade) "fade" else "cut").joinToString(" · ")

    /** [ms] as seconds the way the panel says them: "0.35 s", "1 s", "1.5 s". */
    fun seconds(ms: Int): String = (if (ms % 1000 == 0) "${ms / 1000}" else (ms / 1000f).toString().trimEnd('0')) + " s"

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
        "${step.seconds}x${step.count}" + (if (step.compare) "+compare" else "") +
            if (step.phases.isEmpty()) "" else "=" + step.phases.joinToString(",") { "${it.seconds} ${word(it.showing)}" }
    } + "|" + plan.name

    /** The plan [text] says, or null when it says none — written by hand, by another version, cut short. */
    fun parse(text: String): SessionPlan? = runCatching {
        val bar = text.indexOf('|')
        if (bar <= 0) return null
        val steps = text.substring(0, bar).split(';').map { leg ->
            val (pose, phases) = leg.split('=', limit = 2).let { it[0] to it.getOrNull(1) }
            val marks = pose.split('+')
            require(marks.drop(1).all { it == "compare" }) { "a leg marked as nothing known: $pose" }
            val (seconds, count) = marks[0].split('x').map(String::toInt).let { it[0] to it[1] }
            RampStep(
                seconds,
                count,
                phases?.split(',')?.map { phase -> phase.trim().split(' ').let { PosePhase(it[0].toInt(), showing(it[1])) } }.orEmpty(),
                compare = "compare" in marks,
            )
        }
        SessionPlan(text.substring(bar + 1), steps)
    }.getOrNull()

    private fun word(showing: Showing): String = when (showing) {
        Showing.Picture -> "picture"
        Showing.Away -> "away"
        is Showing.Through -> showing.lens.name
        is Showing.Flicker -> "flicker/${showing.partner.name}/${showing.everyMs}/${if (showing.fade) "fade" else "cut"}"
    }

    private fun showing(word: String): Showing = when {
        word == "picture" -> Showing.Picture
        word == "away" -> Showing.Away
        word.startsWith("flicker/") -> word.split('/').let { (_, partner, every, cut) ->
            require(cut == "fade" || cut == "cut") { "cut or fade: $cut" }
            Showing.Flicker(Partner.valueOf(partner), every.toInt(), fade = cut == "fade")
        }
        else -> Showing.Through(ViewMode.valueOf(word))
    }
}

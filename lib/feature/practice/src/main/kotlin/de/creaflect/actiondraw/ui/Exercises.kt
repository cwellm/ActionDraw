package de.creaflect.actiondraw.ui

import de.creaflect.actiondraw.Partner
import de.creaflect.actiondraw.PosePhase
import de.creaflect.actiondraw.SessionPlan
import de.creaflect.actiondraw.SessionPlans
import de.creaflect.actiondraw.Showing
import de.creaflect.actiondraw.Stage
import de.creaflect.actiondraw.ViewMode
import de.creaflect.actiondraw.practice.PracticeState
import kotlin.math.ln

/**
 * The Practice room's exercises (CONCEPT.md, *The rooms*). Three exist: the ones M9 adds are on
 * the table already, lettered *coming*, like the palette's dry wells.
 */
enum class Exercise(val title: String, val line: String, val verb: String, val available: Boolean) {
    ACTION("Action drawing", "Fast gestures against the clock. The line of action first; the rest follows it.", "line of action first", true),
    LENS("Lens studies", "Draw through a lens: notan for the masses, edge for the contour, upside down for shapes.", "see it differently", true),
    MEMORY("From memory", "Study the picture, then it hides. It comes back at the end, so you can compare.", "look, then draw", true),
    FLICKER("Flicker", "Two pictures trade places every second. Draw what they share.", "draw what stays", true),
    STAGED("Staged", "One pose in three stages: notan for the masses, edge for the contour, then the full picture.", "masses, contour, picture", true),
    COMPARE("Compare", "Bring your drawing back in and lay it over the reference.", "lay it over", true),
}

/**
 * Which exercise the settings amount to — the exercise is not stored, it is what the session
 * will be: a plan that hides the picture is memory work, one whose poses go through lenses of
 * their own is a staged study, a lens to start with is a lens study, anything else is action
 * drawing.
 */
fun exerciseOf(plan: SessionPlan?, viewMode: ViewMode): Exercise = when {
    plan?.hasMemorySteps == true -> Exercise.MEMORY
    plan?.hasFlicker == true -> Exercise.FLICKER
    plan?.hasCompare == true -> Exercise.COMPARE
    plan?.hasLensPhases == true -> Exercise.STAGED
    viewMode != ViewMode.NONE -> Exercise.LENS
    else -> Exercise.ACTION
}

val PracticeState.exercise: Exercise get() = exerciseOf(rampPlan, lens.viewMode)

/** Choosing an exercise sets what makes the session that exercise, and leaves the rest alone. */
fun PracticeState.chooseExercise(exercise: Exercise) {
    if (!exercise.available) return
    when (exercise) {
        Exercise.ACTION -> {
            lens.viewMode = ViewMode.NONE
            if (rampPlan.isPhased()) rampPlan = SessionPlans.CLASSIC_GESTURE
        }
        Exercise.LENS -> {
            if (lens.viewMode == ViewMode.NONE) lens.viewMode = ViewMode.NOTAN
            if (rampPlan.isPhased()) rampPlan = null
        }
        Exercise.MEMORY -> rampPlan = SessionPlans.FROM_MEMORY
        // A staged plan of the person's own stays as it is; anything else becomes the stages as they come.
        Exercise.STAGED -> if (SessionPlans.stagesOf(rampPlan) == null) rampPlan = SessionPlans.STAGED
        // A flicker plan of the person's own stays as it is; anything else becomes the flicker as it comes.
        Exercise.FLICKER -> if (SessionPlans.flickerOf(rampPlan) == null) rampPlan = SessionPlans.FLICKER
        Exercise.COMPARE -> if (rampPlan?.hasCompare != true) rampPlan = SessionPlans.COMPARE
        else -> Unit
    }
}

/** One bar per pose of [plan], each as tall as its pose is long on a log scale: 0 (the shortest) to 1. */
fun rampBars(plan: SessionPlan): List<Float> {
    val poses = plan.steps.flatMap { step -> List(step.count) { step.seconds } }
    if (poses.isEmpty()) return emptyList()
    val lo = poses.min().toDouble()
    val hi = poses.max().toDouble()
    if (hi <= lo) return poses.map { 1f }
    return poses.map { (ln(it / lo) / ln(hi / lo)).toFloat() }
}

/** A plan whose poses hide the picture or show it through lenses of their own: another exercise's. */
private fun SessionPlan?.isPhased(): Boolean = this != null && (hasMemorySteps || hasLensPhases || hasFlicker || hasCompare)

/** Where a pose's [phases] meet, as shares of the pose (0..1), its start and its end left out: the ensō's gaps. */
fun phaseBounds(phases: List<PosePhase>): List<Float> {
    val total = phases.sumOf { it.seconds }.takeIf { it > 0 } ?: return emptyList()
    return phases.dropLast(1).runningFold(0) { at, phase -> at + phase.seconds }.drop(1).map { it.toFloat() / total }
}

/**
 * The stretches of the ensō drawn up to [upTo] — a share of the pose — with [gap] (a share too)
 * left open at each of [bounds], half before it and half after. Empty stretches are left out.
 */
fun ensoStretches(upTo: Float, bounds: List<Float>, gap: Float): List<ClosedFloatingPointRange<Float>> {
    val ends = bounds.sorted()
    val starts = listOf(0f) + ends.map { it + gap / 2 }
    val stops = ends.map { it - gap / 2 } + 1f
    return starts.zip(stops).mapNotNull { (from, to) ->
        val end = minOf(to, upTo)
        if (end > from) from..end else null
    }
}

/** What a phase of a pose shows, in a word or two. */
fun phaseName(showing: Showing): String = when (showing) {
    Showing.Picture -> "The picture"
    Showing.Away -> "From memory"
    is Showing.Through -> lensName(showing.lens)
    is Showing.Flicker -> "Flicker"
}

/** What a flicker's picture trades places with, in words: "the next picture", "its mirror". */
fun partnerWords(partner: Partner): String = when (partner) {
    Partner.NEXT -> "the next picture"
    Partner.MIRROR -> "its mirror"
    Partner.NOTAN -> "its notan"
}

/** A lens's name as the tray says it; no lens at all is the picture itself. */
fun lensName(lens: ViewMode): String =
    if (lens == ViewMode.NONE) "The picture" else LENSES.firstOrNull { it.first == lens }?.second ?: lens.name.lowercase().replaceFirstChar { it.uppercase() }

// ---- Changing a staged study's stages (F10.3): shares in tens, every stage at least a tenth ----

/** The least share a stage can have, and the step a share moves by. */
const val STAGE_STEP = 10

/** The stage after [i] — or, for the last, the one before: where a share is taken from and given back to. */
private fun neighbourOf(stages: List<Stage>, i: Int): Int = if (i < stages.lastIndex) i + 1 else i - 1

/** [i]'s share [by] more (or less), taken from its neighbour (or given to it); unchanged where either would go under a tenth. */
fun reshare(stages: List<Stage>, i: Int, by: Int): List<Stage> {
    val j = neighbourOf(stages, i)
    val mine = stages[i].percent + by
    val theirs = stages[j].percent - by
    if (mine < STAGE_STEP || theirs < STAGE_STEP) return stages
    return stages.mapIndexed { k, stage ->
        when (k) {
            i -> stage.copy(percent = mine)
            j -> stage.copy(percent = theirs)
            else -> stage
        }
    }
}

/** [i]'s lens, [lens] from now on. */
fun relens(stages: List<Stage>, i: Int, lens: ViewMode): List<Stage> = stages.mapIndexed { k, stage -> if (k == i) stage.copy(lens = lens) else stage }

/**
 * One stage more, at the end, showing the picture: split off the last stage — so taking it out
 * again gives the share straight back. Unchanged at four, or with too little to split.
 */
fun addStage(stages: List<Stage>): List<Stage> {
    val last = stages.last().percent
    if (stages.size >= MOST_STAGES || last < 2 * STAGE_STEP) return stages
    val share = if (last >= 3 * STAGE_STEP) 2 * STAGE_STEP else STAGE_STEP
    return stages.dropLast(1) + stages.last().copy(percent = last - share) + Stage(ViewMode.NONE, share)
}

/** Stage [i] gone, its share given to its neighbour. Unchanged at two: a staged study has stages. */
fun removeStage(stages: List<Stage>, i: Int): List<Stage> {
    if (stages.size <= 2) return stages
    val j = neighbourOf(stages, i)
    return stages.mapIndexed { k, stage -> if (k == j) stage.copy(percent = stage.percent + stages[i].percent) else stage }.filterIndexed { k, _ -> k != i }
}

/** The most stages a pose is cut into. */
const val MOST_STAGES = 4

/** How far round the ensō is drawn: the share of the pose gone by, full once the time is up. */
fun ensoSweep(elapsedSeconds: Int, intervalSeconds: Int): Float =
    if (intervalSeconds <= 0) 0f else (elapsedSeconds.toFloat() / intervalSeconds).coerceIn(0f, 1f)

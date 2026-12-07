package de.creaflect.actiondraw.ui

import de.creaflect.actiondraw.PosePhase
import de.creaflect.actiondraw.SessionPlan
import de.creaflect.actiondraw.SessionPlans
import de.creaflect.actiondraw.Showing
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
    FLICKER("Flicker", "Two pictures trade places every second. Draw what they share.", "draw what stays", false),
    STAGED("Staged", "One pose in three stages: notan for the masses, edge for the contour, then the full picture.", "masses, contour, picture", false),
    COMPARE("Compare", "Bring your drawing back in and lay it over the reference.", "lay it over", false),
}

/**
 * Which exercise the settings amount to — the exercise is not stored, it is what the session
 * will be: a plan that hides the picture is memory work, one whose poses go through lenses of
 * their own is a staged study, a lens to start with is a lens study, anything else is action
 * drawing.
 */
fun exerciseOf(plan: SessionPlan?, viewMode: ViewMode): Exercise = when {
    plan?.hasMemorySteps == true -> Exercise.MEMORY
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
private fun SessionPlan?.isPhased(): Boolean = this != null && (hasMemorySteps || hasLensPhases)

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
    is Showing.Through -> LENSES.firstOrNull { it.first == showing.lens }?.second ?: showing.lens.name.lowercase().replaceFirstChar { it.uppercase() }
}

/** How far round the ensō is drawn: the share of the pose gone by, full once the time is up. */
fun ensoSweep(elapsedSeconds: Int, intervalSeconds: Int): Float =
    if (intervalSeconds <= 0) 0f else (elapsedSeconds.toFloat() / intervalSeconds).coerceIn(0f, 1f)

package de.creaflect.actiondraw.colour

/** The colour a new room starts from: a mid blue, `#3A6EA6`. */
val DEFAULT_BASE = Hsv(211f, 0.65f, 0.65f)

/** How tall a palette's swatches are unless dragged otherwise, in dp, and the range a drag keeps to. */
const val SWATCH_HEIGHT = 48f
val SWATCH_HEIGHTS = 28f..260f

/**
 * A palette: a harmony of [rule] from [base] — opened to [spread], in [steps], to [end] or at
 * [even] lightness where the rule has such a thing — or, for [Rule.CUSTOM], colours of its own: of
 * them [chosen] is the one the wheel's slider and the hex field work on, [keep] are the ones a new
 * palette generated leaves as they are, and with [linked] they move all together on the wheel.
 * [name] is its letter, kept while it lives; [height] how tall its swatches are drawn, in dp;
 * [folded] whether it shows as one strip. A palette taken from a picture keeps the [picture]'s path
 * and the [points] its colours were taken at, 0..1 across it, one per custom colour.
 */
data class Palette(
    val name: String,
    val rule: Rule = Rule.ANALOGOUS,
    val base: Hsv = DEFAULT_BASE,
    val spread: Float = rule.defaultSpread,
    val steps: Int = rule.defaultSteps,
    val end: Hsv? = null,
    val even: Boolean = false,
    val custom: List<Hsv> = emptyList(),
    val chosen: Int = 0,
    val keep: Set<Int> = emptySet(),
    val linked: Boolean = false,
    val height: Float = SWATCH_HEIGHT,
    val folded: Boolean = false,
    val picture: String? = null,
    val points: List<Pair<Float, Float>> = emptyList(),
) {
    /** Its colours on [wheel], in order; in a custom palette the one chosen is marked as the base. */
    fun swatches(wheel: Wheel): List<Swatch> =
        if (rule == Rule.CUSTOM) {
            custom.mapIndexed { i, c -> Swatch(c, base = i == chosen) }
        } else {
            harmony(rule, base, wheel, spread, steps, end, even)
        }

    /** The colour the brightness slider and the hex field work on: the base, or in custom the colour chosen. */
    val key: Hsv get() = if (rule == Rule.CUSTOM) custom.getOrNull(chosen) ?: base else base

    /** A gradient's end colour: as set, or the colour across the wheel from the base. */
    fun endOn(wheel: Wheel): Hsv = end ?: across(base, wheel)
}

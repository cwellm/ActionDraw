package de.creaflect.actiondraw.colour

/** The colour a new room starts from: a mid blue, `#3A6EA6`. */
val DEFAULT_BASE = Hsv(211f, 0.65f, 0.65f)

/**
 * A palette: a harmony of [rule] from [base], opened to [spread] where the rule has one — or, for
 * [Rule.CUSTOM], colours of its own, of which [chosen] is the one the wheel's slider and the hex
 * field work on. [name] is its letter, kept while it lives.
 */
data class Palette(
    val name: String,
    val rule: Rule = Rule.ANALOGOUS,
    val base: Hsv = DEFAULT_BASE,
    val spread: Float = rule.defaultSpread,
    val custom: List<Hsv> = emptyList(),
    val chosen: Int = 0,
) {
    /** Its colours on [wheel], in order; in a custom palette the one chosen is marked as the base. */
    fun swatches(wheel: Wheel): List<Swatch> =
        if (rule == Rule.CUSTOM) custom.mapIndexed { i, c -> Swatch(c, base = i == chosen) } else harmony(rule, base, wheel, spread)

    /** The colour the brightness slider and the hex field work on: the base, or in custom the colour chosen. */
    val key: Hsv get() = if (rule == Rule.CUSTOM) custom.getOrNull(chosen) ?: base else base
}

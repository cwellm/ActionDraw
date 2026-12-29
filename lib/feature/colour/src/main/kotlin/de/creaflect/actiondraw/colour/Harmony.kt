package de.creaflect.actiondraw.colour

/**
 * The colour harmonies, as Adobe Color offers them and the harmony charts describe them (Wikipedia's
 * *Harmony (color)*, The Color Atlas's chart). Each is placed from a base colour on the wheel in
 * use; those with an angle in them have a [spread] that can be opened and closed, within its
 * range. Neither source gives angles: these are the usual ones.
 */
enum class Rule(val label: String, val spread: ClosedFloatingPointRange<Float>? = null, val defaultSpread: Float = 0f) {
    /** Five neighbours: the base in the middle, two either side, [spread] apart. */
    ANALOGOUS("Analogous", 5f..45f, 20f),

    /** One hue: two shades towards black, the base, two tints towards white. */
    MONOCHROMATIC("Monochromatic"),

    /** Three hues a third of the way round from each other. */
    TRIAD("Triad"),

    /** The base and the hue across from it. */
    COMPLEMENTARY("Complementary"),

    /** The base and the two neighbours of its complement, [spread] either side of it. */
    SPLIT_COMPLEMENTARY("Split complementary", 10f..80f, 30f),

    /** The base, its two neighbours and its complement's two, [spread] either side of each. */
    DOUBLE_SPLIT_COMPLEMENTARY("Double split complementary", 10f..80f, 30f),

    /** Four hues a quarter of the way round from each other. */
    SQUARE("Square"),

    /** Two pairs of complements, [spread] apart: a rectangle on the wheel. */
    TETRADIC("Tetradic", 15f..165f, 60f),

    /** The base and its complement, each with a neighbour [spread] away, the neighbours turned towards each other. */
    COMPOUND("Compound", 10f..80f, 30f),

    /** One hue at one saturation, five steps of brightness up to the base. */
    SHADES("Shades"),

    /** Every colour free: dragged on the wheel one at a time. */
    CUSTOM("Custom"),
    ;

    /** A spread brought into this rule's range; a rule without one has none. */
    fun spreadOf(degrees: Float): Float = spread?.let { degrees.coerceIn(it.start, it.endInclusive) } ?: 0f
}

/**
 * One colour of a harmony: the colour on the wheel in use, and where it sits relative to the
 * base — [turn] degrees round the wheel from it, at [saturation] times the base's — so that
 * dragging it on the wheel can move the base with it. [base] marks the base itself.
 */
data class Swatch(val colour: Hsv, val turn: Float = 0f, val saturation: Float = 1f, val base: Boolean = false)

/**
 * The harmony [rule] makes from [base] on [wheel], in the order a palette shows it: round the wheel
 * for the hue rules, dark to light for the ones of one hue. The base is always among them, as
 * itself. A custom rule has no harmony of its own — its palette keeps its colours — and gives the
 * base alone.
 */
fun harmony(rule: Rule, base: Hsv, wheel: Wheel, spread: Float = rule.defaultSpread): List<Swatch> {
    val d = rule.spreadOf(spread)
    val steps: List<Step> = when (rule) {
        Rule.ANALOGOUS -> listOf(Step(-2 * d), Step(-d), BASE, Step(d), Step(2 * d))
        Rule.MONOCHROMATIC -> listOf(
            Step(0f, value = { v -> v * 0.45f }),
            Step(0f, value = { v -> v * 0.7f }),
            BASE,
            Step(0f, saturation = 0.6f, value = { v -> v + (1f - v) * 0.5f }),
            Step(0f, saturation = 0.3f, value = { v -> v + (1f - v) * 0.8f }),
        )
        Rule.TRIAD -> listOf(BASE, Step(120f), Step(240f))
        Rule.COMPLEMENTARY -> listOf(BASE, Step(180f))
        Rule.SPLIT_COMPLEMENTARY -> listOf(BASE, Step(180f - d), Step(180f + d))
        Rule.DOUBLE_SPLIT_COMPLEMENTARY -> listOf(Step(-d), BASE, Step(d), Step(180f - d), Step(180f + d))
        Rule.SQUARE -> listOf(BASE, Step(90f), Step(180f), Step(270f))
        Rule.TETRADIC -> listOf(BASE, Step(d), Step(180f), Step(180f + d))
        Rule.COMPOUND -> listOf(BASE, Step(d), Step(180f - d), Step(180f))
        Rule.SHADES -> listOf(0.2f, 0.4f, 0.6f, 0.8f).map { k -> Step(0f, value = { v -> v * k }) } + BASE
        Rule.CUSTOM -> listOf(BASE)
    }
    val at = wheel.angleOf(base.h)
    return steps.map { step ->
        if (step === BASE) {
            Swatch(base, base = true)
        } else {
            val colour = Hsv(
                h = if (step.turn == 0f) base.h else wheel.hueAt(at + step.turn),
                s = (base.s * step.saturation).coerceIn(0f, 1f),
                v = step.value(base.v).coerceIn(0f, 1f),
            )
            Swatch(colour, step.turn, step.saturation)
        }
    }
}

/** A step of a rule: how far round from the base, at what share of its saturation, at what brightness. */
private class Step(val turn: Float, val saturation: Float = 1f, val value: (Float) -> Float = { it })

private val BASE = Step(0f)

package de.creaflect.actiondraw.colour

/**
 * The colour harmonies, as Adobe Color offers them and the harmony charts describe them (Wikipedia's
 * *Harmony (color)* and *Color scheme*, The Color Atlas's chart), and two built in OKLab: a tonal
 * ramp and a gradient. Each is placed from a base colour on the wheel in use; those with an angle
 * in them have a [spread] that can be opened and closed, those built in steps a number of [steps].
 * The sources give no angles: these are the usual ones. [hues] marks the rules that place hues round
 * the wheel, the ones *even lightness* can make equally light.
 */
enum class Rule(
    val label: String,
    val spread: ClosedFloatingPointRange<Float>? = null,
    val defaultSpread: Float = 0f,
    val steps: IntRange? = null,
    val defaultSteps: Int = 0,
    val hues: Boolean = true,
) {
    /** Five neighbours: the base in the middle, two either side, [spread] apart. */
    ANALOGOUS("Analogous", 5f..45f, 20f),

    /** The base and the hues 60° either side of it. */
    NEAR_ANALOGOUS("Near analogous"),

    /** One hue: two shades towards black, the base, two tints towards white. */
    MONOCHROMATIC("Monochromatic", hues = false),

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

    /** Six hues 60° apart: the whole wheel in even steps. */
    HEXADIC("Hexadic"),

    /** One hue at one saturation, five steps of brightness up to the base. */
    SHADES("Shades", hues = false),

    /** The base's hue and chroma (OKLCH) in [steps] even steps of lightness, near black to near white; the base among them. */
    TONAL("Tonal ramp", steps = 5..11, defaultSteps = 7, hues = false),

    /** [steps] colours from the base to an end colour, mixed in OKLab, so the middle keeps its hue. */
    GRADIENT("Gradient", steps = 3..9, defaultSteps = 5, hues = false),

    /** Every colour free: dragged on the wheel one at a time, or all together when locked. */
    CUSTOM("Custom", hues = false),
    ;

    /** A spread brought into this rule's range; a rule without one has none. */
    fun spreadOf(degrees: Float): Float = spread?.let { degrees.coerceIn(it.start, it.endInclusive) } ?: 0f

    /** A number of steps brought into this rule's range; a rule without steps has none. */
    fun stepsOf(n: Int): Int = steps?.let { n.coerceIn(it.first, it.last) } ?: 0
}

/**
 * One colour of a harmony: the colour on the wheel in use, and where it sits relative to the
 * base — [turn] degrees round the wheel from it, at [saturation] times the base's. [base] marks
 * the base itself.
 */
data class Swatch(val colour: Hsv, val turn: Float = 0f, val saturation: Float = 1f, val base: Boolean = false)

/**
 * The harmony [rule] makes from [base] on [wheel], in the order a palette shows it: round the wheel
 * for the hue rules, dark to light for the ones of one hue, from the base to [end] for a gradient.
 * The base is always among them, as itself. With [even], a hue rule's colours take the base's
 * lightness and chroma in OKLCH, each keeping its own hue — chroma lowered where sRGB has no such
 * colour. A custom rule has no harmony of its own and gives the base alone.
 */
fun harmony(
    rule: Rule,
    base: Hsv,
    wheel: Wheel,
    spread: Float = rule.defaultSpread,
    steps: Int = rule.defaultSteps,
    end: Hsv? = null,
    even: Boolean = false,
): List<Swatch> {
    val d = rule.spreadOf(spread)
    val n = rule.stepsOf(steps)
    val placed: List<Step> = when (rule) {
        Rule.ANALOGOUS -> listOf(Step(-2 * d), Step(-d), BASE, Step(d), Step(2 * d))
        Rule.NEAR_ANALOGOUS -> listOf(Step(-60f), BASE, Step(60f))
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
        Rule.HEXADIC -> listOf(BASE) + (1..5).map { Step(it * 60f) }
        Rule.SHADES -> listOf(0.2f, 0.4f, 0.6f, 0.8f).map { k -> Step(0f, value = { v -> v * k }) } + BASE
        Rule.TONAL -> return tonal(base, n)
        Rule.GRADIENT -> return gradient(base, end ?: across(base, wheel), n)
        Rule.CUSTOM -> listOf(BASE)
    }
    val at = wheel.angleOf(base.h)
    val swatches = placed.map { step ->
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
    if (!even || !rule.hues) return swatches
    val lab = base.toRgb().toOklab()
    return swatches.map { sw -> if (sw.base) sw else sw.copy(colour = fitted(lab.l, lab.chroma, sw.colour.toRgb().toOklab().hue).toHsv()) }
}

/** The colour across [wheel] from [colour], at its saturation and brightness. */
fun across(colour: Hsv, wheel: Wheel): Hsv = colour.copy(h = wheel.hueAt(wheel.angleOf(colour.h) + 180f))

/** [n] even steps of OKLab lightness from near black to near white at the base's hue and chroma; the step nearest the base is the base. */
private fun tonal(base: Hsv, n: Int): List<Swatch> {
    val lab = base.toRgb().toOklab()
    val ls = (0 until n).map { TONAL_DARKEST + (TONAL_LIGHTEST - TONAL_DARKEST) * it / (n - 1) }
    val nearest = ls.indices.minBy { kotlin.math.abs(ls[it] - lab.l) }
    return ls.mapIndexed { i, l ->
        if (i == nearest) Swatch(base, base = true) else Swatch(fitted(l, lab.chroma, lab.hue).toHsv())
    }
}

/** [n] colours from [from] to [to], mixed in OKLab; the first is the base, the last the end colour. */
private fun gradient(from: Hsv, to: Hsv, n: Int): List<Swatch> {
    val a = from.toRgb()
    val b = to.toRgb()
    return (0 until n).map { i ->
        when (i) {
            0 -> Swatch(from, base = true)
            n - 1 -> Swatch(to)
            else -> Swatch(mix(a, b, i / (n - 1f)).toHsv())
        }
    }
}

private const val TONAL_DARKEST = 0.18f
private const val TONAL_LIGHTEST = 0.96f

/** A step of a rule: how far round from the base, at what share of its saturation, at what brightness. */
private class Step(val turn: Float, val saturation: Float = 1f, val value: (Float) -> Float = { it })

private val BASE = Step(0f)

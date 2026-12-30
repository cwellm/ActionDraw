package de.creaflect.actiondraw.colour

import kotlin.math.abs

// ---- Variations of a colour ----

/**
 * The variations of [colour], a row each, as Coolors offers them: shades towards black, tints
 * towards white, tones towards grey, its neighbours round [wheel], and cooler to warmer.
 */
fun variations(colour: Hsv, wheel: Wheel): List<Pair<String, List<Hsv>>> {
    val at = wheel.angleOf(colour.h)
    fun turned(by: Float) = colour.copy(h = wheel.hueAt(at + by))
    fun warmed(k: Float): Hsv {
        val target = wheel.angleOf(if (k > 0f) ColourRoomState.WARM else ColourRoomState.COOL)
        val towards = ((target - at) % 360f + 540f) % 360f - 180f
        return colour.copy(h = wheel.hueAt(at + towards * abs(k) * ColourRoomState.WARMTH_PULL))
    }
    return listOf(
        "Shades" to listOf(0.85f, 0.7f, 0.55f, 0.4f, 0.25f).map { colour.copy(v = colour.v * it) },
        "Tints" to listOf(0.2f, 0.4f, 0.6f, 0.8f, 0.92f).map { colour.copy(s = colour.s * (1f - it), v = colour.v + (1f - colour.v) * it) },
        "Tones" to listOf(0.8f, 0.6f, 0.4f, 0.25f, 0.1f).map { colour.copy(s = colour.s * it) },
        "Neighbours" to listOf(-30f, -15f, 15f, 30f, 45f).map(::turned),
        "Cooler · warmer" to listOf(-1f, -0.5f, 0.5f, 1f).map(::warmed),
    )
}

// ---- Proportions ----

/** How a palette's colours are given room: 60/30/10, evenly, or by Itten's contrast of extension. */
enum class Proportion(val label: String) {
    RULE("60 · 30 · 10"),
    EVEN("Even"),
    ITTEN("Itten"),
}

/**
 * The share of the area each of [colours] takes under [proportion], in their order, summing to 1.
 * By the rule, colour [lead] takes 60, the next 30 and the rest share 10. By Itten's contrast of
 * extension a colour takes room in inverse proportion to its light value — Goethe's: yellow 9,
 * orange 8, red and green 6, blue 4, violet 3 — so violet takes three times yellow's room; between
 * those hues the value runs evenly round the painter's wheel. (Itten's numbers, from *The Art of
 * Color*; not read again from a source this round.)
 */
fun proportions(colours: List<Hsv>, proportion: Proportion, lead: Int = 0): List<Float> {
    val n = colours.size
    if (n == 0) return emptyList()
    if (n == 1) return listOf(1f)
    return when (proportion) {
        Proportion.EVEN -> List(n) { 1f / n }
        Proportion.RULE -> {
            val first = lead.coerceIn(0, n - 1)
            val second = (first + 1) % n
            val rest = if (n > 2) 0.1f / (n - 2) else 0f
            List(n) { i ->
                when (i) {
                    first -> if (n == 2) 0.7f else 0.6f
                    second -> 0.3f
                    else -> rest
                }
            }
        }
        Proportion.ITTEN -> {
            val weights = colours.map { 1f / lightValue(it) }
            val sum = weights.sum()
            weights.map { it / sum }
        }
    }
}

/** Goethe's light value of [colour]'s hue, read off the painter's wheel. */
fun lightValue(colour: Hsv): Float {
    val angle = Wheel.PAINTER.angleOf(colour.h)
    val i = (angle / 60f).toInt().coerceIn(0, 5)
    val t = (angle - i * 60f) / 60f
    return GOETHE[i] + (GOETHE[i + 1] - GOETHE[i]) * t
}

// Red, orange, yellow, green, blue, violet, red again: a sixth of the painter's wheel apart.
private val GOETHE = floatArrayOf(6f, 8f, 9f, 6f, 4f, 3f, 6f)

// ---- Contrast-led ramps ----

/** The ratios a contrast ramp is built to, as Adobe Leonardo's examples have them. */
val RAMP_RATIOS = listOf(1.5, 2.0, 3.0, 4.5, 7.0, 10.0)

/**
 * A colour of [colour]'s hue and chroma (OKLCH) for each of [ratios] against [background] — the
 * one nearest the background in lightness that still reaches the ratio, on the side with more
 * room (darker on a light ground, lighter on a dark one) — checked again after rounding to whole
 * RGB values, as Leonardo does. Null where the ratio cannot be reached.
 */
fun contrastRamp(colour: Hsv, background: Rgb, ratios: List<Double> = RAMP_RATIOS): List<Pair<Double, Rgb?>> {
    val lab = colour.toRgb().toOklab()
    val bgL = background.toOklab().l
    val darker = contrastRatio(Rgb(0f, 0f, 0f), background) >= contrastRatio(Rgb(1f, 1f, 1f), background)
    fun at(l: Float) = fitted(l, lab.chroma, lab.hue)
    return ratios.map { ratio ->
        var near = bgL
        var far = if (darker) 0f else 1f
        if (contrastRatio(at(far), background) < ratio) return@map ratio to null
        repeat(32) {
            val mid = (near + far) / 2f
            if (contrastRatio(at(mid), background) >= ratio) far = mid else near = mid
        }
        // After rounding to whole RGB values the ratio may fall just short: one step further, then another.
        var l = far
        var c = at(l)
        while (contrastRatio(c, background) < ratio && l in 0f..1f) {
            l += if (darker) -0.002f else 0.002f
            c = at(l.coerceIn(0f, 1f))
        }
        ratio to c.takeIf { contrastRatio(it, background) >= ratio }
    }
}

// ---- Limited palettes ----

/**
 * A few paints to make a picture with, and what they mix to. The paints' colours are near sRGB
 * stand-ins for the real pigments, not measurements of them.
 */
enum class Pigments(val label: String, val paints: List<Pair<String, Rgb>>) {
    /** Anders Zorn's: yellow ochre, vermilion, ivory black, white. */
    ZORN("Zorn", listOf("Yellow ochre" to hex("#CC7722"), "Vermilion" to hex("#E34234"), "Ivory black" to hex("#2B2826"), "Titanium white" to hex("#F4F2EC"))),

    /** A warm primary triad and white. */
    PRIMARIES("Primaries", listOf("Cadmium yellow" to hex("#FFF600"), "Cadmium red" to hex("#E30022"), "Ultramarine" to hex("#120A8F"), "Titanium white" to hex("#F4F2EC"))),

    /** Earths and a blue. */
    EARTH("Earths", listOf("Yellow ochre" to hex("#CC7722"), "Burnt sienna" to hex("#E97451"), "Ultramarine" to hex("#120A8F"), "Titanium white" to hex("#F4F2EC"))),

    /** The chosen palette's first colours, as paints. */
    PALETTE("This palette", emptyList()),
}

/** Each pair of [paints] mixed as paint at a quarter, a half and three quarters: a row per pair, the paints at its ends. */
fun limitedMixes(paints: List<Rgb>): List<List<Rgb>> =
    paints.indices.flatMap { i -> (i + 1 until paints.size).map { j -> i to j } }.map { (i, j) ->
        listOf(paints[i]) + listOf(0.25f, 0.5f, 0.75f).map { mixPaint(paints[i], paints[j], it) } + paints[j]
    }

private fun hex(s: String) = Rgb.parseHex(s)!!

// ---- The palette on a picture ----

/** The parts a sample scene is painted in: sky, the far and the near hills, the ground, the darks, an accent. */
data class SceneRoles(val sky: Rgb, val far: Rgb, val near: Rgb, val ground: Rgb, val dark: Rgb, val accent: Rgb)

/** [colours] given the parts of a scene by their lightness — lightest the sky, darkest the darks — the most colourful the accent. */
fun sceneRoles(colours: List<Rgb>): SceneRoles {
    val byLight = colours.sortedByDescending { it.lightness() }.ifEmpty { listOf(Rgb(0.5f, 0.5f, 0.5f)) }
    fun at(f: Float) = byLight[(f * (byLight.size - 1)).toInt().coerceIn(0, byLight.lastIndex)]
    val accent = colours.maxByOrNull { it.toOklab().chroma } ?: byLight.first()
    return SceneRoles(sky = at(0f), far = at(0.25f), near = at(0.5f), ground = at(0.75f), dark = at(1f), accent = accent)
}

package de.creaflect.actiondraw.colour

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The harmonies: how many colours each makes, where they sit from the base, and the base among them. */
class HarmonyTest {
    private val red = Hsv(0f, 0.9f, 0.8f)

    private fun hues(rule: Rule, wheel: Wheel = Wheel.LIGHT, base: Hsv = red, spread: Float = rule.defaultSpread) =
        harmony(rule, base, wheel, spread).map { it.colour.h }

    @Test
    fun eachHarmonyHasItsNumberOfColoursAndTheBaseOnce() {
        val sizes = mapOf(
            Rule.ANALOGOUS to 5, Rule.NEAR_ANALOGOUS to 3, Rule.MONOCHROMATIC to 5, Rule.TRIAD to 3, Rule.COMPLEMENTARY to 2,
            Rule.SPLIT_COMPLEMENTARY to 3, Rule.DOUBLE_SPLIT_COMPLEMENTARY to 5, Rule.SQUARE to 4,
            Rule.TETRADIC to 4, Rule.COMPOUND to 4, Rule.HEXADIC to 6, Rule.SHADES to 5, Rule.TONAL to 7, Rule.GRADIENT to 5, Rule.CUSTOM to 1,
        )
        assertEquals(Rule.entries.toSet(), sizes.keys, "every rule is counted")
        for ((rule, n) in sizes) {
            for (wheel in Wheel.entries) {
                val swatches = harmony(rule, red, wheel)
                assertEquals(n, swatches.size, "$rule on $wheel")
                assertEquals(1, swatches.count { it.base }, "$rule has its base once")
                assertEquals(red, swatches.single { it.base }.colour, "$rule keeps the base as it is")
            }
        }
    }

    @Test
    fun theHueRulesSitWhereTheyShouldOnLightsWheel() {
        assertEquals(listOf(0f, 180f), hues(Rule.COMPLEMENTARY))
        assertEquals(listOf(0f, 120f, 240f), hues(Rule.TRIAD))
        assertEquals(listOf(0f, 90f, 180f, 270f), hues(Rule.SQUARE))
        assertEquals(listOf(0f, 150f, 210f), hues(Rule.SPLIT_COMPLEMENTARY))
        assertEquals(listOf(330f, 0f, 30f, 150f, 210f), hues(Rule.DOUBLE_SPLIT_COMPLEMENTARY))
        assertEquals(listOf(0f, 60f, 180f, 240f), hues(Rule.TETRADIC), "a rectangle: two complementary pairs")
        assertEquals(listOf(0f, 30f, 150f, 180f), hues(Rule.COMPOUND))
        assertEquals(listOf(320f, 340f, 0f, 20f, 40f), hues(Rule.ANALOGOUS))
        assertEquals(listOf(300f, 0f, 60f), hues(Rule.NEAR_ANALOGOUS))
        assertEquals(listOf(0f, 60f, 120f, 180f, 240f, 300f), hues(Rule.HEXADIC))
    }

    @Test
    fun evenLightnessMakesAHarmonysColoursEquallyLightInOklch() {
        val base = Hsv(211f, 0.65f, 0.65f)
        val plain = harmony(Rule.TRIAD, base, Wheel.PAINTER).map { it.colour.toRgb().toOklab().l }
        assertTrue(plain.max() - plain.min() > 0.1f, "HSB's triad is not equally light: $plain")
        val even = harmony(Rule.TRIAD, base, Wheel.PAINTER, even = true)
        val lab = base.toRgb().toOklab()
        even.forEach { sw -> assertEquals(lab.l, sw.colour.toRgb().toOklab().l, 0.012f, "${sw.colour.hex} as light as the base") }
        assertEquals(base, even.single { it.base }.colour, "the base as it is")
        // Each keeps its own hue.
        harmony(Rule.TRIAD, base, Wheel.PAINTER).zip(even).forEach { (p, e) ->
            if (!p.base) assertEquals(p.colour.toRgb().toOklab().hue, e.colour.toRgb().toOklab().hue, 3f)
        }
        assertEquals(harmony(Rule.MONOCHROMATIC, base, Wheel.PAINTER), harmony(Rule.MONOCHROMATIC, base, Wheel.PAINTER, even = true), "only the hue rules")
    }

    @Test
    fun aTonalRampStepsEvenlyThroughLightnessWithTheBaseAmongTheSteps() {
        val base = Hsv(211f, 0.65f, 0.65f)
        val ramp = harmony(Rule.TONAL, base, Wheel.PAINTER, steps = 9)
        assertEquals(9, ramp.size)
        assertEquals(base, ramp.single { it.base }.colour)
        val ls = ramp.map { it.colour.toRgb().toOklab().l }
        assertEquals(ls.sorted(), ls, "dark to light: $ls")
        assertTrue(ls.first() < 0.25f && ls.last() > 0.9f, "near black to near white: $ls")
        val hue = base.toRgb().toOklab().hue
        ramp.filter { it.colour.toRgb().toOklab().chroma > 0.03f }.forEach { assertEquals(hue, it.colour.toRgb().toOklab().hue, 4f, "one hue: ${it.colour.hex}") }
        assertEquals(5, harmony(Rule.TONAL, base, Wheel.PAINTER, steps = 2).size, "at least five steps")
    }

    @Test
    fun aGradientRunsFromTheBaseToItsEndMixedInOklab() {
        // Red, not yellow, at the end: yellow is the colour across light's wheel from blue, and a
        // gradient that ignored its end would pass with it.
        val blue = Rgb.parseHex("#0000FF")!!.toHsv()
        val red = Rgb.parseHex("#FF0000")!!.toHsv()
        val g = harmony(Rule.GRADIENT, blue, Wheel.LIGHT, steps = 5, end = red)
        assertEquals(5, g.size)
        assertEquals(blue, g.first().colour)
        assertTrue(g.first().base)
        assertEquals(red, g.last().colour)
        assertEquals(mix(blue.toRgb(), red.toRgb(), 0.5f).hex, g[2].colour.hex, "the middle mixed in OKLab")
        assertEquals(across(blue, Wheel.LIGHT), harmony(Rule.GRADIENT, blue, Wheel.LIGHT).last().colour, "towards the colour across the wheel unless told")
    }

    @Test
    fun theSpreadOpensWithinItsRange() {
        assertEquals(listOf(0f, 135f, 225f), hues(Rule.SPLIT_COMPLEMENTARY, spread = 45f))
        assertEquals(listOf(350f, 355f, 0f, 5f, 10f), hues(Rule.ANALOGOUS, spread = 1f), "held at its narrowest, 5°")
        assertEquals(listOf(0f, 165f, 180f, 345f), hues(Rule.TETRADIC, spread = 400f), "and at its widest")
        assertEquals(listOf(0f, 180f), hues(Rule.COMPLEMENTARY, spread = 40f), "a rule without a spread ignores one")
    }

    @Test
    fun onThePaintersWheelTheComplementOfRedIsGreen() {
        assertEquals(listOf(0f, 120f), hues(Rule.COMPLEMENTARY, Wheel.PAINTER))
        // Its triad is red, yellow, blue.
        assertEquals(listOf(0f, 60f, 240f), hues(Rule.TRIAD, Wheel.PAINTER).map { Math.round(it).toFloat() })
    }

    @Test
    fun theOneHueRulesKeepTheHueAndStepTheValue() {
        val base = Hsv(211f, 0.65f, 0.65f)
        val mono = harmony(Rule.MONOCHROMATIC, base, Wheel.PAINTER)
        assertTrue(mono.all { it.colour.h == base.h }, "monochromatic: one hue")
        val light = mono.map { it.colour.toRgb().lightness() }
        assertEquals(light.sorted(), light, "dark to light: $light")
        assertTrue(mono.first().colour.v < base.v && mono.last().colour.v > base.v, "shades below, tints above")
        assertTrue(mono.last().colour.s < base.s, "a tint is mixed towards white")

        val shades = harmony(Rule.SHADES, base, Wheel.PAINTER)
        assertTrue(shades.all { it.colour.h == base.h && it.colour.s == base.s }, "shades: one hue, one saturation")
        assertEquals(listOf(0.13f, 0.26f, 0.39f, 0.52f, 0.65f), shades.map { Math.round(it.colour.v * 100) / 100f })
        assertTrue(shades.last().base, "up to the base")
    }
}

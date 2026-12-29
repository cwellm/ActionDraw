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
            Rule.ANALOGOUS to 5, Rule.MONOCHROMATIC to 5, Rule.TRIAD to 3, Rule.COMPLEMENTARY to 2,
            Rule.SPLIT_COMPLEMENTARY to 3, Rule.DOUBLE_SPLIT_COMPLEMENTARY to 5, Rule.SQUARE to 4,
            Rule.TETRADIC to 4, Rule.COMPOUND to 4, Rule.SHADES to 5, Rule.CUSTOM to 1,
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

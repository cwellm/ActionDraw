package de.creaflect.actiondraw.colour

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The colour arithmetic, against numbers worked out apart from it: hex in and out, HSB and back,
 * the painter's wheel and light's, WCAG 2's contrast ratio and CIE lightness.
 */
class ColoursTest {
    @Test
    fun hexIsReadAsPeopleWriteItAndWrittenOneWay() {
        assertEquals("#3A6EA6", Rgb.parseHex("#3a6ea6")!!.hex)
        assertEquals("#3A6EA6", Rgb.parseHex("  3A6EA6 ")!!.hex, "without the hash, spaces around it")
        assertEquals("#33AA66", Rgb.parseHex("#3A6")!!.hex, "the short form, where allowed")
        assertNull(Rgb.parseHex("#3A6", short = false), "and not where it is not")
        assertNull(Rgb.parseHex("#3A6EAG"))
        assertNull(Rgb.parseHex("#3A6EA"))
        assertNull(Rgb.parseHex(""))
        val rgb = Rgb.parseHex("#3A6EA6")!!
        assertEquals("58 110 166", rgb.channels)
        assertEquals("rgb(58, 110, 166)", rgb.css)
        assertEquals(0xFF3A6EA6.toInt(), rgb.argb)
    }

    @Test
    fun hsbAndBackLandsOnTheSameColour() {
        // Python's colorsys gives #3A6EA6 for 211°, 65 %, 65 %.
        assertEquals("#3A6EA6", Hsv(211f, 0.65f, 0.65f).hex)
        for (r in 0..255 step 17) for (g in 0..255 step 17) for (b in 0..255 step 17) {
            val rgb = Rgb(r / 255f, g / 255f, b / 255f)
            assertEquals(rgb.hex, rgb.toHsv().toRgb().hex, "round trip of ${rgb.hex}")
        }
        assertEquals(0f, Rgb.parseHex("#808080")!!.toHsv().s, "a grey has no saturation")
    }

    @Test
    fun onThePaintersWheelTheComplementsAreThePaintboxs() {
        val painter = Wheel.PAINTER
        // Red, yellow and blue a third of the way round from each other.
        assertEquals(0f, painter.hueAt(0f), 0.01f)
        assertEquals(60f, painter.hueAt(120f), 0.01f, "yellow a third round")
        assertEquals(240f, painter.hueAt(240f), 0.01f, "blue two thirds round")
        // Across from each: green, violet, orange.
        assertEquals(120f, painter.hueAt(painter.angleOf(0f) + 180f), 0.01f, "red's complement is green")
        assertEquals(280f, painter.hueAt(painter.angleOf(60f) + 180f), 0.01f, "yellow's is violet")
        assertEquals(30f, painter.hueAt(painter.angleOf(240f) + 180f), 0.01f, "blue's is orange")
        // On light's wheel red's complement is cyan.
        assertEquals(180f, Wheel.LIGHT.hueAt(Wheel.LIGHT.angleOf(0f) + 180f), 0.01f)
        // Each wheel's angle and hue are each other's inverse, all the way round, and run one way.
        for (wheel in Wheel.entries) {
            var last = -1f
            for (a in 0 until 360) {
                val hue = wheel.hueAt(a.toFloat())
                assertTrue(hue > last, "$wheel runs one way round at $a°")
                last = hue
                assertEquals(a.toFloat(), wheel.angleOf(hue), 0.01f, "$wheel at $a°")
            }
        }
    }

    @Test
    fun aPointOnTheWheelAndItsAngleAreEachOthers() {
        val (x, y) = wheelPoint(90f, 1f)
        assertEquals(1f, x, 1e-5f, "a quarter round clockwise from the top is to the right")
        assertEquals(0f, y, 1e-5f)
        assertEquals(0f, wheelPoint(0f, 1f).first, 1e-5f)
        assertEquals(-1f, wheelPoint(0f, 1f).second, 1e-5f, "red at the top")
        for (a in 0 until 360 step 15) {
            val (px, py) = wheelPoint(a.toFloat(), 0.7f)
            assertEquals(a.toFloat(), wheelAngle(px, py), 0.01f)
        }
    }

    @Test
    fun theContrastRatioIsWcags() {
        // Worked out apart: 21 for black on white, 4.4781 for #777777 on white, 4.5422 for #767676.
        val white = Rgb(1f, 1f, 1f)
        assertEquals(21.0, contrastRatio(Rgb(0f, 0f, 0f), white), 1e-9)
        assertEquals(1.0, contrastRatio(white, white), 1e-9)
        assertEquals(4.4781, contrastRatio(Rgb.parseHex("#777777")!!, white), 1e-4)
        assertEquals(4.5422, contrastRatio(Rgb.parseHex("#767676")!!, white), 1e-4)
        assertEquals(contrastRatio(white, Rgb.parseHex("#3A6EA6")!!), contrastRatio(Rgb.parseHex("#3A6EA6")!!, white), "either way round")
        // #777777 just misses AA for normal text, #767676 just makes it: the classic pair.
        assertFalse(ContrastLevel.AA_NORMAL.passes(contrastRatio(Rgb.parseHex("#777777")!!, white)))
        assertTrue(ContrastLevel.AA_NORMAL.passes(contrastRatio(Rgb.parseHex("#767676")!!, white)))
        assertTrue(ContrastLevel.AA_LARGE.passes(contrastRatio(Rgb.parseHex("#777777")!!, white)))
    }

    @Test
    fun aRatioIsCutNotRounded() {
        assertEquals("4.47 : 1", ratioText(4.4781))
        assertEquals("4.49 : 1", ratioText(4.4999), "4.4999 must not read as passing 4.5")
        assertEquals("21.00 : 1", ratioText(21.0))
    }

    @Test
    fun lightnessIsCieLStarAndItsGreyHasTheSame() {
        // Worked out apart: L* 100 white, 0 black, 50.03 #777777, 53.23 pure red.
        assertEquals(100.0, Rgb(1f, 1f, 1f).lightness(), 1e-3)
        assertEquals(0.0, Rgb(0f, 0f, 0f).lightness(), 1e-3)
        assertEquals(50.034, Rgb.parseHex("#777777")!!.lightness(), 1e-2)
        assertEquals(53.233, Rgb.parseHex("#FF0000")!!.lightness(), 1e-2)
        for (hex in listOf("#FF0000", "#3A6EA6", "#F0CB72", "#1A6F60", "#080808")) {
            val c = Rgb.parseHex(hex)!!
            val g = c.grey()
            assertTrue(g.r == g.g && g.g == g.b, "$hex's grey is a grey")
            assertTrue(abs(g.lightness() - c.lightness()) < 0.5, "$hex: L* ${c.lightness()} and its grey's ${g.lightness()}")
        }
    }
}

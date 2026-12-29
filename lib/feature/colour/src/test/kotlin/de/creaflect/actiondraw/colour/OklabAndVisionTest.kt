package de.creaflect.actiondraw.colour

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * OKLab against Ottosson's published numbers, gamut fitting and OKLab mixing, and the colour-blind
 * views against libDaltonLens's matrices worked through apart from this code.
 */
class OklabAndVisionTest {
    private fun hex(s: String) = Rgb.parseHex(s)!!

    @Test
    fun oklabIsOttossons() {
        // Ottosson's reference for sRGB red: L 0.62796, a 0.22486, b 0.12585.
        val red = hex("#FF0000").toOklab()
        assertEquals(0.62796f, red.l, 1e-3f)
        assertEquals(0.22486f, red.a, 1e-3f)
        assertEquals(0.12585f, red.b, 1e-3f)
        val white = hex("#FFFFFF").toOklab()
        assertEquals(1f, white.l, 1e-3f)
        assertEquals(0f, white.chroma, 1e-3f)
        assertEquals(0f, hex("#000000").toOklab().l, 1e-4f)
        for (r in 0..255 step 51) for (g in 0..255 step 51) for (b in 0..255 step 51) {
            val c = Rgb(r / 255f, g / 255f, b / 255f)
            assertEquals(c.hex, assertNotNull(c.toOklab().toRgbOrNull(), "${c.hex} is in sRGB").hex, "round trip of ${c.hex}")
        }
    }

    @Test
    fun aColourOutsideSrgbIsFittedByItsChromaKeepingHueAndLightness() {
        assertNull(Oklab.lch(0.7f, 0.4f, 140f).toRgbOrNull(), "no sRGB green that light is that strong")
        val fitted = fitted(0.7f, 0.4f, 140f).toOklab()
        assertEquals(0.7f, fitted.l, 0.01f, "lightness kept")
        assertEquals(140f, fitted.hue, 1.5f, "hue kept")
        assertTrue(fitted.chroma in 0.1f..0.4f, "chroma lowered until it fits: ${fitted.chroma}")
    }

    @Test
    fun blueAndYellowMixedInOklabKeepTheirColourWhereRgbGoesGrey() {
        val blue = hex("#0000FF")
        val yellow = hex("#FFFF00")
        val middle = mix(blue, yellow, 0.5f)
        val rgbMiddle = Rgb(0.5f, 0.5f, 0.5f)
        assertTrue(middle.toOklab().chroma > rgbMiddle.toOklab().chroma + 0.02f, "the OKLab middle is a colour, not a grey: ${middle.hex}")
        assertEquals((blue.toOklab().l + yellow.toOklab().l) / 2f, middle.toOklab().l, 0.01f, "halfway in lightness")
        assertEquals(blue.hex, mix(blue, yellow, 0f).hex)
        assertEquals(yellow.hex, mix(blue, yellow, 1f).hex)
    }

    @Test
    fun theColourBlindViewsAreLibDaltonLenss() {
        // Worked through apart, with libDaltonLens's matrices and its sRGB transfer.
        assertEquals("#5E5E0D", View.PROTANOPIA.of(hex("#FF0000")).hex, "red to a protanope: a dull olive")
        assertEquals("#F2F200", View.PROTANOPIA.of(hex("#00FF00")).hex)
        assertEquals("#939300", View.DEUTERANOPIA.of(hex("#FF0000")).hex)
        assertEquals("#DBDB29", View.DEUTERANOPIA.of(hex("#00FF00")).hex)
        assertEquals("#FF004E", View.TRITANOPIA.of(hex("#FF0000")).hex, "tritanopia, one side of Brettel's plane")
        assertEquals("#006288", View.TRITANOPIA.of(hex("#0000FF")).hex, "and the other")
        assertEquals("#6262A6", View.DEUTERANOPIA.of(hex("#3A6EA6")).hex)
        // Greys are greys to every eye, and the views change nothing else.
        for (view in View.entries) {
            for (g in listOf("#000000", "#777777", "#FFFFFF")) assertTrue(abs(view.of(hex(g)).red - hex(g).red) <= 1, "$view keeps $g")
        }
        assertEquals("#3A6EA6", View.NORMAL.of(hex("#3A6EA6")).hex)
        assertEquals(hex("#3A6EA6").grey(), View.VALUES.of(hex("#3A6EA6")))
    }

    @Test
    fun theGreysRunFromBlackToWhiteInEvenStepsOfLightness() {
        val g = greys()
        assertEquals(11, g.size)
        assertEquals("#000000", g.first().hex)
        assertEquals("#FFFFFF", g.last().hex)
        g.forEachIndexed { i, c -> assertEquals(i * 10.0, c.lightness(), 0.6, "step $i") }
    }
}

package de.creaflect.actiondraw.colour

import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Paint mixing, APCA and the anomalous views against numbers worked out apart from this code; the
 * gamut mask's geometry; the workbench's tools; and a picture's colours found again.
 */
class PaintApcaAndToolsTest {
    private fun hex(s: String) = Rgb.parseHex(s)!!

    @Test
    fun paintMixesBlueAndYellowToGreenWhereLightMakesGrey() {
        // Worked through apart from this code, with spectral.js's data read out of this file.
        assertEquals("#398F54", mixPaint(hex("#0000FF"), hex("#FFFF00"), 0.5f).hex, "blue and yellow paint: a green")
        assertEquals("#FF424A", mixPaint(hex("#FF0000"), hex("#FFFFFF"), 0.5f).hex)
        assertEquals("#0000FF", mixPaint(hex("#0000FF"), hex("#FFFF00"), 0f).hex, "the ends are the colours themselves")
        assertEquals("#FFFF00", mixPaint(hex("#0000FF"), hex("#FFFF00"), 1f).hex)
        // Every colour, made a reflectance curve and seen again, is itself — each of the seven base curves among them.
        for (c in listOf("#FFFFFF", "#FF0000", "#00FF00", "#0000FF", "#00FFFF", "#FF00FF", "#FFFF00", "#3A6EA6", "#808080")) assertEquals(c, rgbOf(reflectance(hex(c))).hex, "round trip of $c")
    }

    @Test
    fun apcaIsTheDraftsPublishedExamples() {
        assertEquals(106.04, apcaContrast(hex("#000000"), hex("#FFFFFF")), 0.01)
        assertEquals(-107.88, apcaContrast(hex("#FFFFFF"), hex("#000000")), 0.01, "light on dark is negative")
        assertEquals(63.06, apcaContrast(hex("#888888"), hex("#FFFFFF")), 0.01)
        assertEquals(-68.54, apcaContrast(hex("#FFFFFF"), hex("#888888")), 0.01)
        // The grounds above are white or black, where an exponent of the ground counts for nothing; these are not.
        assertEquals(58.15, apcaContrast(hex("#000000"), hex("#AAAAAA")), 0.01)
        assertEquals(-56.24, apcaContrast(hex("#AAAAAA"), hex("#000000")), 0.01)
        assertEquals(91.67, apcaContrast(hex("#112233"), hex("#DDEEFF")), 0.01)
        assertEquals(-93.07, apcaContrast(hex("#DDEEFF"), hex("#112233")), 0.01)
        assertEquals(8.32, apcaContrast(hex("#112233"), hex("#444444")), 0.01, "just above the low clip")
        assertEquals(0.0, apcaContrast(hex("#777777"), hex("#777777")))
        assertEquals(ApcaUse.CONTENT, apcaUseOf(63.06), "63 is enough for content text, not for body text")
        assertEquals(ApcaUse.FLUENT, apcaUseOf(-107.88))
        assertNull(apcaUseOf(10.0))
    }

    @Test
    fun theAnomalousViewsAreMachadosAtTheirSeverity() {
        assertEquals("#6D5F00", View.PROTANOMALY.of(hex("#FF0000"), 1f).hex, "full protanomaly, Machado's matrix")
        assertEquals("#B55500", View.PROTANOMALY.of(hex("#FF0000"), 0.5f).hex, "half way between the matrices at 0.4 and 0.6")
        assertEquals("#FF0000", View.PROTANOMALY.of(hex("#FF0000"), 0f).hex, "none at all: the colour itself")
        assertTrue(View.DEUTERANOMALY.graded && View.TRITANOMALY.graded && !View.PROTANOPIA.graded)
        for (view in listOf(View.PROTANOMALY, View.DEUTERANOMALY, View.TRITANOMALY)) {
            assertTrue(abs(view.of(hex("#808080"), 0.7f).red - 0x80) <= 1, "$view keeps a grey")
        }
    }

    @Test
    fun aMaskShowsWhatLiesInsideItAndFollowsItsHandles() {
        val m = GamutMask(MaskShape.TRIANGLE, 0f, 0f, 0f, 0.5f)
        assertTrue(m.contains(0f, 0f), "its middle")
        assertFalse(m.contains(0.9f, 0.9f), "far outside")
        assertEquals(3, m.corners().size)
        assertEquals(4, GamutMask(MaskShape.DIAMOND).corners().size)
        val (fx, fy) = m.corners().first()
        assertEquals(0f, fx, 1e-5f)
        assertEquals(-0.5f, fy, 1e-5f, "the first corner straight up")
        // The first corner dragged a quarter round and out: turned 90°, larger.
        val turned = m.cornerAt(0.7f, 0f)
        assertEquals(90f, turned.turn, 0.01f)
        assertEquals(0.7f, turned.size, 1e-4f)
        val (tx, ty) = turned.corners().first()
        assertEquals(0.7f, tx, 1e-4f)
        assertEquals(0f, ty, 1e-4f)
        val moved = m.moved(0.3f, 0f)
        assertEquals(0.3f, moved.x, 1e-5f)
        assertEquals(1f, kotlin.math.hypot(m.moved(5f, 0f).x, 0f), 1e-5f, "its middle stays on the wheel")
        // Its colours: corners, middles of its edges, its middle — at the brightness asked for.
        val colours = m.colours(Wheel.LIGHT, 0.8f)
        assertEquals(7, colours.size)
        assertTrue(colours.all { it.v == 0.8f })
        assertEquals(0f, colours.last().s, 1e-5f, "the middle of a mask at the wheel's centre is grey")
        // A colour on the wheel inside or out.
        assertTrue(m.shows(Hsv(0f, 0.3f, 1f), Wheel.LIGHT), "red, a little way out: straight up, inside")
        assertFalse(m.shows(Hsv(180f, 0.9f, 1f), Wheel.LIGHT), "cyan near the rim, below: outside")
    }

    @Test
    fun theToolsGiveVariationsProportionsRampsAndMixes() {
        val base = Hsv(211f, 0.65f, 0.65f)
        val rows = variations(base, Wheel.PAINTER)
        assertEquals(listOf("Shades", "Tints", "Tones", "Neighbours", "Cooler · warmer"), rows.map { it.first })
        assertTrue(rows[0].second.all { it.v < base.v && it.h == base.h }, "shades are darker, the same hue")
        assertTrue(rows[1].second.all { it.v > base.v && it.s < base.s }, "tints are lighter and paler")

        val five = List(5) { Hsv(it * 72f, 1f, 1f) }
        val rule = proportions(five, Proportion.RULE)
        assertEquals(0.6f, rule[0], 1e-6f, "60 to the first")
        assertEquals(0.3f, rule[1], 1e-6f, "30 to the next")
        rule.drop(2).forEach { assertEquals(0.1f / 3, it, 1e-6f, "10 shared by the rest") }
        assertEquals(1f, rule.sum(), 1e-5f)
        assertEquals(0.6f, proportions(five, Proportion.RULE, lead = 2)[2], 1e-6f, "the lead takes 60")
        assertEquals(1f, proportions(five, Proportion.ITTEN).sum(), 1e-5f)
        // Yellow and violet by Itten: violet takes three times yellow's room (light values 9 and 3).
        val yv = proportions(listOf(Hsv(60f, 1f, 1f), Hsv(280f, 1f, 1f)), Proportion.ITTEN)
        assertEquals(3f, yv[1] / yv[0], 0.01f)

        val white = hex("#FFFFFF")
        val ramp = contrastRamp(base, white)
        assertEquals(RAMP_RATIOS, ramp.map { it.first })
        ramp.forEach { (ratio, colour) ->
            val c = assertNotNull(colour, "$ratio reachable on white")
            assertTrue(contrastRatio(c, white) >= ratio, "${c.hex} reaches $ratio: ${contrastRatio(c, white)}")
            assertTrue(contrastRatio(c, white) < ratio + 0.35, "and no more than it must: ${contrastRatio(c, white)} for $ratio")
        }
        assertNull(contrastRamp(base, hex("#777777"), listOf(10.0)).single().second, "10 : 1 is out of reach on mid grey")

        val mixes = limitedMixes(Pigments.ZORN.paints.map { it.second })
        assertEquals(6, mixes.size, "each pair of four paints")
        assertTrue(mixes.all { it.size == 5 })

        val roles = sceneRoles(listOf(hex("#101010"), hex("#F0F0F0"), hex("#FF0000"), hex("#808080")))
        assertEquals("#F0F0F0", roles.sky.hex, "the lightest is the sky")
        assertEquals("#101010", roles.dark.hex, "the darkest the darks")
        assertEquals("#FF0000", roles.accent.hex, "the most colourful the accent")
    }

    @Test
    fun aPicturesColoursAreFoundWithTheDominantFirst() {
        // Half red, then a quarter each of blue and of white with a small green patch: red leads.
        val surface = Surface.makeRasterN32Premul(200, 100)
        val canvas = surface.canvas
        canvas.drawRect(Rect.makeXYWH(0f, 0f, 100f, 100f), Paint().apply { color = 0xFFE03020.toInt() })
        canvas.drawRect(Rect.makeXYWH(100f, 0f, 100f, 50f), Paint().apply { color = 0xFF2040C0.toInt() })
        canvas.drawRect(Rect.makeXYWH(100f, 50f, 100f, 50f), Paint().apply { color = 0xFFF4F4F4.toInt() })
        canvas.drawRect(Rect.makeXYWH(170f, 70f, 20f, 20f), Paint().apply { color = 0xFF20C040.toInt() })
        val grid = PixelGrid.of(surface.makeImageSnapshot())
        val spots = colourSpots(grid, count = 4)
        val found = spots.map { (x, y) -> grid.sample(x, y).hex }
        assertEquals("#E03020", found.first(), "the dominant colour first: $found")
        assertTrue(found.containsAll(listOf("#2040C0", "#F4F4F4", "#20C040")), "and the others, the small green the accent: $found")
        assertEquals(found, colourSpots(grid, count = 4).map { (x, y) -> grid.sample(x, y).hex }, "the same picture, the same palette")
    }
}

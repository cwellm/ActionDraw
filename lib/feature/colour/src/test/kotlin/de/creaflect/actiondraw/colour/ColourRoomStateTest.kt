package de.creaflect.actiondraw.colour

import de.creaflect.actiondraw.FileLib
import de.creaflect.actiondraw.platform.SystemClipboard
import org.junit.After
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * The Colour room's state over a real lib in a temp folder: palettes added and taken away, the
 * wheel's drags, custom colours, hex typed, copying, the checker, and all of it as it was left
 * when the room is made again from the same preferences.
 */
class ColourRoomStateTest {
    private val home: File = Files.createTempDirectory("colour-room").toFile()
    private val copied = mutableListOf<String>()
    private var left = 0
    private val clipboard = object : SystemClipboard by SystemClipboard.None {
        override fun copyText(text: String) {
            copied += text
        }
    }

    private fun state() = ColourRoomState(FileLib(home).preferences, { left++ }, clipboard)

    @After
    fun cleanup() {
        home.deleteRecursively()
    }

    @Test
    fun aNewRoomHasOnePaletteOnThePaintersWheel() {
        val s = state()
        assertEquals(Wheel.PAINTER, s.wheel)
        assertEquals(listOf("A"), s.palettes.map { it.name })
        assertEquals(Rule.ANALOGOUS, s.palette.rule)
        assertEquals("#3A6EA6", s.palette.base.hex)
        assertEquals(5, s.swatches.size)
    }

    @Test
    fun palettesComeUpToFourAndGoAgain() {
        val s = state()
        s.setRule(Rule.MONOCHROMATIC)
        assertTrue(s.addPalette())
        assertEquals(listOf("A", "B"), s.palettes.map { it.name })
        assertEquals(1, s.active, "the new palette is the one the wheel works on")
        assertEquals(Rule.MONOCHROMATIC, s.palette.rule, "with the same harmony")
        // From the colour across the painter's wheel from A's base: orange-ish from the blue.
        val across = Wheel.PAINTER.hueAt(Wheel.PAINTER.angleOf(s.palettes[0].base.h) + 180f)
        assertEquals(across, s.palette.base.h, 0.01f)
        assertTrue(s.addPalette())
        assertTrue(s.addPalette())
        assertFalse(s.addPalette(), "four at most")
        assertEquals(4, s.palettes.size)

        s.choose(1)
        s.removePalette(1)
        assertEquals(listOf("A", "C", "D"), s.palettes.map { it.name }, "letters are kept")
        assertEquals("C", s.palette.name, "the one after it is chosen")
        s.choose(2)
        s.removePalette(0)
        assertEquals("D", s.palette.name, "the chosen one stays chosen")
        assertTrue(s.addPalette())
        assertEquals("A", s.palette.name, "a freed letter comes back")
        s.removePalette(0)
        s.removePalette(0)
        s.removePalette(0)
        assertEquals(1, s.palettes.size, "the last palette stays")
    }

    @Test
    fun draggingAMarkerTurnsTheWholeHarmonyAndInCustomJustTheOne() {
        val s = state()
        s.useWheel(Wheel.LIGHT)
        s.setKeyHex("#FF0000")
        s.setRule(Rule.TRIAD)
        assertEquals(listOf(0f, 120f, 240f), s.swatches.map { it.colour.h })
        // The second marker dragged a quarter round: the triad turns with it, and takes its saturation.
        s.drag(1, 210f, 0.5f)
        assertEquals(listOf(90f, 210f, 330f), s.swatches.map { it.colour.h })
        assertEquals(0.5f, s.palette.base.s)

        s.setRule(Rule.CUSTOM)
        assertEquals(listOf(90f, 210f, 330f), s.swatches.map { it.colour.h }, "into custom, the colours stay")
        s.drag(2, 0f, 1f)
        assertEquals(listOf(90f, 210f, 0f), s.swatches.map { it.colour.h }, "one colour moved")
        assertEquals(2, s.palette.chosen, "and it is the one chosen")
        s.setBrightness(0.3f)
        assertEquals(0.3f, s.swatches[2].colour.v, "the slider works on the colour chosen")
        assertEquals(1f, s.swatches[0].colour.v, "and on no other: red's brightness, as it was")
        assertTrue(s.addColour())
        assertEquals(4, s.swatches.size)
        assertTrue(s.removeColour())
        assertTrue(s.removeColour())
        assertFalse(s.removeColour(), "two stay at least")
    }

    @Test
    fun aMonochromaticTintDraggedOutwardTakesTheBaseWithIt() {
        val s = state()
        s.setRule(Rule.MONOCHROMATIC)
        // The lightest tint sits at 0.3 of the base's saturation: dragged out to 0.3, the base is full.
        s.drag(4, Wheel.PAINTER.angleOf(s.palette.base.h), 0.3f)
        assertEquals(1f, s.palette.base.s, 1e-4f)
    }

    @Test
    fun hexTypedIsTakenWholeAndAGreyKeepsItsHue() {
        val s = state()
        val hue = s.palette.base.h
        assertFalse(s.setKeyHex("#3A6"), "the short form only on Enter")
        assertTrue(s.setKeyHex("#3A6", short = true))
        assertEquals("#33AA66", s.palette.base.hex)
        assertFalse(s.setKeyHex("blue"))
        s.setKeyHex("#3A6EA6")
        assertTrue(s.setKeyHex("#808080"))
        assertEquals("#808080", s.palette.base.hex)
        assertEquals(hue, s.palette.base.h, 0.5f, "a grey keeps the hue it had")
    }

    @Test
    fun aSwatchsHexAndAPalettesHexesGoToTheClipboard() {
        val s = state()
        s.setRule(Rule.COMPLEMENTARY)
        val colours = s.swatches.map { it.colour.toRgb() }
        s.copy(colours[0])
        assertEquals("#3A6EA6", copied.last())
        assertEquals("Copied #3A6EA6", s.notice)
        s.copyRgb(colours[0])
        assertEquals("rgb(58, 110, 166)", copied.last())
        s.copyPalette(0)
        assertEquals(colours.joinToString("\n") { it.hex }, copied.last(), "one per line")
    }

    @Test
    fun theCheckerTakesHexSwapsAndPairs() {
        val s = state()
        assertTrue(s.useAsTextHex("#767676"))
        assertTrue(s.useAsBackgroundHex("#FFFFFF"))
        assertEquals(4.5422, s.ratio, 1e-4)
        assertFalse(s.useAsTextHex("#12"), "not a colour: nothing changes")
        assertEquals("#767676", s.text.hex)
        s.swap()
        assertEquals("#FFFFFF", s.text.hex)
        assertEquals("#767676", s.background.hex)
        s.check(Rgb.parseHex("#000000")!!, Rgb.parseHex("#FFFFFF")!!)
        assertEquals(21.0, s.ratio, 1e-9)
    }

    @Test
    fun theRoomIsAsItWasLeftWhenItIsMadeAgain() {
        val s = state()
        s.useWheel(Wheel.LIGHT)
        s.setRule(Rule.SPLIT_COMPLEMENTARY)
        s.setSpread(42f)
        s.settle()
        s.addPalette()
        s.setRule(Rule.CUSTOM)
        s.drag(1, 77f, 0.4f)
        s.settle()
        s.toggleValues()
        s.useAsTextHex("#ABCDEF")
        s.useAsBackgroundHex("#102030")
        s.choose(0)
        s.leave()
        assertEquals(1, left, "leaving goes where the host says")

        val again = state()
        assertEquals(Wheel.LIGHT, again.wheel)
        assertEquals(listOf(Rule.SPLIT_COMPLEMENTARY, Rule.CUSTOM), again.palettes.map { it.rule })
        assertEquals(42f, again.palettes[0].spread)
        assertEquals(s.palettes[1].custom, again.palettes[1].custom, "custom colours, as they were")
        assertEquals(1, again.palettes[1].chosen)
        assertEquals(0, again.active)
        assertTrue(again.values)
        assertEquals("#ABCDEF", again.text.hex)
        assertEquals("#102030", again.background.hex)
        assertEquals(s.palettes.map { it.swatches(s.wheel).map { sw -> sw.colour.hex } }, again.palettes.map { it.swatches(again.wheel).map { sw -> sw.colour.hex } })
    }

    @Test
    fun whatCannotBeReadIsAFreshRoom() {
        FileLib(home).preferences.setColourRoomJson("{not json")
        val s = state()
        assertEquals(1, s.palettes.size)
        assertNotEquals(Wheel.LIGHT, s.wheel)
    }
}

package de.creaflect.actiondraw.colour

import de.creaflect.actiondraw.FileLib
import de.creaflect.actiondraw.board.BoardRef
import de.creaflect.actiondraw.board.BoardSource
import de.creaflect.actiondraw.platform.FileDialogs
import de.creaflect.actiondraw.platform.SystemClipboard
import org.junit.After
import java.io.File
import java.nio.file.Files
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The Colour room's state over a real lib in a temp folder: palettes added, copied, folded, grown
 * and taken away, made from pasted text; the wheel's drags, custom colours locked together, hex
 * typed; generating and changing a palette whole; copying, saving and pinning; the checker; and
 * all of it as it was left when the room is made again from the same preferences.
 */
class ColourRoomStateTest {
    private val root: File = Files.createTempDirectory("colour-room").toFile()
    private val home = File(root, "home")
    private val board = File(root, "Buch").apply { mkdirs() }
    private val copied = mutableListOf<String>()
    private val pinned = mutableListOf<Pair<File, List<File>>>()
    private var saveTo: File? = null
    private var left = 0
    private val clipboard = object : SystemClipboard by SystemClipboard.None {
        override fun copyText(text: String) {
            copied += text
        }
    }
    private val dialogs = object : FileDialogs by FileDialogs.None {
        override fun chooseSaveFile(suggested: String, start: File?): File? = saveTo
    }
    private val boards = object : BoardSource {
        override fun available() = listOf(BoardRef("Buch", board))
        override fun pictures(dir: File) = emptyList<File>()
        override fun pin(dir: File, pictures: List<File>): String {
            pinned += dir to pictures
            return "Pinned to Buch."
        }
    }

    private fun state(seed: Int = 7) = ColourRoomState(FileLib(home), { left++ }, clipboard, dialogs, boards, Random(seed))

    @After
    fun cleanup() {
        root.deleteRecursively()
    }

    @Test
    fun aNewRoomHasOnePaletteOnThePaintersWheel() {
        val s = state()
        assertEquals(Wheel.PAINTER, s.wheel)
        assertEquals(View.NORMAL, s.view)
        assertEquals(listOf("A"), s.palettes.map { it.name })
        assertEquals(Rule.ANALOGOUS, s.palette.rule)
        assertEquals("#3A6EA6", s.palette.base.hex)
        assertEquals(5, s.swatches.size)
    }

    @Test
    fun palettesComeUpToEightAreCopiedAndGoAgain() {
        val s = state()
        s.setRule(Rule.MONOCHROMATIC)
        assertTrue(s.addPalette())
        assertEquals(listOf("A", "B"), s.palettes.map { it.name })
        assertEquals(1, s.active, "the new palette is the one the wheel works on")
        assertEquals(Rule.MONOCHROMATIC, s.palette.rule, "with the same harmony")
        // From the colour across the painter's wheel from A's base.
        assertEquals(Wheel.PAINTER.hueAt(Wheel.PAINTER.angleOf(s.palettes[0].base.h) + 180f), s.palette.base.h, 0.01f)
        assertTrue(s.duplicate(0))
        assertEquals(listOf("A", "C", "B"), s.palettes.map { it.name }, "a copy right below its original")
        assertEquals(s.palettes[0].base, s.palettes[1].base)
        assertEquals(1, s.active)
        repeat(5) { assertTrue(s.addPalette()) }
        assertFalse(s.addPalette(), "eight at most")
        assertFalse(s.duplicate(0))
        assertEquals(8, s.palettes.size)

        s.choose(1)
        s.removePalette(1)
        assertEquals("B", s.palette.name, "the one after it is chosen")
        repeat(10) { s.removePalette(0) }
        assertEquals(1, s.palettes.size, "the last palette stays")
    }

    @Test
    fun aPaletteFoldsAndItsSwatchesGrowWithinBounds() {
        val s = state()
        s.toggleFolded(0)
        assertTrue(s.palette.folded)
        s.toggleFolded(0)
        assertFalse(s.palette.folded)
        s.setHeight(0, 120f)
        assertEquals(120f, s.palette.height)
        s.setHeight(0, 5f)
        assertEquals(SWATCH_HEIGHTS.start, s.palette.height, "never thinner than its least")
        s.setHeight(0, 9000f)
        assertEquals(SWATCH_HEIGHTS.endInclusive, s.palette.height, "nor taller than its most")
        s.resizeChecker(9000f)
        assertEquals(ColourRoomState.CHECKER_WIDTHS.endInclusive, s.checkerWidth)
    }

    @Test
    fun hexCodesInAnyTextMakeAPalette() {
        val s = state()
        assertTrue(s.paletteFrom("Brand: #3A6EA6, then 12aa34 (accent); #36A for links. Not a colour: deface, 1234567."))
        assertEquals(Rule.CUSTOM, s.palette.rule)
        assertEquals(listOf("#3A6EA6", "#12AA34", "#3366AA"), s.swatches.map { it.colour.hex })
        assertTrue(s.paletteFrom("just #FF0000"))
        assertEquals(Rule.ANALOGOUS, s.palette.rule, "one code: a harmony from it")
        assertEquals("#FF0000", s.palette.base.hex)
        assertFalse(s.paletteFrom("no colours here"))
        assertEquals("No hex codes in that text", s.notice)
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
        assertEquals(listOf(90f, 210f, 330f), s.swatches.map { it.colour.h.roundTo() })
        assertEquals(0.5f, s.palette.base.s, 1e-4f)

        s.setRule(Rule.CUSTOM)
        assertEquals(listOf(90f, 210f, 330f), s.swatches.map { it.colour.h.roundTo() }, "into custom, the colours stay")
        s.drag(2, 0f, 1f)
        assertEquals(listOf(90f, 210f, 0f), s.swatches.map { it.colour.h.roundTo() }, "one colour moved")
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
    fun lockedTogetherOneCustomColourDraggedTakesTheOthersAlong() {
        val s = state()
        s.useWheel(Wheel.LIGHT)
        s.setKeyHex("#FF0000")
        s.setRule(Rule.TRIAD)
        s.setRule(Rule.CUSTOM)
        s.drag(0, 0f, 0.8f)
        s.drag(1, 120f, 0.4f)
        s.toggleLinked()
        assertTrue(s.palette.linked)
        // The first colour turned 30° and taken half way in: the others turn 30° and halve too.
        s.drag(0, 30f, 0.4f)
        assertEquals(listOf(30f, 150f, 270f), s.swatches.map { it.colour.h.roundTo() })
        assertEquals(listOf(0.4f, 0.2f, 0.5f), s.swatches.map { (it.colour.s * 100).toInt() / 100f })
        s.toggleLinked()
        s.drag(0, 60f, 0.4f)
        assertEquals(listOf(60f, 150f, 270f), s.swatches.map { it.colour.h.roundTo() }, "unlocked, one moves alone")
    }

    @Test
    fun aMonochromaticTintDraggedOutwardTakesTheBaseWithIt() {
        val s = state()
        s.setRule(Rule.MONOCHROMATIC)
        // The lightest tint sits at 0.3 of the base's saturation: dragged out to 0.3, the base is full.
        s.drag(4, Wheel.PAINTER.angleOf(s.palette.base.h), 0.3f)
        assertEquals(1f, s.palette.base.s, 1e-3f)
    }

    @Test
    fun aGradientsEndsMoveAloneAndItsMiddleMovesBoth() {
        val s = state()
        s.useWheel(Wheel.LIGHT)
        s.setKeyHex("#0000FF")
        s.setRule(Rule.GRADIENT)
        assertTrue(s.setEndHex("#FFFF00"))
        assertEquals(listOf("#0000FF", "#FFFF00"), listOf(s.swatches.first().colour.hex, s.swatches.last().colour.hex))
        s.drag(4, 0f, 1f)
        assertEquals("#FF0000", s.swatches.last().colour.hex, "the end moved")
        assertEquals("#0000FF", s.swatches.first().colour.hex, "the start stayed")
        s.setSteps(7)
        assertEquals(7, s.swatches.size)
        s.setSteps(99)
        assertEquals(9, s.swatches.size, "nine at most")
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
    fun generatingGivesAHarmonyANewBaseAndKeepsACustomPalettesKeptColours() {
        val s = state(seed = 3)
        val before = s.palette.base
        s.generate()
        assertEquals(Rule.ANALOGOUS, s.palette.rule, "the harmony kept")
        assertNotEquals(before, s.palette.base, "a new base")
        assertEquals(5, s.swatches.size)

        s.setRule(Rule.CUSTOM)
        s.addColour()
        val colours = s.palette.custom
        s.toggleKeep(1)
        s.toggleKeep(4)
        s.generate()
        val after = s.palette.custom
        assertEquals(colours.size, after.size)
        assertEquals(colours[1], after[1], "kept")
        assertEquals(colours[4], after[4], "kept")
        assertEquals(4, (0 until after.size).count { it != 1 && it != 4 && after[it] != colours[it] }, "the other four drawn anew")
        s.toggleKeep(1)
        assertEquals(setOf(4), s.palette.keep)
    }

    @Test
    fun aPaletteIsChangedWholeFromWhereTheChangeBegan() {
        val s = state()
        s.useWheel(Wheel.LIGHT)
        s.setKeyHex("#FF0000")
        s.setRule(Rule.TRIAD)
        s.adjust(10f, 0f, 0f, 0f)
        s.adjust(30f, 0f, 0f, 0f)
        assertEquals(listOf(30f, 150f, 270f), s.swatches.map { it.colour.h.roundTo() }, "30° from where it began, not 40")
        s.endAdjust()
        s.adjust(30f, 0f, -0.5f, 0f)
        s.endAdjust()
        assertEquals(listOf(60f, 180f, 300f), s.swatches.map { it.colour.h.roundTo() }, "the next change starts from there")
        assertEquals(0.5f, s.palette.base.v, 1e-4f, "half as bright")
        s.adjust(0f, 0f, 0f, 1f)
        s.endAdjust()
        // Fully warm: the base hue drawn half way towards orange (30°), the shortest way round.
        assertEquals(45f, s.palette.base.h, 0.5f)
        s.setRule(Rule.CUSTOM)
        s.adjust(0f, -1f, 0f, 0f)
        s.endAdjust()
        assertTrue(s.palette.custom.all { it.s == 0f }, "a custom palette changes colour by colour")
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
    fun aPaletteIsSavedInEveryFormatAndPinnedToABoard() {
        val s = state()
        s.addPalette()
        for (format in PaletteFormat.entries) {
            saveTo = File(root, "out/palette.${format.extension}")
            assertTrue(s.export(format, 0), format.name)
            assertEquals(encode(format, s.named(0)).toList(), saveTo!!.readBytes().toList(), "$format written as encoded")
        }
        saveTo = File(root, "out/all.gpl")
        assertTrue(s.export(PaletteFormat.GPL))
        assertTrue(saveTo!!.readText().contains("Palette B"), "both palettes")
        saveTo = null
        assertFalse(s.export(PaletteFormat.ASE, 0), "the dialog cancelled")

        assertTrue(s.pinTo(0, board))
        val (dir, files) = pinned.single()
        assertEquals(board, dir)
        assertEquals("Palette A.png", files.single().name)
        assertTrue(files.single().isFile && files.single().parentFile == board, "written into the board's folder")
        assertEquals("Pinned to Buch.", s.notice)
    }

    @Test
    fun theCheckerTakesHexSwapsAndPairs() {
        val s = state()
        assertTrue(s.useAsTextHex("#767676"))
        assertTrue(s.useAsBackgroundHex("#FFFFFF"))
        assertEquals(4.5422, s.ratio, 1e-4)
        assertFalse(s.useAsTextHex("#12"), "not a colour: nothing changes")
        assertEquals("#767676", s.text.hex)
        assertEquals(listOf("#FFFFFF", "#767676"), s.recentChecks.map { it.hex }, "the picker's recent colours")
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
        s.toggleEven()
        s.setHeight(0, 90f)
        s.settle()
        s.addPalette()
        s.setRule(Rule.CUSTOM)
        s.drag(1, 77f, 0.4f)
        s.toggleLinked()
        s.toggleKeep(0)
        s.settle()
        s.addPalette()
        s.setRule(Rule.GRADIENT)
        s.setEndHex("#FFCC00")
        s.setSteps(8)
        s.toggleFolded(2)
        s.useView(View.DEUTERANOPIA)
        s.useAsTextHex("#ABCDEF")
        s.useAsBackgroundHex("#102030")
        s.resizeChecker(400f)
        s.choose(0)
        s.leave()
        assertEquals(1, left, "leaving goes where the host says")

        val again = state()
        assertEquals(Wheel.LIGHT, again.wheel)
        assertEquals(listOf(Rule.SPLIT_COMPLEMENTARY, Rule.CUSTOM, Rule.GRADIENT), again.palettes.map { it.rule })
        assertEquals(s.palettes, again.palettes, "every palette as it was: spread, even, height, custom, lock, kept, end, steps, fold")
        assertEquals(0, again.active)
        assertEquals(View.DEUTERANOPIA, again.view)
        assertEquals("#ABCDEF", again.text.hex)
        assertEquals("#102030", again.background.hex)
        assertEquals(400f, again.checkerWidth)
    }

    @Test
    fun whatCannotBeReadIsAFreshRoomAndTheOldValuesSwitchIsAView() {
        FileLib(home).preferences.setColourRoomJson("{not json")
        val fresh = state()
        assertEquals(1, fresh.palettes.size)
        assertNull(fresh.notice)
        FileLib(home).preferences.setColourRoomJson("""{"wheel":"LIGHT","values":true,"palettes":[{"name":"A","rule":"TRIAD","base":{"h":0,"s":1,"v":1}}]}""")
        val old = state()
        assertEquals(View.VALUES, old.view, "as M12's first version kept it")
        assertEquals(Rule.TRIAD, old.palette.rule)
    }

    private fun Float.roundTo(): Float = Math.round(this * 10) / 10f
}

package de.creaflect.actiondraw.colour

import androidx.compose.ui.input.key.Key
import de.creaflect.actiondraw.FileLib
import de.creaflect.actiondraw.Room
import de.creaflect.actiondraw.colour.ui.handleColourKey
import de.creaflect.actiondraw.handoff.Handed
import de.creaflect.actiondraw.platform.FileDialogs
import org.junit.After
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The room's third round over a real lib: the gamut mask, palettes taken from pictures — chosen,
 * handed over, or a page that is no file — their markers moved, undo and redo, the library, the
 * workbench's palettes, and all of it as it was left.
 */
class ColourWorkbenchStateTest {
    private val root: File = Files.createTempDirectory("colour-bench").toFile()
    private val home = File(root, "home")
    private var chosen: File? = null
    private val dialogs = object : FileDialogs by FileDialogs.None {
        override fun chooseFile(start: File?, title: String, description: String, accepts: (File) -> Boolean): File? = chosen?.takeIf(accepts)
    }

    private fun state() = ColourRoomState(FileLib(home), {}, dialogs = dialogs, random = Random(9))

    @After
    fun cleanup() {
        root.deleteRecursively()
    }

    /** A picture: its left half orange, its right quarter blue at the top and white below. */
    private fun pngBytes(): ByteArray {
        val image = BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply {
            paint = java.awt.Color(0xE0, 0x78, 0x2F)
            fillRect(0, 0, 100, 100)
            paint = java.awt.Color(0x24, 0x40, 0xC0)
            fillRect(100, 0, 100, 50)
            paint = java.awt.Color(0xF4, 0xF4, 0xF4)
            fillRect(100, 50, 100, 50)
            dispose()
        }
        return ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
    }

    private fun picture(name: String = "dusk"): File = File(root, "$name.png").apply { writeBytes(pngBytes()) }

    @Test
    fun theMaskIsLaidMovedTurnedAndMadeAPalette() {
        val s = state()
        assertNull(s.mask)
        s.toggleMask()
        val laid = assertNotNull(s.mask)
        s.moveMask(0.1f, 0f)
        assertEquals(laid.x + 0.1f, s.mask!!.x, 1e-5f)
        s.maskCornerTo(s.mask!!.x + 0.5f, s.mask!!.y)
        assertEquals(90f, s.mask!!.turn, 0.01f)
        s.useMaskShape(MaskShape.DIAMOND)
        assertEquals(MaskShape.DIAMOND, s.mask!!.shape)
        assertTrue(s.paletteFromMask())
        assertEquals(Rule.CUSTOM, s.palette.rule)
        assertEquals(9, s.palette.custom.size, "a diamond: four corners, four middles of its edges, its middle")
        s.toggleMask()
        assertNull(s.mask)
        assertFalse(s.paletteFromMask())
    }

    @Test
    fun aPicturesColoursBecomeAPaletteWithMarkersToMove() {
        val s = state()
        val file = picture()
        assertTrue(s.paletteFromPicture(file))
        val p = s.palette
        assertEquals(Rule.CUSTOM, p.rule)
        assertEquals(file.absolutePath, p.picture)
        assertEquals(p.custom.size, p.points.size)
        val hexes = p.custom.map { it.hex }
        assertEquals("#E0782F", hexes.first(), "the dominant colour first: $hexes")
        assertTrue(hexes.containsAll(listOf("#2440C0", "#F4F4F4")), "and the others: $hexes")
        // The orange marker moved into the blue: it takes the blue.
        s.movePoint(s.active, 0, 0.9f, 0.2f)
        assertEquals("#2440C0", s.palette.custom[0].hex)
        assertEquals(0.9f to 0.2f, s.palette.points[0])
        assertEquals(0, s.palette.chosen)
        s.settle()

        // From the dialog too; the hand-off takes a file and a page alike.
        chosen = picture("other")
        assertTrue(s.chooseAPicture())
        assertEquals(File(root, "other.png").absolutePath, s.palette.picture)
        assertEquals(Room.COLOUR, s.room)
        assertEquals("Its colours", s.offer(Handed.Picture(file)))
        s.take(Handed.Picture(file))
        assertEquals(4, s.palettes.size)
        s.take(Handed.Drawn("page") { pngBytes() })
        assertEquals(5, s.palettes.size)
        assertNull(s.palette.picture, "a page that is no file has nothing to keep markers on")
        assertTrue(s.palette.custom.isNotEmpty())

        // Into another harmony, the picture is let go.
        s.choose(1)
        assertNotNull(s.palette.picture)
        s.setRule(Rule.TRIAD)
        assertNull(s.palette.picture)
    }

    @Test
    fun changesAreUndoneAndRedoneButLookingIsNot() {
        val s = state()
        assertFalse(s.canUndo)
        val start = s.palette.base
        s.setKeyHex("#FF0000")
        s.setRule(Rule.TRIAD)
        s.useView(View.VALUES)
        s.addPalette()
        assertTrue(s.canUndo)
        assertTrue(s.undo())
        assertEquals(1, s.palettes.size, "the palette added, taken back")
        assertEquals(Rule.TRIAD, s.palette.rule)
        assertEquals(View.VALUES, s.view, "how the room is looked at is no step of its own")
        assertTrue(s.undo())
        assertEquals(Rule.ANALOGOUS, s.palette.rule)
        assertTrue(s.undo())
        assertEquals(start, s.palette.base)
        assertFalse(s.undo(), "nothing before the start")
        assertTrue(s.canRedo)
        assertTrue(s.redo())
        assertEquals("#FF0000", s.palette.base.hex)
        assertTrue(s.redo())
        assertTrue(s.redo())
        assertEquals(2, s.palettes.size)
        assertFalse(s.redo())
        // A new change after an undo drops what could have been redone.
        s.undo()
        s.setKeyHex("#00FF00")
        assertFalse(s.canRedo)
        // A drag is one step, however many moves it made.
        s.drag(0, 10f, 0.5f)
        s.drag(0, 20f, 0.5f)
        s.drag(0, 30f, 0.5f)
        s.settle()
        val dragged = s.palette.base
        s.undo()
        assertNotEquals(dragged, s.palette.base)
        assertEquals("#00FF00", s.palette.base.hex, "the whole drag undone at once")
    }

    @Test
    fun ctrlZUndoesAndCtrlYOrCtrlShiftZRedoes() {
        val s = state()
        s.setKeyHex("#FF0000")
        assertTrue(handleColourKey(Key.Z, s, ctrl = true))
        assertEquals("#3A6EA6", s.palette.base.hex)
        assertTrue(handleColourKey(Key.Y, s, ctrl = true))
        assertEquals("#FF0000", s.palette.base.hex)
        handleColourKey(Key.Z, s, ctrl = true)
        assertTrue(handleColourKey(Key.Z, s, ctrl = true, shift = true))
        assertEquals("#FF0000", s.palette.base.hex, "Ctrl+Shift+Z redoes too")
        assertFalse(handleColourKey(Key.A, s, ctrl = true), "other Ctrl keys are not the room's")
    }

    @Test
    fun theLibraryKeepsPalettesAcrossRuns() {
        val s = state()
        s.setRule(Rule.SQUARE)
        s.keepInLibrary(0)
        assertEquals(1, s.library.size)
        assertTrue(s.library[0].name.startsWith("Palette A · Square · "), s.library[0].name)
        s.renameInLibrary(0, "Winter coat")
        val again = state()
        assertEquals("Winter coat", again.library.single().name)
        assertEquals(Rule.SQUARE, again.library.single().palette.rule)
        assertTrue(again.takeFromLibrary(0))
        assertEquals(2, again.palettes.size)
        assertEquals(Rule.SQUARE, again.palette.rule)
        assertEquals("B", again.palette.name, "taken out under the next letter")
        again.removeFromLibrary(0)
        assertTrue(state().library.isEmpty())
    }

    @Test
    fun theWorkbenchMakesPalettesOfWhatItShows() {
        val s = state()
        s.useMixFrom(Rgb.parseHex("#0000FF"))
        s.useMixTo(Rgb.parseHex("#FFFF00"))
        val (light, paint) = s.mixes()
        assertEquals(ColourRoomState.MIX_STEPS, light.size)
        assertEquals("#808080", light[3].hex, "light: grey in the middle")
        assertEquals(mixPaint(Rgb.parseHex("#0000FF")!!, Rgb.parseHex("#FFFF00")!!, 0.5f).hex, paint[3].hex, "paint: its mix")
        assertTrue(s.paletteFromMixes())
        assertEquals(paint.map { it.hex }, s.palette.custom.map { it.hex })

        s.useAsBackground(Rgb(1f, 1f, 1f))
        assertTrue(s.paletteFromRamp())
        assertEquals(RAMP_RATIOS.size, s.palette.custom.size)

        s.usePigments(Pigments.ZORN)
        assertTrue(s.paletteFromPaints())
        assertEquals(4 + 6, s.palette.custom.size, "four paints and the half-and-half of each pair")

        val before = s.palette.key
        s.useAsKey(variations(before, s.wheel)[0].second[2])
        assertNotEquals(before, s.palette.key, "a variation taken as the key colour")
    }

    @Test
    fun theThirdRoundIsAsItWasLeft() {
        val s = state()
        s.toggleMask()
        s.maskCornerTo(0.4f, 0.1f)
        s.settle()
        s.paletteFromPicture(picture())
        s.useView(View.TRITANOMALY)
        s.useSeverity(0.3f)
        s.settle()
        s.useTool(Tool.PROPORTIONS)
        s.useProportion(Proportion.ITTEN)
        s.leadWith(2)
        s.usePigments(Pigments.EARTH)
        s.usePairFilter(ContrastLevel.AAA_NORMAL)
        s.useMixFrom(Rgb.parseHex("#123456"))
        s.keepInLibrary(0)

        val again = state()
        assertEquals(s.mask, again.mask)
        assertEquals(s.palettes, again.palettes, "the picture palette with its picture and its markers")
        assertEquals(View.TRITANOMALY, again.view)
        assertEquals(0.3f, again.severity, 1e-6f)
        assertEquals(Tool.PROPORTIONS, again.tool)
        assertEquals(Proportion.ITTEN, again.proportion)
        assertEquals(2, again.proportionLead)
        assertEquals(Pigments.EARTH, again.pigments)
        assertEquals(ContrastLevel.AAA_NORMAL, again.pairFilter)
        assertEquals("#123456", again.mixFrom?.hex)
        assertEquals(1, again.library.size)
        assertNotNull(again.gridOf(again.palette), "the picture read again from its file")
    }
}

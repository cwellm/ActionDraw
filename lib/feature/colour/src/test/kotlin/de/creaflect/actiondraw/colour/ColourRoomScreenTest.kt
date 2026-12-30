package de.creaflect.actiondraw.colour

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import de.creaflect.actiondraw.FileLib
import de.creaflect.actiondraw.Room
import de.creaflect.actiondraw.colour.ui.ColourRoomScreen
import de.creaflect.actiondraw.colour.ui.markerAt
import de.creaflect.actiondraw.platform.SystemClipboard
import de.creaflect.actiondraw.ui.AtelierTheme
import de.creaflect.actiondraw.ui.RoomTheme
import org.junit.After
import org.junit.Test
import java.io.File
import java.nio.file.Files
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * The Colour room on screen at the size the app opens at: everything shown at once, nothing cut
 * off, and what a click, a drag, a key or a typed hex does — on the wheel, the harmonies, the
 * palettes, their edges and menus, and the checker.
 */
@OptIn(ExperimentalTestApi::class)
class ColourRoomScreenTest {
    private val home: File = Files.createTempDirectory("colour-screen").toFile()
    private val copied = mutableListOf<String>()
    private val clipboard = object : SystemClipboard by SystemClipboard.None {
        override fun copyText(text: String) {
            copied += text
        }
    }

    @After
    fun cleanup() {
        home.deleteRecursively()
    }

    private fun state() = ColourRoomState(FileLib(home), {}, clipboard, random = Random(5))

    /** The room in a window [width] × [height] dp — the main window's content as it opens, by default. */
    private fun room(width: Int = 1120, height: Int = 760, block: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width = width, height = height) { block() }

    private fun ComposeUiTest.show(state: ColourRoomState) {
        // In the app's own theme, its fonts and Material's type: what fits here fits in the app.
        setContent { AtelierTheme { RoomTheme(Room.COLOUR) { ColourRoomScreen(state, onHome = {}) } } }
        waitForIdle()
    }

    /** [tag]'s node is on screen whole: none of it scrolled or clipped away. */
    private fun ComposeUiTest.assertWhole(tag: String) {
        val node = onNodeWithTag(tag, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode()
        val shown = node.boundsInRoot
        assertTrue(
            abs(shown.height - node.size.height) < 1f && abs(shown.width - node.size.width) < 1f,
            "$tag is cut: ${node.size} laid out, $shown shown",
        )
    }

    /** A drag on [tag] by [dx], [dy] pixels in mouse-sized steps, as a hand moves. */
    private fun ComposeUiTest.drag(tag: String, dx: Float, dy: Float) {
        // Inside a palette's clickable card a handle's semantics are merged into the card's.
        onNodeWithTag(tag, useUnmergedTree = true).performMouseInput {
            val from = center
            moveTo(from)
            press()
            val steps = 40
            for (i in 1..steps) moveTo(from + Offset(dx * i / steps, dy * i / steps))
            release()
        }
        waitForIdle()
    }

    @Test
    fun everythingIsOnOneScreenAtTheSizeTheAppOpensAt() = room {
        val s = state()
        s.setRule(Rule.DOUBLE_SPLIT_COMPLEMENTARY)
        s.addPalette()
        show(s)
        assertWhole("colour-wheel")
        assertWhole("colour-brightness")
        assertWhole("colour-even")
        Rule.entries.forEach { assertWhole("colour-rule-${it.name}") }
        s.palettes.forEachIndexed { i, p -> p.swatches(s.wheel).indices.forEach { j -> assertWhole("colour-swatch-$i-$j") } }
        assertWhole("colour-adjust")
        assertWhole("colour-ratio")
        ContrastLevel.entries.forEach { assertWhole("colour-level-${it.name}") }
        assertWhole("colour-text-grey-10")
        assertWhole("colour-value")
        assertWhole("colour-pair-4-4")
        // Every colour's hex is there to read (the base's also in its field, hence "at least once").
        s.palettes.flatMap { it.swatches(s.wheel) }.forEach { sw ->
            assertTrue(onAllNodesWithText(sw.colour.hex, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(), "${sw.colour.hex} is shown")
        }
    }

    @Test
    fun noTextIsCutOffAtTheBottom() = room {
        val s = state()
        s.addPalette()
        s.setRule(Rule.CUSTOM)
        s.addPalette()
        s.setRule(Rule.GRADIENT)
        show(s)
        val texts = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(texts.size > 40, "the room's texts: ${texts.size}")
        val cut = texts.mapNotNull { node ->
            val results = ArrayList<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            results.firstOrNull()?.takeIf { it.didOverflowHeight }?.layoutInput?.text?.text
        }
        assertTrue(cut.isEmpty(), "cut off at the bottom: $cut")
    }

    @Test
    fun aClickOnASwatchCopiesItsHex() = room {
        val s = state()
        show(s)
        val hex = s.swatches[3].colour.hex
        // The notice is said for a moment: hold the clock to see it, then let it go.
        mainClock.autoAdvance = false
        onNodeWithTag("colour-swatch-0-3").performClick()
        mainClock.advanceTimeBy(100)
        assertEquals(hex, copied.last())
        onNodeWithTag("colour-notice").assertIsDisplayed()
        mainClock.advanceTimeBy(3000)
        onNodeWithTag("colour-notice").assertDoesNotExist()
        mainClock.autoAdvance = true
        onNodeWithTag("colour-copy-palette-0").performClick()
        assertEquals(s.swatches.joinToString("\n") { it.colour.hex }, copied.last())
    }

    @Test
    fun aHarmonyIsTakenWithAClickAndAPaletteAddedBelow() = room {
        val s = state()
        show(s)
        onNodeWithTag("colour-rule-TRIAD").performClick()
        waitForIdle()
        assertEquals(Rule.TRIAD, s.palette.rule)
        assertEquals(3, s.swatches.size)
        onNodeWithTag("colour-swatch-0-2").assertIsDisplayed()
        onNodeWithTag("colour-add-palette").performClick()
        waitForIdle()
        assertEquals(2, s.palettes.size)
        onNodeWithTag("colour-palette-1").assertIsDisplayed()
        onNodeWithTag("colour-swatch-1-2").assertIsDisplayed()
        // On its header, beside its name: the middle of a palette is its swatches, which copy.
        onNodeWithTag("colour-palette-0").performMouseInput { click(Offset(width / 2f, 16f)) }
        waitForIdle()
        assertEquals(0, s.active, "a click on a palette gives it the wheel")
    }

    @Test
    fun aPressOnTheWheelMovesTheBaseAndAMarkerDraggedTurnsTheHarmony() = room {
        val s = state()
        show(s)
        val wheel = onNodeWithTag("colour-wheel").fetchSemanticsNode()
        val r = wheel.size.width / 2f
        val centre = Offset(r, wheel.size.height / 2f)
        // A press 90 % of the way out to the right: a quarter round the painter's wheel, orange.
        onNodeWithTag("colour-wheel").performMouseInput { click(centre + Offset(0.9f * r, 0f)) }
        waitForIdle()
        assertEquals(Wheel.PAINTER.hueAt(90f), s.palette.base.h, 1.5f)
        assertEquals(0.9f, s.palette.base.s, 0.02f)

        // The first marker of the analogous five, two steps round from the base, dragged in small
        // steps to the bottom of the wheel: the base follows, two steps on from there.
        val first = s.swatches[0]
        val from = markerAt(s.wheel, first.colour, centre, r)
        val to = centre + Offset(0f, 0.5f * r)
        onNodeWithTag("colour-wheel").performMouseInput {
            moveTo(from)
            press()
            val steps = 60
            for (i in 1..steps) moveTo(from + (to - from) * (i / steps.toFloat()))
            release()
        }
        waitForIdle()
        assertEquals(Wheel.PAINTER.hueAt(180f + 2 * Rule.ANALOGOUS.defaultSpread), s.palette.base.h, 1.5f)
        assertEquals(0.5f, s.palette.base.s, 0.02f)
    }

    @Test
    fun aPalettesBottomEdgeDrawnDownMakesItsSwatchesTaller() = room {
        val s = state()
        show(s)
        val before = onNodeWithTag("colour-swatch-0-0").fetchSemanticsNode().size.height
        drag("colour-grow-0", 0f, 60f)
        assertEquals(SWATCH_HEIGHT + 60f / density.density, s.palette.height, 2f)
        val after = onNodeWithTag("colour-swatch-0-0").fetchSemanticsNode().size.height
        assertEquals(before + 60f, after.toFloat(), 4f, "the tile grew with it")
    }

    @Test
    fun aPaletteFoldsToAStripAndItsMenuCopiesIt() = room {
        val s = state()
        show(s)
        onNodeWithTag("colour-fold-0").performClick()
        waitForIdle()
        onNodeWithTag("colour-strip-0", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithTag("colour-swatch-0-0").assertDoesNotExist()
        onNodeWithTag("colour-menu-0").performClick()
        waitForIdle()
        onNodeWithTag("colour-menu-duplicate-0").performClick()
        waitForIdle()
        assertEquals(2, s.palettes.size)
        onNodeWithTag("colour-swatch-1-0").assertIsDisplayed()
    }

    @Test
    fun theDividerWidensTheChecker() = room {
        val s = state()
        show(s)
        val before = onNodeWithTag("colour-sample").fetchSemanticsNode().size.width
        drag("colour-divider", -50f, 0f)
        assertEquals(ColourRoomState.CHECKER_WIDTH + 50f / density.density, s.checkerWidth, 2f)
        assertEquals(before + 50f, onNodeWithTag("colour-sample").fetchSemanticsNode().size.width.toFloat(), 4f)
    }

    @Test
    fun theCheckerTakesATypedHexAGreyItsOwnPickerAndAPairFromTheGrid() = room {
        val s = state()
        show(s)
        onNodeWithTag("colour-text-hex").performTextReplacement("#767676")
        // The background's picks are the palette's colours; the text's greys run black to white.
        onNodeWithTag("colour-text-grey-10").performClick()
        onNodeWithTag("colour-text-grey-4").performClick()
        waitForIdle()
        assertEquals(greys()[4].hex, s.text.hex)
        onNodeWithTag("colour-text-hex").performTextReplacement("#767676")
        s.useAsBackground(Rgb(1f, 1f, 1f))
        waitForIdle()
        onNodeWithText("4.54 : 1").assertIsDisplayed()
        onNodeWithTag("colour-level-AA_NORMAL").onChildren().filterToOne(hasText("✓ pass")).assertExists()
        onNodeWithTag("colour-level-AAA_NORMAL").onChildren().filterToOne(hasText("✗ fail")).assertExists()

        // The text's own picker: its square's top left corner is white.
        onNodeWithTag("colour-text-chip").performClick()
        waitForIdle()
        onNodeWithTag("colour-square").performMouseInput { click(Offset(2f, 2f)) }
        waitForIdle()
        assertTrue(s.text.lightness() > 97, "white from the picker: ${s.text.hex}")
        onNodeWithTag("colour-text-picker").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onNodeWithTag("colour-text-picker").assertDoesNotExist()

        onNodeWithTag("colour-pair-0-4").performClick()
        waitForIdle()
        assertEquals(s.swatches[0].colour.hex, s.text.hex, "text down the side")
        assertEquals(s.swatches[4].colour.hex, s.background.hex, "background across")
        onNodeWithTag("colour-swap").performClick()
        waitForIdle()
        assertEquals(s.swatches[4].colour.hex, s.text.hex)
    }

    @Test
    fun theViewMenuShowsThePalettesAsAColourBlindViewerSeesThem() = room {
        val s = state()
        show(s)
        onNodeWithTag("colour-view").performClick()
        waitForIdle()
        onNodeWithTag("colour-view-PROTANOPIA").performClick()
        waitForIdle()
        assertEquals(View.PROTANOPIA, s.view)
        onNodeWithText("View: Protanopia ▾").assertIsDisplayed()
        // The hex is the colour's own, whatever it looks like.
        onNodeWithText(s.swatches[0].colour.hex, useUnmergedTree = true).assertExists()
    }

    @Test
    fun generateAndSpaceMakeANewPaletteAndKeptColoursStay() = room {
        val s = state()
        show(s)
        val before = s.palette.base
        onNodeWithTag("colour-generate").performClick()
        waitForIdle()
        assertNotEquals(before, s.palette.base, "Generate")

        // Space, though a button has the focus from its click: the room takes it first.
        val copies = copied.size
        onNodeWithTag("colour-copy-palette-0").performClick()
        waitForIdle()
        val clicked = s.palette.base
        onNodeWithTag("colour-copy-palette-0").performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        assertNotEquals(clicked, s.palette.base, "Space made a new palette")
        assertEquals(copies + 1, copied.size, "and did not click the focused button again")

        s.setRule(Rule.CUSTOM)
        waitForIdle()
        onNodeWithTag("colour-swatch-0-1-keep").performClick()
        waitForIdle()
        assertEquals(setOf(1), s.palette.keep, "the ring keeps it")
        val kept = s.palette.custom[1]
        onNodeWithTag("colour-generate").performClick()
        waitForIdle()
        assertEquals(kept, s.palette.custom[1])
    }

    @Test
    fun hexCodesPastedMakeAPaletteAndSpaceIsASpaceWhileTyping() = room {
        val s = state()
        show(s)
        onNodeWithTag("colour-from-hex").performClick()
        waitForIdle()
        val base = s.palette.base
        onNodeWithTag("colour-hex-list").performClick()
        onNodeWithTag("colour-hex-list").performTextInput("#112233")
        onNodeWithTag("colour-hex-list").performKeyInput { pressKey(Key.Spacebar) }
        onNodeWithTag("colour-hex-list").performTextInput(" #445566")
        waitForIdle()
        assertEquals(base, s.palette.base, "typing a space made no new palette")
        onNodeWithTag("colour-hex-list-make").performClick()
        waitForIdle()
        assertEquals(2, s.palettes.size)
        assertEquals(listOf("#112233", "#445566"), s.swatches.map { it.colour.hex })
        onNodeWithTag("colour-hex-list").assertDoesNotExist()
    }

    // ---- The third round ----

    @Test
    fun theWorkbenchsToolsAreOneClickAway() = room {
        val s = state()
        show(s)
        onNodeWithTag("colour-tool-VARIATIONS").performScrollTo().performClick()
        waitForIdle()
        val key = s.palette.key
        onNodeWithTag("colour-variation-0-2").performScrollTo().performClick()
        waitForIdle()
        assertNotEquals(key, s.palette.key, "a shade taken as the base")
        for (tool in Tool.entries) {
            onNodeWithTag("colour-tool-${tool.name}").performScrollTo().performClick()
            waitForIdle()
            assertEquals(tool, s.tool)
        }
        onNodeWithTag("colour-tool-PROPORTIONS").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("colour-proportion-ITTEN").performScrollTo().performClick()
        waitForIdle()
        assertEquals(Proportion.ITTEN, s.proportion)
        onNodeWithTag("colour-proportion-bar", useUnmergedTree = true).assertExists()
    }

    @Test
    fun aPictureMarkerDraggedTakesTheColourWhereItIsLetGo() = room {
        val s = state()
        val file = File(home, "dusk.png")
        val image = java.awt.image.BufferedImage(200, 100, java.awt.image.BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply {
            paint = java.awt.Color(0xE0, 0x78, 0x2F)
            fillRect(0, 0, 100, 100)
            paint = java.awt.Color(0x24, 0x40, 0xC0)
            fillRect(100, 0, 100, 100)
            dispose()
        }
        javax.imageio.ImageIO.write(image, "png", file)
        s.paletteFromPicture(file)
        show(s)
        val node = onNodeWithTag("colour-picture-1", useUnmergedTree = true).fetchSemanticsNode()
        val orange = s.palette.custom.indexOfFirst { it.hex == "#E0782F" }
        val (px, py) = s.palette.points[orange]
        val from = Offset(px * node.size.width, py * node.size.height)
        val to = Offset(0.85f * node.size.width, 0.5f * node.size.height)
        onNodeWithTag("colour-picture-1", useUnmergedTree = true).performMouseInput {
            moveTo(from)
            press()
            for (i in 1..30) moveTo(from + (to - from) * (i / 30f))
            release()
        }
        waitForIdle()
        assertEquals("#2440C0", s.palette.custom[orange].hex, "the marker moved into the blue takes the blue")
    }

    @Test
    fun theMaskIsMovedByItsMiddleOnTheWheel() = room {
        val s = state()
        s.toggleMask()
        show(s)
        assertWhole("colour-mask")
        val wheel = onNodeWithTag("colour-wheel").fetchSemanticsNode()
        val r = wheel.size.width / 2f
        val centre = Offset(r, wheel.size.height / 2f)
        val (middle, _) = de.creaflect.actiondraw.colour.ui.maskHandles(s.mask!!, centre, r)
        val x = s.mask!!.x
        onNodeWithTag("colour-wheel").performMouseInput {
            moveTo(middle)
            press()
            for (i in 1..20) moveTo(middle + Offset(i * 1.5f, 0f))
            release()
        }
        waitForIdle()
        assertEquals(x + 30f / r, s.mask!!.x, 0.01f, "the mask moved with its middle")
        onNodeWithTag("colour-mask-palette").performClick()
        waitForIdle()
        assertEquals(2, s.palettes.size)
    }

    @Test
    fun undoApcaThePairFilterAndTheSeverityAreOnScreen() = room {
        val s = state()
        show(s)
        assertWhole("colour-apca")
        s.setKeyHex("#FF0000")
        waitForIdle()
        onNodeWithTag("colour-undo").performScrollTo().performClick()
        waitForIdle()
        assertEquals("#3A6EA6", s.palette.base.hex, "undone")
        onNodeWithTag("colour-redo").performScrollTo().performClick()
        waitForIdle()
        assertEquals("#FF0000", s.palette.base.hex, "and done again")

        // Neighbours of an analogous palette are far from 7 : 1: shown with their number, then faint without it.
        val low = contrastRatio(s.swatches[0].colour.toRgb(), s.swatches[1].colour.toRgb())
        assertTrue(low < 7.0, "a pair that fails AAA: $low")
        onNodeWithTag("colour-pair-0-1", useUnmergedTree = true).onChildren().assertCountEquals(1)
        onNodeWithTag("colour-pairs-AAA_NORMAL").performClick()
        waitForIdle()
        assertEquals(ContrastLevel.AAA_NORMAL, s.pairFilter)
        onNodeWithTag("colour-pair-0-1", useUnmergedTree = true).onChildren().assertCountEquals(0)

        onNodeWithTag("colour-view").performClick()
        waitForIdle()
        onNodeWithTag("colour-view-PROTANOMALY").performClick()
        waitForIdle()
        assertEquals(View.PROTANOMALY, s.view)
        onNodeWithTag("colour-severity").assertIsDisplayed()
    }
}

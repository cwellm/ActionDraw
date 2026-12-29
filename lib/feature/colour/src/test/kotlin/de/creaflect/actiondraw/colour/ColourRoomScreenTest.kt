package de.creaflect.actiondraw.colour

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import de.creaflect.actiondraw.FileLib
import de.creaflect.actiondraw.colour.ui.ColourRoomScreen
import de.creaflect.actiondraw.colour.ui.markerAt
import de.creaflect.actiondraw.platform.SystemClipboard
import de.creaflect.actiondraw.ui.ProvideAtelier
import org.junit.After
import org.junit.Test
import java.io.File
import java.nio.file.Files
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The Colour room on screen at the size the app opens at: everything shown at once, nothing cut
 * off, and what a click, a drag or a typed hex does — on the wheel, the harmonies, the palettes
 * and the checker.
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

    private fun state() = ColourRoomState(FileLib(home).preferences, {}, clipboard)

    /** The room in a window [width] × [height] dp — the main window's content as it opens, by default. */
    private fun room(width: Int = 1120, height: Int = 760, block: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width = width, height = height) { block() }

    private fun ComposeUiTest.show(state: ColourRoomState) {
        setContent { ProvideAtelier { ColourRoomScreen(state, onHome = {}) } }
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

    @Test
    fun everythingIsOnOneScreenAtTheSizeTheAppOpensAt() = room {
        val s = state()
        s.setRule(Rule.DOUBLE_SPLIT_COMPLEMENTARY)
        s.addPalette()
        show(s)
        assertWhole("colour-wheel")
        assertWhole("colour-brightness")
        Rule.entries.forEach { assertWhole("colour-rule-${it.name}") }
        s.palettes.forEachIndexed { i, p -> p.swatches(s.wheel).indices.forEach { j -> assertWhole("colour-swatch-$i-$j") } }
        assertWhole("colour-ratio")
        ContrastLevel.entries.forEach { assertWhole("colour-level-${it.name}") }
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
        onNodeWithTag("colour-palette-0").performMouseInput { click(Offset(30f, 14f)) }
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
        assertEquals(Wheel.PAINTER.hueAt(180f - first.turn), s.palette.base.h, 1.5f)
        assertEquals(0.5f, s.palette.base.s, 0.02f)
    }

    @Test
    fun theCheckerTakesATypedHexAPickAndAPairFromTheGrid() = room {
        val s = state()
        show(s)
        onNodeWithTag("colour-text-hex").performTextReplacement("#767676")
        // The picks are the palette's colours, then black, then white.
        onNodeWithTag("colour-background-pick-${s.swatches.size + 1}").performClick()
        waitForIdle()
        assertEquals("#767676", s.text.hex)
        assertEquals("#FFFFFF", s.background.hex)
        onNodeWithText("4.54 : 1").assertIsDisplayed()
        onNodeWithTag("colour-level-AA_NORMAL").onChildren().filterToOne(hasText("✓ pass")).assertExists()
        onNodeWithTag("colour-level-AAA_NORMAL").onChildren().filterToOne(hasText("✗ fail")).assertExists()

        onNodeWithTag("colour-pair-0-4").performClick()
        waitForIdle()
        assertEquals(s.swatches[0].colour.hex, s.text.hex, "text down the side")
        assertEquals(s.swatches[4].colour.hex, s.background.hex, "background across")
        onNodeWithTag("colour-swap").performClick()
        waitForIdle()
        assertEquals(s.swatches[4].colour.hex, s.text.hex)
    }
}

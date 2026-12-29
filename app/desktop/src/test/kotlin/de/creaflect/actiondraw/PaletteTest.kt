package de.creaflect.actiondraw

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.creaflect.actiondraw.practice.PracticePage
import de.creaflect.actiondraw.ui.AtelierTheme
import de.creaflect.actiondraw.ui.PALETTE_ORDER
import de.creaflect.actiondraw.ui.PalettePencil
import de.creaflect.actiondraw.ui.PaletteScreen
import de.creaflect.actiondraw.ui.liesOnPencil
import de.creaflect.actiondraw.ui.paletteStep
import de.creaflect.actiondraw.ui.stepRoom
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.nio.file.Files
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The palette is home (F9.3): the app starts there, every room opens from it at its next step,
 * and the way back from the top of every room ends there. The dry wells cannot be chosen.
 */
@OptIn(ExperimentalTestApi::class)
class PaletteTest {
    @get:Rule
    val rule = createComposeRule()

    private val home: File = Files.createTempDirectory("palette-home").toFile()
    private val config: File = Files.createTempDirectory("palette-cfg").toFile()

    @After
    fun cleanup() {
        home.deleteRecursively()
        config.deleteRecursively()
    }

    /** The rooms as Main puts them together — the same [Rooms] — without the windows. */
    private inner class Shell {
        val rooms = Rooms(FileLib(config))
        val app = rooms.app
        val practice = rooms.practice
        val boards = rooms.boards
        val concepts = rooms.concepts

        fun open(room: Room) = openRoom(room, app, boards, concepts)
    }

    @Test
    fun theAppStartsOnThePaletteWithTheWellChosenLastTime() {
        val shell = Shell()
        assertEquals(Screen.Palette, shell.app.screen)
        assertEquals(Room.PRACTICE, shell.app.paletteRoom)

        shell.app.selectRoom(Room.SKETCH)
        assertEquals(Room.SKETCH, AppState(FileLib(config)).paletteRoom, "the next start remembers the well")
    }

    @Test
    fun everyRoomOpensAtItsNextStep() {
        val shell = Shell()
        val app = shell.app

        shell.open(Room.PRACTICE)
        assertEquals(Screen.Practice, app.screen)
        assertEquals(PracticePage.Menu, shell.practice.page, "Practice opens the session setup")
        app.showPalette()

        shell.open(Room.SKETCH)
        assertEquals(Screen.Sketch, app.screen)
        assertEquals(Screen.Palette, app.originOf(Screen.Sketch), "Back from the sketch leads home")
        app.back(Screen.Sketch)

        shell.open(Room.CONCEPTS)
        assertEquals(Screen.Concepts, app.screen)
        shell.concepts.leaveList()

        // The Lens room, with nothing to look at yet; once it has a picture, the well says which.
        assertEquals("Open a picture", paletteWells(null, false).single { it.room == Room.LENS }.action)
        shell.open(Room.LENS)
        assertEquals(Screen.Lens, app.screen)
        assertEquals(Screen.Palette, app.originOf(Screen.Lens), "Back from the Lens room leads home")
        app.back(Screen.Lens)
        assertEquals("Look at pose", paletteWells(null, false, lensPicture = "pose").single { it.room == Room.LENS }.action)

        // The Colour room: a seventh well; Back and Esc lead home, and the well counts its palettes.
        assertEquals("Open the wheel", paletteWells(null, false).single { it.room == Room.COLOUR }.action)
        shell.open(Room.COLOUR)
        assertEquals(Screen.Colour, app.screen)
        assertEquals(Screen.Palette, app.originOf(Screen.Colour), "Back from the Colour room leads home")
        assertTrue(de.creaflect.actiondraw.colour.ui.handleColourKey(androidx.compose.ui.input.key.Key.Escape, shell.rooms.colour))
        assertEquals(Screen.Palette, app.screen, "Esc in the Colour room goes home")
        shell.rooms.colour.addPalette()
        assertEquals(
            "Go on with 2 palettes",
            paletteWells(null, false, colourPalettes = shell.rooms.colour.palettes.size).single { it.room == Room.COLOUR }.action,
        )
        assertEquals(7, PALETTE_ORDER.size, "seven wells round the palette")
        assertEquals(Room.entries.toSet(), PALETTE_ORDER.toSet(), "one for each room")

        // No board opened yet: the list.
        shell.open(Room.BOARDS)
        assertEquals(Screen.BoardList, app.screen)
        assertEquals("All boards", paletteWells(shell.boards.lastBoard(), false).single { it.room == Room.BOARDS }.action)

        // Once there is a last board, the well opens it by name.
        shell.boards.createBoard(home, "Drachenbuch")
        shell.boards.closeBoard()
        assertEquals(Screen.Palette, app.screen)
        assertEquals("Open Drachenbuch", paletteWells(shell.boards.lastBoard(), false).single { it.room == Room.BOARDS }.action)
        shell.open(Room.BOARDS)
        assertEquals(Screen.Board, app.screen)
        assertEquals("Drachenbuch", shell.boards.board?.name)
        assertEquals(Room.BOARDS, app.paletteRoom, "the well opened stays chosen for the way back")

        // The Collage room is a room now, its well a new collage until one is kept.
        shell.boards.closeBoard()
        assertEquals("New collage", paletteWells(null, false).single { it.room == Room.COLLAGE }.action)
        assertEquals("Continue Cliff", paletteWells(null, false, collage = "Cliff").single { it.room == Room.COLLAGE }.action)
        shell.open(Room.COLLAGE)
        assertEquals(Screen.Collage, app.screen)
    }

    @Test
    fun escFromTheTopOfEveryRoomEndsOnThePalette() {
        val shell = Shell()
        val app = shell.app

        app.showPractice()
        assertTrue(escapeToPalette(app, shell.practice, shell.boards))
        assertEquals(Screen.Palette, app.screen, "Practice")

        shell.boards.openBoardList()
        assertTrue(escapeToPalette(app, shell.practice, shell.boards))
        assertEquals(Screen.Palette, app.screen, "the board list")

        // A board's own Esc closes it (handleBoardKey) — and closing a board leads home.
        shell.boards.createBoard(home, "Wings")
        assertEquals(Screen.Board, app.screen)
        assertFalse(escapeToPalette(app, shell.practice, shell.boards), "a board keeps its own Esc")
        shell.boards.closeBoard()
        assertEquals(Screen.Palette, app.screen, "a board")

        // The concept list's Esc leaves the list.
        shell.concepts.openList()
        shell.concepts.leaveList()
        assertEquals(Screen.Palette, app.screen, "the concept list")

        // Live Sketch's Esc goes back where it came from — home, when it came from home.
        app.enter(Screen.Sketch, from = Screen.Palette)
        app.back(Screen.Sketch)
        assertEquals(Screen.Palette, app.screen, "a sketch begun on the palette")
    }

    @Test
    fun homeFromARoomDoesNotLeaveAPausedSessionBehind() {
        val app = Shell().app
        app.enter(Screen.Sketch, from = Screen.Board)
        app.home(Screen.Sketch)
        assertEquals(Screen.Palette, app.screen)

        app.enter(Screen.Sketch, from = Screen.Practice)
        app.home(Screen.Sketch)
        assertEquals(Screen.Practice, app.screen, "a sketch made from a pose returns to the pose")

        app.enter(Screen.Lens, from = Screen.Practice)
        app.home(Screen.Lens)
        assertEquals(Screen.Practice, app.screen, "and so does a pose's picture checked in the Lens room")
    }

    @Test
    fun backRetracesTheWayThroughEveryRoomEntered() {
        val app = Shell().app
        app.showBoard()
        app.enter(Screen.Lens)
        app.enter(Screen.Sketch)
        assertEquals(Screen.Lens, app.originOf(Screen.Sketch))
        app.back(Screen.Sketch)
        assertEquals(Screen.Lens, app.screen, "from the sketch back to the Lens room")
        app.back(Screen.Lens)
        assertEquals(Screen.Board, app.screen, "and from there back to the board")
        app.enter(Screen.Lens)
        app.enter(Screen.Lens, from = Screen.Sketch)
        assertEquals(Screen.Board, app.originOf(Screen.Lens), "entering where it is keeps the way back it had")
    }

    @Test
    fun theKeysTurnThePaletteRoundEveryWell() {
        val wells = paletteWells(lastBoard = null, sketchOpen = false)
        assertEquals(PALETTE_ORDER, wells.map { it.room }, "the wells are listed in their order round the rim")
        assertEquals(Room.LENS, stepRoom(wells, Room.PRACTICE, 1), "Lens is a room now")
        assertEquals(Room.COLOUR, stepRoom(wells, Room.LENS, 1), "Colour is a room now, between looking and drawing")
        assertEquals(Room.SKETCH, stepRoom(wells, Room.COLOUR, 1))
        assertEquals(Room.COLLAGE, stepRoom(wells, Room.SKETCH, 1), "Collage is a room now")
        assertEquals(Room.CONCEPTS, stepRoom(wells, Room.COLLAGE, 1))
        assertEquals(Room.PRACTICE, stepRoom(wells, Room.BOARDS, 1), "round the rim")
        assertEquals(Room.BOARDS, stepRoom(wells, Room.PRACTICE, -1))
        assertEquals(1, paletteStep(Key.DirectionRight))
        assertEquals(1, paletteStep(Key.DirectionDown))
        assertEquals(-1, paletteStep(Key.DirectionLeft))
        assertEquals(-1, paletteStep(Key.DirectionUp))
        assertEquals(null, paletteStep(Key.A))
    }

    @Test
    fun onScreenAClickChoosesASecondOpensAndTheKeysDoTheSame() {
        val opened = mutableListOf<Room>()
        rule.setContent {
            var selected by remember { mutableStateOf(Room.PRACTICE) }
            AtelierTheme {
                PaletteScreen(paletteWells(null, false), selected, onSelect = { selected = it }, onOpen = { opened += it })
            }
        }
        rule.waitForIdle()
        for (room in PALETTE_ORDER) rule.onNodeWithTag("well-${room.name.lowercase()}").assertIsDisplayed()
        for (room in PALETTE_ORDER) rule.onNodeWithTag("well-${room.name.lowercase()}").assertIsEnabled()

        // A click on another well chooses it; the centre well says so.
        rule.onNodeWithTag("well-sketch").performClick()
        rule.waitForIdle()
        rule.onNode(hasText("Seven tools", substring = true)).assertIsDisplayed()
        rule.onNodeWithTag("palette-open").assert(hasText("New sketch"))
        assertEquals(emptyList(), opened)

        // The Collage room's well is chosen like any other now, a new collage its next step.
        rule.onNodeWithTag("well-collage").performClick()
        rule.waitForIdle()
        rule.onNode(hasText("Cut pictures apart", substring = true)).assertIsDisplayed()
        rule.onNodeWithTag("palette-open").assert(hasText("New collage"))
        assertEquals(emptyList(), opened)

        // A second click on the chosen well opens it, and so does the centre's button.
        rule.onNodeWithTag("well-collage").performClick()
        rule.onNodeWithTag("palette-open").performClick()
        rule.waitForIdle()
        assertEquals(listOf(Room.COLLAGE, Room.COLLAGE), opened)

        // The keys: focus sits on the chosen well, the arrows turn it, Enter opens.
        rule.onNodeWithTag("well-collage").requestFocus()
        rule.onNodeWithTag("well-collage").performKeyInput { pressKey(Key.DirectionRight) }
        rule.waitForIdle()
        rule.onNodeWithTag("well-concepts").assertIsFocused()
        rule.onNodeWithTag("well-concepts").performKeyInput { pressKey(Key.Enter) }
        rule.waitForIdle()
        assertEquals(listOf(Room.COLLAGE, Room.COLLAGE, Room.CONCEPTS), opened)
    }

    // ---- The pencil: the quick start (F12.4) ----

    @Test
    fun thePencilIsHitWhereItIsDrawnAndNowhereElse() {
        val tip = Offset(100f, 500f)
        fun along(d: Float, off: Float = 0f): Offset {
            val a = Math.toRadians(-11.0)
            return Offset(tip.x + d * cos(a).toFloat() - off * sin(a).toFloat(), tip.y + d * sin(a).toFloat() + off * cos(a).toFloat())
        }
        fun on(at: Offset) = liesOnPencil(at, tip, 300f, 18f, -11f)
        assertTrue(on(along(150f)), "its middle")
        assertTrue(on(along(2f)) && on(along(298f)), "its point and its rubber")
        assertTrue(on(along(150f, 8f)) && on(along(150f, -8f)), "either edge")
        assertFalse(on(along(150f, 12f)) || on(along(150f, -12f)), "beside it")
        assertFalse(on(along(-4f)) || on(along(304f)), "before its point, past its end")
        assertFalse(on(Offset(tip.x + 150f * cos(Math.toRadians(11.0)).toFloat(), tip.y + 150f * sin(Math.toRadians(11.0)).toFloat())), "turned the other way")
    }

    @Test
    fun aClickOnThePencilIsTheQuickStartAndSoIsQ() = runDesktopComposeUiTest(width = 1120, height = 770) {
        var picked = 0
        setContent {
            AtelierTheme {
                PaletteScreen(paletteWells(null, false), Room.PRACTICE, onSelect = {}, onOpen = {}, onPencil = { picked++ })
            }
        }
        waitForIdle()
        val tip = Offset(PalettePencil.LEFT.value * density.density, 770f - PalettePencil.ABOVE_BOTTOM.value * density.density)
        val a = Math.toRadians(PalettePencil.DEGREES.toDouble())
        val middle = Offset(tip.x + 150f * density.density * cos(a).toFloat(), tip.y + 150f * density.density * sin(a).toFloat())

        val beside = middle + Offset(0f, 30f * density.density)
        onNodeWithTag("palette-pencil").performTouchInput { click(beside) }
        waitForIdle()
        assertEquals(0, picked, "beside the pencil: nothing")
        onNodeWithTag("palette-pencil").performMouseInput { click(middle) }
        waitForIdle()
        assertEquals(1, picked, "on it: the quick start")

        onNodeWithTag("well-practice").requestFocus()
        onNodeWithTag("well-practice").performKeyInput { pressKey(Key.Q) }
        waitForIdle()
        assertEquals(2, picked, "Q, where the pencil is out of reach")
    }

    @Test
    fun withNoQuickStartThePencilOnlyLiesThere() {
        rule.setContent { AtelierTheme { PaletteScreen(paletteWells(null, false), Room.PRACTICE, onSelect = {}, onOpen = {}) } }
        rule.waitForIdle()
        rule.onNodeWithTag("palette-pencil").assertDoesNotExist()
    }
}

package de.creaflect.actiondraw

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import de.creaflect.actiondraw.board.BoardHost
import de.creaflect.actiondraw.board.BoardState
import de.creaflect.actiondraw.ui.PaletteScreen
import de.creaflect.actiondraw.ui.ProvideAtelier
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.nio.file.Files
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Settings, the hotkeys and where the person's things are, reachable from the menu, and the settings really settings. */
class MenuExtrasTest {
    @get:Rule
    val rule = createComposeRule()

    private val config: File = Files.createTempDirectory("extras-cfg").toFile()
    private val host = object : BoardHost {
        override fun startSession(root: File, images: List<File>, setup: SessionSetup?) = Unit
        override fun showBoard() = Unit
        override fun showBoardList() = Unit
        override fun leaveBoard() = Unit
        override fun currentSetup() = SessionSetup(null, 120, true, ViewMode.NONE, GridMode.OFF)
    }

    @After
    fun cleanup() {
        config.deleteRecursively()
    }

    /** The rooms of a person who was asked where their things live long ago — unless [asked] is false. */
    private fun rooms(asked: Boolean = true) = Rooms(FileLib(config).also { if (asked) it.preferences.setLibraryAsked() })

    // The sheet's card is one clickable surface, so what is in it and not a button is found in the unmerged tree.
    private fun show(rooms: Rooms) = rule.setContent { ProvideAtelier { MenuExtras(rooms.app, rooms.boards, rooms.library) } }

    @Test
    fun theStartMenuShowsSettingsAndHotkeys() {
        // The start menu is the palette now; Settings and Hotkeys sit in its corner.
        val rooms = rooms()
        val wells = paletteWells(lastBoard = null, sketchOpen = false)
        rule.setContent {
            ProvideAtelier {
                PaletteScreen(wells, rooms.app.paletteRoom, rooms.app::selectRoom, onOpen = {}, corner = { MenuExtras(rooms.app, rooms.boards, rooms.library) })
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("menu-library").assertIsDisplayed()
        rule.onNodeWithTag("menu-settings").assertIsDisplayed()
        rule.onNodeWithTag("menu-hotkeys").assertIsDisplayed()
        rule.onNodeWithTag("library-keep").assertDoesNotExist()
    }

    @Test
    fun settingsOpenFromTheMenuAndChangeThePreference() {
        val rooms = rooms()
        show(rooms)
        rule.waitForIdle()

        rule.onNodeWithTag("menu-settings").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("settings-snap").performClick()
        rule.waitForIdle()

        assertTrue(rooms.boards.snapping, "the checkbox is the preference")
        assertTrue(BoardState(FileLib(config), host).snapping, "and it is remembered")
    }

    @Test
    fun hotkeysOpenFromTheMenu() {
        show(rooms())
        rule.waitForIdle()

        rule.onNodeWithTag("menu-hotkeys").performClick()
        rule.waitForIdle()

        rule.onNode(hasText("Idea Board")).assertIsDisplayed()
        rule.onNode(hasText("Drawing session")).assertIsDisplayed()
    }

    @Test
    fun theFirstStartOpensWhereYourThingsAreByItselfAndAsksOnce() {
        val rooms = rooms(asked = false)
        show(rooms)
        rule.waitForIdle()

        rule.onNodeWithTag("library-choose").assertIsDisplayed()
        rule.onNodeWithTag("library-row-BOARDS", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("library-keep").performClick()
        rule.waitForIdle()

        rule.onNodeWithTag("library-keep").assertDoesNotExist()
        rule.onNodeWithTag("library-row-BOARDS", useUnmergedTree = true).assertDoesNotExist()
        assertFalse(rooms().library.asking, "asked once, never again")
    }

    @Test
    fun whereYourThingsAreOpensFromTheMenuAndFromSettings() {
        show(rooms())
        rule.waitForIdle()
        rule.onNodeWithTag("library-row-BOARDS", useUnmergedTree = true).assertDoesNotExist()

        rule.onNodeWithTag("menu-library").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("library-row-DRAWING-0", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("library-keep").assertDoesNotExist() // asked already: no question
        rule.onNodeWithTag("library-done").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("library-row-BOARDS", useUnmergedTree = true).assertDoesNotExist()

        rule.onNodeWithTag("menu-settings").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("settings-library").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("library-row-BOARDS", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("settings-snap").assertDoesNotExist()
    }

    @Test
    fun aHomeNotFoundIsSaidOnThePaletteAndLookedForOnThePage() {
        val rooms = rooms()
        rooms.lib.preferences.setBoardsHome(File(config, "drive-not-connected/Boards"))
        show(rooms)
        rule.waitForIdle()

        rule.onNodeWithTag("library-missing").assertIsDisplayed().assertTextContains("Boards: not found", substring = true)
        rule.onNodeWithTag("library-missing").performClick()
        rule.waitForIdle()

        rule.onNodeWithTag("library-missing-BOARDS", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("library-change-BOARDS").assertTextContains("Look for it…")
        rule.onNodeWithTag("library-missing-CONCEPTS", useUnmergedTree = true).assertDoesNotExist() // left as it came: not missing
    }
}

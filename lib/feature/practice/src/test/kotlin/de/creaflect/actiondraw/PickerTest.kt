package de.creaflect.actiondraw

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import de.creaflect.actiondraw.platform.FileDialogs
import de.creaflect.actiondraw.practice.PracticeState
import de.creaflect.actiondraw.ui.PickerScreen
import de.creaflect.actiondraw.ui.ProvideAtelier
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The quick start's picker on screen (F12.4): the pictures under their sources, a click for one, Start beside them. */
class PickerTest {
    @get:Rule
    val rule = createComposeRule()

    private val root: File = Files.createTempDirectory("picker").toFile()
    private val config = File(root, "config").apply { mkdirs() }
    private val hands = File(root, "Hands").apply { mkdirs() }
    private val poses = File(root, "Poses").apply { mkdirs() }

    @After
    fun cleanup() {
        root.deleteRecursively()
    }

    private fun show(state: PracticeState) {
        rule.setContent { ProvideAtelier { PickerScreen(state, state.pictures, onHome = {}) } }
        rule.waitForIdle()
    }

    @Test
    fun thePicturesAreUnderTheirSourcesAndAClickChoosesOne() {
        listOf("h1.jpg", "h2.jpg").forEach { File(hands, it).createNewFile() }
        File(poses, "p1.jpg").createNewFile()
        val state = PracticeState(FileLib(config))
        state.addFolder(hands)
        state.addFolder(poses)
        show(state)

        rule.onNodeWithTag("group-Hands", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("group-Poses", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("picker-count").assertTextContains("All 3", substring = true)
        rule.onNodeWithTag("practice-start").assertIsDisplayed() // the timing and Start beside them

        rule.onNodeWithTag("pick-p1.jpg").performClick()
        rule.waitForIdle()
        assertEquals(listOf("p1.jpg"), state.candidates.map { it.name }, "a click: that one alone")
        rule.onNodeWithTag("picker-count").assertTextContains("1 of 3", substring = true)

        rule.onNodeWithTag("group-all-Hands").performClick()
        rule.waitForIdle()
        assertNull(state.selection, "the Hands too: every picture")

        rule.onNodeWithTag("group-none-Poses").performClick()
        rule.waitForIdle()
        assertEquals(setOf("h1.jpg", "h2.jpg"), state.candidates.map { it.name }.toSet(), "a source at a time")
    }

    @Test
    fun withNothingToDrawFromAFolderIsAddedThere() {
        File(hands, "h1.jpg").createNewFile()
        val dialogs = object : FileDialogs by FileDialogs.None {
            override fun chooseFolder(start: File?, title: String): File = hands
        }
        val state = PracticeState(FileLib(config), dialogs = dialogs)
        state.quickStart()
        show(state)

        rule.onNodeWithTag("picker-add-folder").performClick()
        rule.waitForIdle()
        assertEquals(listOf(hands.absolutePath), state.sources.map { it.dir.absolutePath })
        rule.onNodeWithTag("pick-h1.jpg").assertIsDisplayed()
    }
}

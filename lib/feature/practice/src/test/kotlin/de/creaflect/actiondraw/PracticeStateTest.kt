package de.creaflect.actiondraw

import de.creaflect.actiondraw.Room
import de.creaflect.actiondraw.board.BoardRef
import de.creaflect.actiondraw.board.BoardSource
import de.creaflect.actiondraw.handoff.Handed
import de.creaflect.actiondraw.handoff.Handoff
import de.creaflect.actiondraw.handoff.Route
import de.creaflect.actiondraw.platform.FileDialogs
import de.creaflect.actiondraw.practice.PracticePage
import de.creaflect.actiondraw.practice.PracticeState
import de.creaflect.actiondraw.ui.Optic
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Behavioural tests for PracticeState against a real temp folder (an empty .jpg counts as a picture). */
class PracticeStateTest {
    private val dir: File = Files.createTempDirectory("actiondraw-state").toFile()

    /** Isolated config dir, so tests never read or clobber the real ~/.actiondraw. */
    private val settingsDir: File = Files.createTempDirectory("actiondraw-config").toFile()

    /** What the files say, read the way the app reads them. */
    private val files = FileLib(settingsDir)

    private fun newState() = PracticeState(FileLib(settingsDir))

    private fun makeImages(vararg names: String) {
        names.forEach { File(dir, it).createNewFile() }
    }

    @AfterTest
    fun cleanup() {
        dir.deleteRecursively()
        settingsDir.deleteRecursively()
    }

    @Test
    fun pickerSelectionLimitsThePool() {
        makeImages("a.jpg", "b.jpg", "c.jpg")
        val state = newState()
        state.selectFolder(dir)
        state.toggleChosen(File(dir, "b.jpg")) // deselect b -> selection = {a, c}
        assertEquals(2, state.selectedCount)

        state.start()
        assertEquals(setOf("a.jpg", "c.jpg"), state.pool.map { it.name }.toSet())
    }

    @Test
    fun togglingEverythingBackOnRestoresAllMode() {
        makeImages("a.jpg", "b.jpg")
        val state = newState()
        state.selectFolder(dir)
        state.toggleChosen(File(dir, "a.jpg"))
        assertEquals(1, state.selectedCount)
        state.toggleChosen(File(dir, "a.jpg")) // back to the full set -> "all images" (null selection)
        assertEquals(null, state.selection)
        assertEquals(2, state.selectedCount)
    }

    @Test
    fun manualModeCountsOvertimeInsteadOfSwitching() {
        makeImages("a.jpg", "b.jpg")
        val state = newState()
        state.selectFolder(dir)
        state.intervalSeconds = 2
        state.autoAdvance = false
        state.start()

        val first = state.currentImage?.name
        repeat(5) { state.tick() }
        assertEquals(first, state.currentImage?.name) // no auto-switch
        assertEquals(1, state.sessionPoses)
        assertEquals(0, state.remainingSeconds)
        assertEquals(3, state.overtimeSeconds) // 5 elapsed - 2 interval
        assertEquals(5, state.sessionSeconds) // drawing time keeps counting
    }

    @Test
    fun autoAdvanceSwitchesAtTheInterval() {
        makeImages("a.jpg", "b.jpg")
        val state = newState()
        state.selectFolder(dir)
        state.intervalSeconds = 2
        state.start()

        repeat(2) { state.tick() }
        assertEquals(2, state.sessionPoses) // advanced exactly once
        assertEquals(0, state.elapsedSeconds)
        assertEquals(0, state.overtimeSeconds)
    }

    @Test
    fun aBoardsSetupIsWhatTheSessionsLensShowsAndWhatItRemembers() {
        makeImages("a.jpg", "b.jpg")
        val state = newState()
        val setup = SessionSetup(null, 45, true, ViewMode.NOTAN, GridMode.PHI, temperature = -0.4f)
        state.startBoardSession(dir, dir.listFiles()!!.toList(), setup)
        assertEquals(ViewMode.NOTAN, state.lens.viewMode)
        assertEquals(GridMode.PHI, state.lens.gridMode)
        assertEquals(-0.4f, state.lens.temperature)
        state.lens.viewMode = ViewMode.EDGE
        state.lens.gridMode = GridMode.THIRDS
        assertEquals(SessionSetup(null, 45, true, ViewMode.EDGE, GridMode.THIRDS, temperature = -0.4f), state.currentSetup(), "what the board remembers is what is on screen")
    }

    @Test
    fun theSessionsGlassIsAsItWasLeftInTheLastRun() {
        newState().lens.glass.choose(Optic.CYLINDER)
        assertEquals(Optic.CYLINDER, newState().lens.glass.optic)
    }

    @Test
    fun aPosesPictureGoesIntoTheOtherRoomsAndTheSessionWaits() {
        makeImages("a.jpg")
        val sent = mutableListOf<Pair<Handed, Room>>()
        val handoff = object : Handoff {
            override fun routes(what: Handed, from: Room) =
                if (from == Room.PRACTICE) listOf(Route(Room.SKETCH, "Sketch over"), Route(Room.LENS, "Check the values")) else emptyList()
            override fun send(what: Handed, to: Room) {
                sent += what to to
            }
        }
        val state = PracticeState(FileLib(settingsDir), handoff = handoff)
        assertEquals(emptyList(), state.routes(), "no pose, nothing to hand on")
        state.selectFolder(dir)
        state.start()
        assertEquals(listOf(Room.SKETCH, Room.LENS), state.routes().map { it.to })
        state.handOff(Room.LENS)
        assertEquals(listOf<Pair<Handed, Room>>(Handed.Picture(File(dir, "a.jpg")) to Room.LENS), sent, "the picture on screen")
        assertTrue(state.isPaused, "and the session waits for it")
    }

    @Test
    fun theSessionsLensChoosesAReliefsHeightsThroughTheRoomsDialogs() {
        makeImages("knee.jpg")
        val knee = File(dir, "knee.jpg")
        val dialogs = object : FileDialogs by FileDialogs.None {
            override fun chooseFile(start: File?, title: String, description: String, accepts: (File) -> Boolean): File? = knee.takeIf(accepts)
        }
        val state = PracticeState(FileLib(settingsDir), dialogs = dialogs)
        assertEquals(knee, state.lens.form.heightsFrom?.choose(), "a relief's heights, chosen as the room chooses")
    }

    @Test
    fun aPictureIsPinnedThroughTheBoardsAndWhatCameOfItIsShown() {
        makeImages("a.jpg")
        val pinned = mutableListOf<Pair<File, List<File>>>()
        val boards = object : BoardSource {
            override fun available() = listOf(BoardRef("Buch", dir))
            override fun pictures(dir: File) = emptyList<File>()
            override fun pin(dir: File, pictures: List<File>): String {
                pinned += dir to pictures
                return "Pinned 1 to Buch."
            }
        }
        val state = PracticeState(FileLib(settingsDir), boards = boards)
        assertEquals(listOf(BoardRef("Buch", dir)), state.boards())
        state.pin(dir, listOf(File(dir, "a.jpg")))
        assertEquals(listOf(dir to listOf(File(dir, "a.jpg"))), pinned)
        assertEquals("Pinned 1 to Buch.", state.pinNotice)
    }

    @Test
    fun freshCycleForgetsOnlyTheSelectedImagesSeenState() {
        makeImages("a.jpg", "b.jpg", "c.jpg")
        // b was seen in some earlier session and is NOT part of the selection.
        files.practice.setSeen(dir, setOf("b.jpg"))

        val state = newState()
        state.selectFolder(dir)
        state.toggleChosen(File(dir, "b.jpg")) // selection = {a, c}
        state.start()
        assertEquals(2, state.pool.size)

        // Draw through the whole selection -> triggers a fresh cycle for {a, c} only.
        state.next()
        state.next()

        val seen = files.practice.seen(dir)
        assertTrue("b.jpg" in seen, "unselected image must keep its seen state")
        assertTrue("a.jpg" !in seen && "c.jpg" !in seen, "selected images were reset for the new cycle")
        assertEquals(setOf("a.jpg", "c.jpg"), state.pool.map { it.name }.toSet())
    }

    @Test
    fun boardSessionUsesTheExplicitPoolAndRestoresPracticeAfterwards() {
        makeImages("a.jpg", "b.jpg")
        val state = newState()
        state.selectFolder(dir)

        val boardRoot = Files.createTempDirectory("actiondraw-boardroot").toFile()
        try {
            val sub = File(boardRoot, "wings").apply { mkdirs() }
            val w1 = File(sub, "w1.jpg").apply { createNewFile() }
            val w2 = File(sub, "w2.jpg").apply { createNewFile() }

            state.startBoardSession(boardRoot, listOf(w1, w2))
            // Board sessions run in their own window; the main screen is left alone.
            assertEquals(PracticePage.Session, state.windowPage)
            assertEquals(PracticePage.Menu, state.page, "the room in the main window is left as it was")
            assertEquals(setOf("w1.jpg", "w2.jpg"), state.pool.map { it.name }.toSet())

            state.next() // marks the first pose seen -> key must be the relative path
            val seen = files.practice.seen(boardRoot)
            assertTrue(seen.isNotEmpty() && seen.all { it.startsWith("wings/") }, "expected relative keys, got $seen")

            state.stop()
            assertEquals(PracticePage.Summary, state.windowPage)

            state.start() // "Go again" replays the board pool, not the practice folder
            assertEquals(PracticePage.Session, state.windowPage)
            assertEquals(setOf("w1.jpg", "w2.jpg"), state.pool.map { it.name }.toSet())
            state.stop()

            state.backToMenu() // closes the session window and restores practice state
            assertEquals(null, state.windowPage)
            assertEquals(dir.absolutePath, state.folder?.absolutePath, "practice folder restored")
        } finally {
            boardRoot.deleteRecursively()
        }
    }

    @Test
    fun lastFolderIsRememberedAcrossRestarts() {
        makeImages("a.jpg", "b.jpg")
        newState().selectFolder(dir) // "previous run"

        val restarted = newState() // fresh app start, same config dir
        assertEquals(dir.absolutePath, restarted.folder?.absolutePath)
        assertEquals(2, restarted.totalCount) // images were scanned, so Start is usable right away
    }

    @Test
    fun aLastFolderThatNoLongerExistsDrawsNothingAndIsKept() {
        files.preferences.setLastFolder(File(dir, "deleted-since-last-run"))

        val restarted = newState()
        assertNull(restarted.folder)
        assertEquals(0, restarted.totalCount)
        assertEquals(listOf(File(dir, "deleted-since-last-run").absolutePath), restarted.sources.map { it.dir.absolutePath }, "not forgotten: it may be back")
    }

    // ---- Redo flags ----

    @Test
    fun aRedoFlagSetDuringAPoseSurvivesMovingOnAndStopping() {
        makeImages("a.jpg", "b.jpg", "c.jpg")
        val state = newState()
        state.selectFolder(dir)
        state.start()
        val flagged = state.currentImage!!
        state.toggleRedoCurrent()
        state.next()
        state.toggleRedoCurrent() // the second pose too, and then stop on it
        val second = state.currentImage!!
        state.stop()
        assertEquals(setOf(flagged, second), state.sessionFlaggedFiles.toSet(), "flagged for another go, not for nothing")
        assertEquals(setOf(flagged.name, second.name), files.practice.redo(dir), "and kept on disk")
    }

    @Test
    fun aRedoFlagFromAnEarlierSessionClearsOnceThePictureIsRedrawn() {
        makeImages("a.jpg", "b.jpg")
        val state = newState()
        state.selectFolder(dir)
        state.start()
        val flagged = state.currentImage!!
        state.toggleRedoCurrent()
        state.stop()

        state.start()
        assertEquals(flagged, state.currentImage, "a flagged picture comes first")
        state.next()
        assertTrue(files.practice.redo(dir).isEmpty(), "redrawn: the flag has done its job")
    }
}

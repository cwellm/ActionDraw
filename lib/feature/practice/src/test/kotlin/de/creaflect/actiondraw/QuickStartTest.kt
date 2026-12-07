package de.creaflect.actiondraw

import de.creaflect.actiondraw.board.BoardRef
import de.creaflect.actiondraw.board.BoardSource
import de.creaflect.actiondraw.practice.PracticePage
import de.creaflect.actiondraw.practice.PracticeState
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The quick start (F12.4): any number of folders and boards drawn from together, kept with which
 * are on; their pictures read as they are each time, chosen all, some or one — and seen and redo
 * kept with each source, as before.
 */
class QuickStartTest {
    private val root: File = Files.createTempDirectory("quick-start").toFile()
    private val config = File(root, "config").apply { mkdirs() }
    private val hands = File(root, "Hands").apply { mkdirs() }
    private val poses = File(root, "Poses").apply { mkdirs() }

    @AfterTest
    fun cleanup() {
        root.deleteRecursively()
    }

    private fun pictures(dir: File, vararg names: String): List<File> = names.map { File(dir, it).apply { createNewFile() } }

    private fun state(boards: BoardSource = BoardSource.None) = PracticeState(FileLib(config), boards = boards)

    private fun names(files: Collection<File>) = files.map { it.name }.toSet()

    @Test
    fun twoFoldersAreDrawnFromTogetherEachKeepingItsOwnSeenAndRedo() {
        pictures(hands, "h1.jpg", "h2.jpg")
        pictures(poses, "p1.jpg")
        val state = state()
        state.addFolder(hands)
        state.addFolder(poses)
        assertEquals(3, state.totalCount)
        assertEquals(listOf("Hands", "Poses"), state.groups.map { it.name }, "a group under each source's name")

        state.start()
        repeat(3) {
            if (state.currentImage!!.parentFile == poses) state.toggleRedoCurrent()
            state.next()
        }
        val lib = FileLib(config)
        assertEquals(setOf("p1.jpg"), lib.practice.redo(poses), "redo kept with its own folder")
        assertTrue(lib.practice.redo(hands).isEmpty())
        assertTrue(lib.practice.seen(hands).all { it.startsWith("h") } && lib.practice.seen(poses).all { it.startsWith("p") }, "and seen too")
    }

    @Test
    fun theSourcesAreKeptWithWhichAreOnAndTheChoiceIsNot() {
        val (h1) = pictures(hands, "h1.jpg", "h2.jpg")
        pictures(poses, "p1.jpg")
        val state = state()
        state.addFolder(hands)
        state.addFolder(poses)
        state.switch(state.sources.last(), on = false)
        state.chooseOnly(h1)
        assertEquals(2, state.totalCount, "a source switched off brings nothing")

        val next = state()
        assertEquals(listOf(true, false), next.sources.map { it.on }, "kept, on and off")
        assertEquals(2, next.totalCount)
        assertNull(next.selection, "the pictures are chosen anew each time")

        next.remove(next.sources.last())
        assertEquals(listOf(hands.absolutePath), state().sources.map { it.dir.absolutePath }, "taken off the list")
        assertTrue(File(poses, "p1.jpg").exists(), "and nothing in it touched")
    }

    @Test
    fun aFolderIsReadAsItIsEachTimeThePickerOpens() {
        val (h1) = pictures(hands, "h1.jpg", "h2.jpg")
        val state = state()
        state.addFolder(hands)
        assertEquals(2, state.totalCount)

        pictures(hands, "h3.jpg")
        h1.delete()
        state.openPicker()
        assertEquals(PracticePage.Picker, state.page)
        assertEquals(setOf("h2.jpg", "h3.jpg"), names(state.images), "added since: there; taken away: gone")
    }

    @Test
    fun aClickChoosesOneCtrlAddsOrTakesAwayShiftChoosesARun() {
        val (a, b, c, d) = pictures(hands, "a.jpg", "b.jpg", "c.jpg", "d.jpg")
        val state = state()
        state.addFolder(hands)

        state.chooseOnly(b)
        assertEquals(setOf("b.jpg"), names(state.candidates), "a click: that one alone")
        state.toggleChosen(d)
        assertEquals(setOf("b.jpg", "d.jpg"), names(state.candidates), "Ctrl+click adds")
        state.toggleChosen(b)
        assertEquals(setOf("d.jpg"), names(state.candidates), "and takes away")

        state.chooseOnly(b)
        state.chooseRun(d)
        assertEquals(setOf("b.jpg", "c.jpg", "d.jpg"), names(state.candidates), "Shift+click: the run from the last one clicked")
        state.chooseRun(a)
        assertEquals(setOf("a.jpg", "b.jpg"), names(state.candidates), "and back the other way, from the same one")
        state.chooseOnly(a)
        state.chooseRun(d)
        assertNull(state.selection, "every picture chosen is all of them")
    }

    @Test
    fun aSourceIsChosenAtATime() {
        pictures(hands, "h1.jpg", "h2.jpg")
        pictures(poses, "p1.jpg")
        val state = state()
        state.addFolder(hands)
        state.addFolder(poses)
        val (handsGroup, posesGroup) = state.groups

        state.chooseGroup(posesGroup, chosen = false)
        assertEquals(setOf("h1.jpg", "h2.jpg"), names(state.candidates))
        assertEquals(0, state.chosenIn(posesGroup))
        state.chooseNone()
        state.chooseGroup(posesGroup, chosen = true)
        assertEquals(setOf("p1.jpg"), names(state.candidates))
        assertEquals(0, state.chosenIn(handsGroup))
        state.chooseAll()
        assertNull(state.selection)
    }

    @Test
    fun aSinglePictureIsAWholeSession() {
        val (_, h2) = pictures(hands, "h1.jpg", "h2.jpg")
        val state = state()
        state.addFolder(hands)

        state.startWith(h2)
        assertEquals(PracticePage.Session, state.page, "drawn at once")
        assertEquals(h2, state.currentImage)
        state.next()
        assertEquals(h2, state.currentImage, "and again: it is the whole session")
    }

    @Test
    fun aPictureInTwoSourcesIsDrawnOnce() {
        val (h1) = pictures(hands, "h1.jpg", "h2.jpg")
        val boardDir = File(root, "Board").apply { mkdirs() }
        val boards = object : BoardSource {
            override fun available() = listOf(BoardRef("Wings", boardDir))
            override fun pictures(dir: File) = if (dir == boardDir) listOf(h1) else emptyList()
            override fun pin(dir: File, pictures: List<File>) = ""
        }
        val state = state(boards)
        state.addFolder(hands)
        state.addBoard(BoardRef("Wings", boardDir))
        assertEquals(2, state.totalCount, "the board's copy of it is the folder's picture already")
        assertEquals(listOf("Hands", "Wings"), state.groups.map { it.name })
        assertEquals("Hands + Wings", state.drawingFrom)
    }

    @Test
    fun theTimingAndTheLensAsLastSetComeBackAfterARestart() {
        pictures(hands, "h1.jpg")
        val state = state()
        state.addFolder(hands)
        state.intervalSeconds = 45
        state.autoAdvance = false
        state.lens.viewMode = ViewMode.NOTAN
        state.rampPlan = SessionPlans.LONG_STUDIES
        state.start()

        val next = state()
        assertEquals(SessionPlans.LONG_STUDIES, next.rampPlan, "the plan too, kept the first time it is set")
        assertEquals(45, next.intervalSeconds)
        assertEquals(false, next.autoAdvance)
        assertEquals(ViewMode.NOTAN, next.lens.viewMode)
    }

    @Test
    fun whatWasDrawnFromBeforeIsWhatTheSourcesStartWith() {
        val boardDir = File(root, "Board").apply { mkdirs() }
        FileLib(config).preferences.setLastFolder(hands)
        FileLib(config).preferences.setPracticeBoard(boardDir)

        assertEquals(
            listOf(DrawingSource(hands, on = false), DrawingSource(boardDir, board = true, on = true)),
            state().sources,
            "the folder kept beside the board it gave way to",
        )
    }

    @Test
    fun theQuickStartIsThePickerButNotOverARunningSession() {
        pictures(hands, "h1.jpg")
        val state = state()
        state.addFolder(hands)
        state.quickStart()
        assertEquals(PracticePage.Picker, state.page)

        state.start()
        state.quickStart()
        assertEquals(PracticePage.Session, state.page, "a session running is not left for it")
    }
}

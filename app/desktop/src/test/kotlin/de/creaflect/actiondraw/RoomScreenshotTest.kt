package de.creaflect.actiondraw

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import de.creaflect.actiondraw.board.BoardLayouts
import de.creaflect.actiondraw.board.NoteKind
import de.creaflect.actiondraw.collage.Spot
import de.creaflect.actiondraw.collage.Tool
import de.creaflect.actiondraw.colour.Rule
import de.creaflect.actiondraw.colour.View
import de.creaflect.actiondraw.colour.Wheel
import de.creaflect.actiondraw.lens.LensLayout
import de.creaflect.actiondraw.practice.PracticePage
import de.creaflect.actiondraw.ui.Atelier
import de.creaflect.actiondraw.ui.Exercise
import de.creaflect.actiondraw.ui.Form
import de.creaflect.actiondraw.ui.LocalDrawnOnProcessor
import de.creaflect.actiondraw.ui.Optic
import de.creaflect.actiondraw.ui.PalettePencil
import de.creaflect.actiondraw.ui.ProvideAtelier
import de.creaflect.actiondraw.ui.chooseExercise
import de.creaflect.sketch.Lead
import de.creaflect.sketch.PageSize
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.awt.BasicStroke
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every room as the app shows it (F9.9): the whole shell — the room, its pigment line, the
 * dialogs' layer — at the window's starting size, chosen and running. Each is saved to
 * `build/screenshots` to be looked at, and held to what must be true of every screen: no label
 * cut off at the bottom or losing lines without a "…" (Text clips what overflows its box, and a
 * too-tight row did that to every toolbar label once), and the room's line along the top.
 *
 * Pixel-exact goldens are left out on purpose: a font or Skia update would fail them all at once
 * without anything being wrong.
 */
@OptIn(ExperimentalTestApi::class)
class RoomScreenshotTest {
    private val root: File = Files.createTempDirectory("rooms").toFile()
    private val out = File("build/screenshots").apply { mkdirs() }

    @AfterTest
    fun cleanup() {
        root.deleteRecursively()
    }

    /**
     * The rooms as `main` puts them together — the same [Rooms] — on folders of their own; of a
     * person asked where their things live long ago, unless [asked] is false: a first start.
     */
    private inner class World(asked: Boolean = true) {
        val rooms = Rooms(FileLib(File(root, "config").apply { mkdirs() }).also { if (asked) it.preferences.setLibraryAsked() })
        val app = rooms.app
        val practice = rooms.practice
        val boards = rooms.boards
        val concepts = rooms.concepts
        val sketch = rooms.sketch

        init {
            concepts.setConceptsHomeDir(File(root, "concepts").apply { mkdirs() })
            boards.setBoardsHomeDir(File(root, "boards").apply { mkdirs() })
            sketch.setSketchesHomeDir(File(root, "sketches").apply { mkdirs() })
        }

        // A test draws every frame on the processor, as a window drawn in software does.
        fun show(test: ComposeUiTest) = test.setContent {
            ProvideAtelier {
                CompositionLocalProvider(LocalDrawnOnProcessor provides true) {
                    App(rooms, isFullscreen = false, onToggleFullscreen = {}, setFullscreen = {})
                }
            }
        }
    }

    /** A picture to draw from: a figure on a squared ground, so a glass's bending shows. */
    private fun picture(file: File, tint: Int = 0xE8DCC8): File {
        val img = BufferedImage(600, 400, BufferedImage.TYPE_INT_RGB)
        img.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            paint = java.awt.GradientPaint(0f, 0f, java.awt.Color(tint), 0f, 400f, java.awt.Color(0x9C8B74))
            fillRect(0, 0, 600, 400)
            color = java.awt.Color(0x5A4E42)
            for (x in 0..600 step 25) drawLine(x, 0, x, 400)
            for (y in 0..400 step 25) drawLine(0, y, 600, y)
            color = java.awt.Color(0x3B2F28)
            fillOval(275, 60, 50, 60)
            stroke = BasicStroke(9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            drawLine(300, 120, 295, 240); drawLine(295, 240, 255, 350); drawLine(295, 240, 345, 340)
            drawLine(298, 150, 240, 200); drawLine(298, 150, 370, 135)
            dispose()
        }
        file.parentFile.mkdirs()
        ImageIO.write(img, "png", file)
        return file
    }

    private fun ComposeUiTest.shoot(name: String, room: Room?) {
        val png = Image.makeFromBitmap(onAllNodes(isRoot()).onFirst().captureToImage().asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!
        File(out, "$name.png").writeBytes(png.bytes)
        val texts = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
        val cut = texts.mapNotNull { node ->
            val results = ArrayList<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            val layout = results.firstOrNull() ?: return@mapNotNull null
            // Cut: lower than its box lets it be, or lines past maxLines dropped without a "…" to
            // say so. A line ended in "…" on purpose is not cut.
            val clipped = layout.size.height < layout.multiParagraph.height
            val dropped = layout.multiParagraph.didExceedMaxLines && layout.layoutInput.overflow != TextOverflow.Ellipsis
            if (clipped || dropped) layout.layoutInput.text.text else null
        }
        assertTrue(cut.isEmpty(), "$name: cut off at the bottom: $cut")
        if (room != null) onNodeWithTag("room-line-${room.name.lowercase()}").assertExists("$name: the room's line")
    }

    /** How bright the pose's picture is on screen, 0..1, the mean of its pixels. */
    private fun ComposeUiTest.referenceBrightness(): Float {
        val map = onNodeWithTag("reference").captureToImage().toPixelMap()
        var sum = 0f
        for (y in 0 until map.height step 4) for (x in 0 until map.width step 4) map[x, y].let { sum += (it.red + it.green + it.blue) / 3f }
        return sum / (((map.height + 3) / 4) * ((map.width + 3) / 4))
    }

    private fun window(block: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width = 1120, height = 770) { block() }

    @Test
    fun whereYourThingsAreOnTheFirstStart() = window {
        val world = World(asked = false)
        world.show(this)
        mainClock.advanceTimeBy(1000)
        onNodeWithTag("library-choose").assertExists("the page opens by itself, asking")
        shoot("00-where-your-things-are", null)
    }

    @Test
    fun thePalette() = window {
        val world = World()
        world.show(this)
        mainClock.advanceTimeBy(1000)
        shoot("01-palette", null)
        world.app.selectRoom(Room.BOARDS)
        mainClock.advanceTimeBy(1000)
        shoot("02-palette-boards", null)
    }

    @Test
    fun theQuickStartFromThePencil() = window {
        val world = World()
        val hands = File(root, "Hands")
        val poses = File(root, "Poses")
        repeat(3) { picture(File(hands, "hand$it.png"), tint = 0xE8DCC8 - it * 0x0A0A0A) }
        repeat(2) { picture(File(poses, "pose$it.png"), tint = 0xD8E0E8) }
        world.practice.addFolder(hands)
        world.practice.addFolder(poses)
        world.show(this)
        mainClock.advanceTimeBy(1000)
        // The pencil's middle, as it lies beside the palette.
        val a = Math.toRadians(PalettePencil.DEGREES.toDouble())
        val tip = Offset(PalettePencil.LEFT.value * density.density, 770f - PalettePencil.ABOVE_BOTTOM.value * density.density)
        val middle = tip + Offset(150f * density.density * kotlin.math.cos(a).toFloat(), 150f * density.density * kotlin.math.sin(a).toFloat())
        onNodeWithTag("palette-pencil").performMouseInput { click(middle) }
        // In small steps: one long jump of the test clock runs the bloom's delays before the frame that starts it.
        repeat(25) { mainClock.advanceTimeBy(100) }
        assertEquals(Screen.Practice, world.app.screen, "the pencil picked up: into the Practice room")
        assertEquals(PracticePage.Picker, world.practice.page, "straight to its pictures")
        world.practice.chooseOnly(File(hands, "hand1.png"))
        world.practice.toggleChosen(File(poses, "pose0.png"))
        mainClock.advanceTimeBy(500)
        shoot("03a-quick-start", Room.PRACTICE)
    }

    @Test
    fun theStagedStudyChosen() = window {
        val world = World()
        val pictures = File(root, "pictures")
        repeat(2) { picture(File(pictures, "pose$it.png")) }
        world.practice.selectFolder(pictures)
        world.practice.chooseExercise(Exercise.STAGED)
        world.app.showPractice()
        world.show(this)
        mainClock.advanceTimeBy(500)
        onNodeWithTag("stages").performScrollTo()
        mainClock.advanceTimeBy(300)
        shoot("03c-practice-staged", Room.PRACTICE)
    }

    @Test
    fun theFlickerChosenAndRunning() = window {
        val world = World()
        val pictures = File(root, "pictures")
        picture(File(pictures, "pose0.png"))
        picture(File(pictures, "pose1.png"), tint = 0xC8D8E8)
        world.practice.selectFolder(pictures)
        world.practice.chooseExercise(Exercise.FLICKER)
        world.app.showPractice()
        world.show(this)
        mainClock.advanceTimeBy(500)
        onNodeWithTag("flicker").performScrollTo()
        mainClock.advanceTimeBy(300)
        shoot("03d-practice-flicker", Room.PRACTICE)

        mainClock.autoAdvance = false // a running pose ticks for ever
        world.practice.start()
        mainClock.advanceTimeBy(300)
        shoot("04f-session-flicker", null)
        world.practice.swap()
        mainClock.advanceTimeBy(100)
        shoot("04g-session-flicker-partner", null)
    }

    @Test
    fun theComparison() = window {
        val world = World()
        val pictures = File(root, "pictures")
        val pose = picture(File(pictures, "pose0.png"))
        // "My drawing": the same figure, a little off — wider at the shoulders, on paper.
        val drawing = File(root, "my drawing.png")
        val img = BufferedImage(600, 400, BufferedImage.TYPE_INT_RGB)
        img.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            paint = java.awt.Color(0xF4EFE6)
            fillRect(0, 0, 600, 400)
            color = java.awt.Color(0x2B4A7A)
            stroke = BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            drawOval(272, 64, 52, 58)
            drawLine(300, 122, 300, 245); drawLine(300, 245, 250, 352); drawLine(300, 245, 352, 345)
            drawLine(300, 152, 228, 196); drawLine(300, 152, 384, 128)
            dispose()
        }
        ImageIO.write(img, "png", drawing)
        world.practice.selectFolder(pictures)
        world.rooms.lib.attempts.add(pose, drawing, seconds = 300)
        world.practice.openCompare(pose)
        world.app.showPractice()
        world.show(this)
        mainClock.advanceTimeBy(800)
        shoot("03e-compare", Room.PRACTICE)
    }

    @Test
    fun aPoseInPhases() = window {
        val world = World()
        val pictures = File(root, "pictures")
        repeat(2) { picture(File(pictures, "pose$it.png")) }
        world.practice.selectFolder(pictures)
        world.practice.rampPlan = SessionPlan(
            "Staged",
            listOf(RampStep(90, 2, listOf(PosePhase(30, Showing.Through(ViewMode.NOTAN)), PosePhase(30, Showing.Through(ViewMode.EDGE)), PosePhase(30, Showing.Picture)))),
        )
        // The screen first, then the pose: a running pose ticks for ever, so the screen would never be still to start on.
        world.app.showPractice()
        world.show(this)
        mainClock.advanceTimeBy(500)
        mainClock.autoAdvance = false
        world.practice.start()
        repeat(40) { world.practice.tick() } // into the second phase: edge, the gaps either side of it
        mainClock.advanceTimeBy(1000)
        shoot("04c-session-phases", null)
        // Across into the third: the picture dips as the next lens comes on, and comes back.
        repeat(20) { world.practice.tick() }
        mainClock.advanceTimeBy(80)
        val dipped = referenceBrightness()
        shoot("04d-session-phase-dip", null)
        mainClock.advanceTimeBy(1000)
        val back = referenceBrightness()
        shoot("04e-session-phase-back", null)
        assertTrue(dipped < back * 0.7f, "the picture dips as the next stage's lens comes on, and comes back: $dipped then $back")
    }

    @Test
    fun practiceChosenAndRunningWithTheGlass() = window {
        val world = World()
        val pictures = File(root, "pictures")
        repeat(3) { picture(File(pictures, "pose$it.png")) }
        world.practice.selectFolder(pictures)
        world.app.showPractice()
        world.show(this)
        mainClock.advanceTimeBy(500)
        shoot("03-practice", Room.PRACTICE)
        world.practice.start()
        mainClock.autoAdvance = false // a running pose ticks for ever
        mainClock.advanceTimeBy(1500)
        shoot("04-session", null)
        // Zoomed into the figure's head and shoulders, the part is the picture: here in notan, with the thirds over it.
        val lens = world.practice.lens
        lens.zoomInto(world.practice.currentImage, 0.35f, 0.1f, 0.65f, 0.55f)
        lens.viewMode = ViewMode.NOTAN
        lens.gridMode = GridMode.THIRDS
        mainClock.advanceTimeBy(500)
        shoot("04b-session-zoomed", null)
        lens.showWhole()
        lens.viewMode = ViewMode.NONE
        lens.gridMode = GridMode.OFF
        world.practice.lens.glass.choose(Optic.CONVEX)
        val reference = onNodeWithTag("reference")
        val size = reference.fetchSemanticsNode().size
        reference.performMouseInput { moveTo(Offset(size.width * 0.5f, size.height * 0.35f)) }
        mainClock.advanceTimeBy(200)
        shoot("05-session-glass-in-hand", null)
        reference.performMouseInput { click(Offset(size.width * 0.5f, size.height * 0.35f)) }
        repeat(5) { mainClock.advanceTimeByFrame() }
        mainClock.advanceTimeBy(1000)
        shoot("06-session-glass-down", null)
        world.practice.stop()
        mainClock.advanceTimeBy(500)
        shoot("07-summary", Room.PRACTICE)
    }

    @Test
    fun boardsListedAndOpen() = window {
        val world = World()
        val home = File(root, "boards")
        // Two more boards first, so the list has a shelf of covers.
        listOf("Hands" to 0xE6C9B8, "Faces" to 0xD8D2E8).forEach { (name, tint) ->
            world.boards.createBoard(home, name)
            world.boards.importExternal(listOf(picture(File(world.boards.root!!, "cover.png"), tint)))
        }
        world.boards.createBoard(home, "Drachenbuch")
        val board = world.boards.root!!
        val files = listOf(0xE8DCC8, 0xC9D8C0, 0xE6C9B8, 0xD8D2E8).mapIndexed { i, tint -> picture(File(board, "p$i.png"), tint) }
        File(board, "p3.sketch.json").writeText("{}")
        world.boards.importExternal(files)
        val items = world.boards.board!!.items
        world.boards.clickItem(items[0].id, ctrl = false, shift = false)
        world.boards.clickItem(items[1].id, ctrl = true, shift = false)
        world.boards.groupSelection("Wings")
        world.boards.saveNote(null, "line of action first", NoteKind.POSTIT)
        world.boards.saveNote(null, "# Wing studies\nFold, spread, glide.", NoteKind.DOCUMENT)
        world.boards.saveLink(null, "https://example.org/wings", "How wings fold")
        // A concept linked onto the board: its cards are borrowed, and wear its tab.
        world.concepts.createConcept("Drache", "creature")
        world.concepts.addPictures(listOf(picture(File(root, "drache.png"), 0xC9D8C0)))
        world.boards.linkConcept(world.concepts.concept!!.id)
        world.app.showBoard()
        world.boards.setTheme("plain")
        world.boards.setLayout(BoardLayouts.FREE)
        world.boards.clickItem(items[2].id, ctrl = false, shift = false)
        world.show(this)
        mainClock.advanceTimeBy(1500)
        shoot("08-board-free", Room.BOARDS)
        // The ring on a right click; Esc puts it away.
        onNodeWithTag("card-${items[2].id}").performMouseInput { rightClick(center) }
        mainClock.advanceTimeBy(300)
        shoot("08-board-ring", Room.BOARDS)
        // Past eight ways out the ring grows, neighbours 84 dp apart: a ninth at the same radius (64 dp)
        // covered its neighbour's label, and as far apart as eight are (72 dp) the end of "Sketch over".
        val ringButton = SemanticsMatcher("a button on the ring") { node ->
            node.config.getOrNull(SemanticsProperties.TestTag).let { it != null && it.startsWith("ring-") && it != "ring-menu" && it != "ring-more" }
        }
        val centres = onAllNodes(ringButton).fetchSemanticsNodes().map { it.boundsInRoot.center / density.density }
        assertTrue(centres.size >= 9, "every way out on the ring: ${centres.size}")
        val nearest = centres.indices.flatMap { i -> (i + 1 until centres.size).map { j -> (centres[i] - centres[j]).getDistance() } }.min()
        assertTrue(nearest >= 80f, "buttons on the ring $nearest dp apart")
        onNodeWithTag("ring-menu").performKeyInput { pressKey(androidx.compose.ui.input.key.Key.Escape) }
        mainClock.advanceTimeBy(300)
        world.boards.setLayout(BoardLayouts.GRID)
        mainClock.advanceTimeBy(1000)
        shoot("09-board-grid-plain", Room.BOARDS)
        world.boards.setTheme("cork")
        mainClock.advanceTimeBy(1000)
        shoot("09-board-grid-cork", Room.BOARDS)
        world.boards.closeBoard()
        world.boards.openBoardList()
        mainClock.advanceTimeBy(1000)
        // The tiles are read off the disk away from the screen: wait for them, not for the clock.
        repeat(100) {
            if (onAllNodesWithTag("shelf", useUnmergedTree = true).fetchSemanticsNodes().size == 3) return@repeat
            Thread.sleep(50)
            mainClock.advanceTimeBy(50)
        }
        assertEquals(3, onAllNodesWithTag("shelf", useUnmergedTree = true).fetchSemanticsNodes().size, "three boards on the shelf")
        shoot("10-board-list", Room.BOARDS)
    }

    @Test
    fun conceptsListedAndOpen() = window {
        val world = World()
        world.concepts.createConcept("Drache", "creature")
        world.concepts.addPictures(listOf(picture(File(root, "drache.png"), 0xC9D8C0)))
        world.show(this)
        mainClock.advanceTimeBy(1000)
        shoot("11-concept", Room.CONCEPTS)
        world.concepts.closeConcept()
        world.concepts.openList()
        mainClock.advanceTimeBy(1000)
        shoot("12-concept-list", Room.CONCEPTS)
    }

    @Test
    fun sketchAtRestAndDrawing() = window {
        val world = World()
        world.sketch.newSketch(PageSize.pixels(1200, 850))
        world.app.enter(Screen.Sketch)
        world.show(this)
        mainClock.advanceTimeBy(500)
        world.sketch.fit()
        mainClock.advanceTimeBy(200)
        val s = world.sketch
        fun line(x0: Float, y0: Float, x1: Float, y1: Float, lift: Boolean = true) {
            var t = 10_000_000_000L
            s.mouseDown(s.panX + x0 * s.zoom, s.panY + y0 * s.zoom, t)
            for (i in 1..40) {
                t += 6_000_000L
                s.mouseMove(s.panX + (x0 + (x1 - x0) * i / 40) * s.zoom, s.panY + (y0 + (y1 - y0) * i / 40) * s.zoom, t)
            }
            if (lift) s.mouseUp()
        }
        s.setLead(Lead.MEDIUM)
        line(200f, 700f, 1000f, 690f)
        line(500f, 200f, 470f, 680f)
        mainClock.advanceTimeBy(300)
        shoot("13-sketch", Room.SKETCH)
        // A stroke held: the header, the tray and the paper step back.
        line(600f, 300f, 800f, 420f, lift = false)
        mainClock.advanceTimeBy(2500)
        shoot("14-sketch-drawing", Room.SKETCH)
        s.mouseUp()
    }

    @Test
    fun theLensRoomEmptyAloneBesideAndThroughTwoLenses() = window {
        val world = World()
        val lens = world.rooms.lens
        world.app.enter(Screen.Lens)
        world.show(this)
        mainClock.advanceTimeBy(500)
        shoot("15-lens-empty", Room.LENS)
        lens.open(picture(File(root, "pose.png")))
        lens.first.viewMode = ViewMode.NOTAN
        // The picture is decoded off the UI thread: real time, and the clock stepped with it.
        for (i in 0 until 50) {
            if (onAllNodesWithTag("reference").fetchSemanticsNodes().isNotEmpty()) break
            Thread.sleep(100)
            mainClock.advanceTimeBy(100)
        }
        mainClock.advanceTimeBy(500)
        shoot("16-lens-notan", Room.LENS)
        lens.arrange(LensLayout.BESIDE)
        mainClock.advanceTimeBy(500)
        shoot("17-lens-beside", Room.LENS)
        // The layout chosen is one of Material's buttons: in the app, Material's colours are the room's.
        val glow = Atelier.pigmentOf(Room.LENS).glow
        val chip = onNodeWithTag("lens-layout-beside").captureToImage().toPixelMap()
        val lit = chip[(6 * density.density).toInt(), chip.height / 2]
        assertTrue(abs(lit.red - glow.red) < 0.04f && abs(lit.green - glow.green) < 0.04f && abs(lit.blue - glow.blue) < 0.04f, "Payne's grey, not Practice's orange: $lit")
        lens.arrange(LensLayout.TWO)
        lens.choose(de.creaflect.actiondraw.lens.LensSide.SECOND)
        mainClock.advanceTimeBy(500)
        shoot("18-lens-two", Room.LENS)
        // The glass laid over the whole picture, bending it about a point off the middle.
        lens.arrange(LensLayout.ALONE)
        lens.first.viewMode = de.creaflect.actiondraw.ViewMode.NONE
        lens.first.glass.choose(Optic.FISHEYE)
        lens.first.glass.spreadOver(0.4f, 0.35f)
        mainClock.advanceTimeBy(500)
        shoot("19-lens-glass-over-whole", Room.LENS)
    }

    /**
     * The picture on a form (F10.10), a block and a relief among them (F10.11, F10.12), in a lower
     * window: in a test every frame is drawn on the processor, four rays a pixel, and the full window
     * takes minutes a form. As wide as the app opens, so the header and the form's settings — the
     * block's sliders, the relief's heights — still have to fit without a label cut off.
     */
    @Test
    fun theLensRoomsForms() = runDesktopComposeUiTest(width = 1120, height = 560) {
        val world = World()
        val lens = world.rooms.lens
        world.app.enter(Screen.Lens)
        lens.open(picture(File(root, "pose.png")))
        world.show(this)
        for (i in 0 until 50) {
            if (onAllNodesWithTag("reference").fetchSemanticsNodes().isNotEmpty()) break
            Thread.sleep(100)
            mainClock.advanceTimeBy(100)
        }
        listOf(Form.SPHERE, Form.CHROME, Form.BLOCK, Form.RELIEF).forEachIndexed { i, form ->
            lens.first.form.choose(form)
            repeat(3) { mainClock.advanceTimeByFrame() }
            shoot("2$i-lens-form-" + form.name.lowercase(), Room.LENS)
        }
    }

    /**
     * The Collage room (F10.6): the bare mat inviting a picture, then pieces on it — one turned, one
     * flipped, the chosen one outlined with its handles — the pieces list beside it and a board's
     * pictures in the drawer under it; then one torn, two taped, and the scissors on their way across
     * the sky.
     */
    @Test
    fun theCollageRoom() = window {
        val world = World()
        val collage = world.rooms.collage
        // A board to draw from, in the drawer under the mat.
        world.boards.createBoard(File(root, "boards"), "Drachenbuch")
        world.boards.importExternal(listOf(0xB8C8D8, 0xE8DCC8, 0x9C8B74, 0xC9D8C0).mapIndexed { i, tint -> picture(File(world.boards.root!!, "p$i.png"), tint) })
        world.app.enter(Screen.Collage)
        world.show(this)
        repeat(5) {
            Thread.sleep(100)
            mainClock.advanceTimeBy(100)
        }
        shoot("25-collage-empty", Room.COLLAGE)
        val sky = collage.addPicture(picture(File(root, "sky.png"), 0xB8C8D8), Spot(700f, 480f))!!
        val pose = collage.addPicture(picture(File(root, "pose.png")), Spot(1180f, 700f))!!
        collage.select(pose.id)
        collage.turnBy(-12f)
        collage.addPicture(picture(File(root, "cliff.png"), 0x9C8B74), Spot(600f, 900f))
        collage.flip()
        collage.select(pose.id)
        // The pictures are read off the UI thread: real time, and the clock stepped with it.
        repeat(10) {
            Thread.sleep(100)
            mainClock.advanceTimeBy(100)
        }
        shoot("26-collage-pieces", Room.COLLAGE)
        assertEquals(sky.id, collage.collage.pieces.first().id)

        collage.select(null)
        collage.tear(listOf(Spot(150f, 760f), Spot(1050f, 800f)))
        collage.layTape(Spot(1000f, 520f), Spot(1160f, 490f))
        collage.choose(Tool.SCISSORS)
        collage.select(sky.id)
        collage.trace(listOf(Spot(450f, 300f), Spot(700f, 250f), Spot(760f, 330f), Spot(830f, 400f)))
        repeat(3) {
            Thread.sleep(100)
            mainClock.advanceTimeBy(100)
        }
        shoot("27-collage-cutting", Room.COLLAGE)
        assertEquals(listOf("sky", "pose", "cliff", "cliff, torn", "Tape"), collage.collage.pieces.map { it.name })
    }

    /**
     * The Lens room in a narrow window: the header folds its actions into menus rather than
     * pushing them past the window's edge or cutting their labels (F10.1).
     */
    @Test
    fun theLensRoomNarrow() = runDesktopComposeUiTest(width = 720, height = 560) {
        val world = World()
        val lens = world.rooms.lens
        world.app.enter(Screen.Lens)
        lens.open(picture(File(root, "pose.png")))
        lens.arrange(LensLayout.TWO)
        world.show(this)
        for (i in 0 until 50) {
            if (onAllNodesWithTag("reference").fetchSemanticsNodes().isNotEmpty()) break
            Thread.sleep(100)
            mainClock.advanceTimeBy(100)
        }
        mainClock.advanceTimeBy(500)
        shoot("24-lens-narrow", Room.LENS)
        val back = onNodeWithTag("lens-back").fetchSemanticsNode().boundsInRoot
        val window = onAllNodes(isRoot()).onFirst().fetchSemanticsNode().boundsInRoot
        assertTrue(back.right <= window.right + 0.5f, "the way back inside the window: ${back.right} of ${window.right}")
        onNodeWithTag("lens-layout-menu").assertExists()
    }

    /** The Colour room (M12): two monochromatic palettes on the painter's wheel, then a triad on light's, as its values. */
    @Test
    fun theColourRoomWithTwoPalettesAndAsValues() = window {
        val world = World()
        val colour = world.rooms.colour
        colour.setRule(Rule.MONOCHROMATIC)
        colour.addPalette()
        world.app.enter(Screen.Colour)
        world.show(this)
        mainClock.advanceTimeBy(500)
        shoot("20-colour", Room.COLOUR)
        colour.choose(0)
        colour.setRule(Rule.TRIAD)
        colour.useWheel(Wheel.LIGHT)
        colour.useView(View.VALUES)
        mainClock.advanceTimeBy(500)
        shoot("21-colour-values", Room.COLOUR)
        // The second round: a tonal ramp grown taller, a gradient, a custom palette locked together, as a deuteranope sees them.
        colour.useView(View.DEUTERANOPIA)
        colour.setRule(Rule.TONAL)
        colour.setHeight(0, 80f)
        colour.choose(1)
        colour.setRule(Rule.GRADIENT)
        colour.addPalette()
        colour.setRule(Rule.CUSTOM)
        colour.toggleLinked()
        mainClock.advanceTimeBy(500)
        shoot("22-colour-second-round", Room.COLOUR)
    }

    /** The Colour room's third round: the gamut mask on the wheel, and the workbench mixing blue into yellow as light and as paint. */
    @Test
    fun theColourRoomsMaskAndWorkbench() = window {
        val world = World()
        val colour = world.rooms.colour
        colour.toggleMask()
        colour.useMixFrom(de.creaflect.actiondraw.colour.Rgb.parseHex("#2040C0"))
        colour.useMixTo(de.creaflect.actiondraw.colour.Rgb.parseHex("#F0D020"))
        world.app.enter(Screen.Colour)
        world.show(this)
        mainClock.advanceTimeBy(500)
        shoot("23-colour-mask-and-mixing", Room.COLOUR)
    }
}

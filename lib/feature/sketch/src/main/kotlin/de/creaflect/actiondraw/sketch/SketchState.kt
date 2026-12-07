package de.creaflect.actiondraw.sketch

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import de.creaflect.actiondraw.Diagnostics
import de.creaflect.actiondraw.Home
import de.creaflect.actiondraw.Lib
import de.creaflect.actiondraw.Room
import de.creaflect.actiondraw.board.BoardRef
import de.creaflect.actiondraw.board.BoardSource
import de.creaflect.actiondraw.board.ConceptRef
import de.creaflect.actiondraw.board.ConceptSource
import de.creaflect.actiondraw.handoff.Handed
import de.creaflect.actiondraw.handoff.Handoff
import de.creaflect.actiondraw.handoff.Receiver
import de.creaflect.actiondraw.handoff.Route
import de.creaflect.actiondraw.moveHome
import de.creaflect.actiondraw.platform.FileDialogs
import de.creaflect.actiondraw.safeFileName
import de.creaflect.actiondraw.sketch.input.PenSample
import de.creaflect.actiondraw.sketch.input.PenSource
import de.creaflect.sketch.Brush
import de.creaflect.sketch.InputSample
import de.creaflect.sketch.Lead
import de.creaflect.sketch.PageSize
import de.creaflect.sketch.Paper
import de.creaflect.sketch.Pencils
import de.creaflect.sketch.SketchDocument
import de.creaflect.sketch.SketchSession
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.min

/** Which Live Sketch dialog is open. */
sealed class SketchEditor {
    data object NewSketch : SketchEditor()
    data object SaveAs : SketchEditor()
    data object ToBoard : SketchEditor()
    data object ToConcept : SketchEditor()
    data object Colour : SketchEditor()

    /** A name for the current lead as it is tuned, to keep it. */
    data object SavePreset : SketchEditor()

    /** Recent sketches, and a way to browse for one. */
    data object Open : SketchEditor()

    /** The sketch has unsaved strokes and something is about to replace it or close the app. */
    data class Confirm(val then: () -> Unit) : SketchEditor()
}

/**
 * Live Sketch's state: a sketch session from the engine, the brush, the view over the page
 * (zoom and pan), the pen source and its readouts, and saving — to a file, into a board, into a
 * concept. Samples arrive on whatever thread the pen source uses and are handed to the event
 * dispatch thread; a test calls [onPen] and the mouse functions directly.
 *
 * The sketch lives while the app runs: leaving the screen keeps it, coming back shows it again.
 * Only replacing it (a new sketch, opening another) or closing the app asks about unsaved strokes.
 */
class SketchState(
    private val lib: Lib,
    private val host: SketchHost,
    private val timestamp: () -> String = { LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm")) },
    /** The host's file dialogs, for Live Sketch's screens to ask with. */
    val dialogs: FileDialogs = FileDialogs.None,
    /** The boards a sketch is saved onto. */
    private val boards: BoardSource = BoardSource.None,
    /** The concepts a sketch is saved into. */
    private val concepts: ConceptSource = ConceptSource.None,
    /** Where the page can be taken into the other rooms: the Lens. */
    private val handoff: Handoff = Handoff.None,
) : Receiver {
    // ---- The sketch ----

    var session by mutableStateOf<SketchSession?>(null)
        private set

    /** The `.sketch.json` this sketch was saved to or opened from, or null while it has none. */
    var file by mutableStateOf<File?>(null)
        private set
    var title by mutableStateOf("Untitled")
        private set

    /** The page's size in words, for the toolbar: "A4 150 dpi", "1600 × 1200 px". */
    var pageName by mutableStateOf("")
        private set
    var brush by mutableStateOf(Brush(Lead.MEDIUM, size = 8f))
        private set
    var eraser by mutableStateOf(false)
        private set

    /** A soft eraser lifts part of the graphite per pass, like a rubber; a hard one all of it. */
    var eraserSoft by mutableStateOf(true)
        private set
    var recentColors by mutableStateOf(listOf(0xFF1A1A1A.toInt(), 0xFF8B2F1E.toInt(), 0xFF1F4E8C.toInt()))
        private set

    /** Bumped whenever the page changed, so the screen draws it again. */
    var tick by mutableStateOf(0)
        private set

    /** Bumped when the history changed (a stroke kept, undo, redo, save, a new page), so the toolbar follows. */
    var version by mutableStateOf(0)
        private set
    var editor by mutableStateOf<SketchEditor?>(null)
        private set
    var notice by mutableStateOf<String?>(null)

    /** A picture kept in view while sketching — the reference from a session. */
    var reference by mutableStateOf<File?>(null)
    var showPenPanel by mutableStateOf(false)
    var showTunables by mutableStateOf(false)

    /** Bumped when a preset is applied, so the Tune panel reads the lead's model again. */
    var tunablesVersion by mutableStateOf(0)
        private set

    /** Leads tuned and named, from the settings. */
    var presets by mutableStateOf(LeadPresets.parse(lib.preferences.leadPresetsJson()))
        private set

    /** A tilted pen shades with the side of the lead; off, every mark is drawn upright. */
    var tiltShading by mutableStateOf(lib.preferences.tiltShading())
        private set

    fun shadeWithTilt(on: Boolean) {
        tiltShading = on
        lib.preferences.setTiltShading(on)
    }

    /**
     * The reference from a session, shown on the page itself (F10.5, its first part): under the
     * strokes - between the paper and the graphite - or, [referenceOver], laid over them, at
     * [referenceStrength]. On screen only; a saved picture is the strokes on clean paper.
     */
    var referenceUnder by mutableStateOf(false)
    var referenceOver by mutableStateOf(false)
    var referenceStrength by mutableStateOf(0.3f)

    /** The preset applied last, until a knob moves. */
    var activePreset by mutableStateOf<String?>(null)
        private set

    val dirty: Boolean get() { version; return session?.dirty == true }
    val canUndo: Boolean get() { version; return session?.canUndo == true }
    val canRedo: Boolean get() { version; return session?.canRedo == true }

    /** What the next new page is, unless chosen otherwise: the last one chosen. */
    private var lastSize: PageSize = PageSize.a4(150)
    private var lastPaper: Int = 0xFFFFFFFF.toInt()
    private var lastTooth: Paper = Paper.MEDIUM

    // ---- The view: where the page is on screen ----

    var zoom by mutableStateOf(1f)
        private set

    /** The page's top-left corner in view pixels. */
    var panX by mutableStateOf(0f)
        private set
    var panY by mutableStateOf(0f)
        private set
    var viewSize: IntSize = IntSize.Zero
        private set

    /** Where the view sits in the window, in pixels; pen samples are window-relative. */
    var viewOrigin: Offset = Offset.Zero
    var spaceHeld by mutableStateOf(false)

    // ---- The pen ----

    var sourceName by mutableStateOf<String?>(null)
        private set
    var penStatus by mutableStateOf("Mouse only — no pen source on this machine.")
        private set

    /** The last key or wheel event the sketch screen saw, in words — the Pen panel shows it, so what a dial sends can be read off. */
    var lastInput by mutableStateOf<String?>(null)
    var last by mutableStateOf<PenSample?>(null)
        private set
    var sampleCount by mutableStateOf(0)
        private set
    var rateHz by mutableStateOf(0)
        private set
    var recording by mutableStateOf(false)
        private set
    var recordedTo by mutableStateOf<File?>(null)
        private set

    private var source: PenSource? = null
    private val recentTimes = ArrayDeque<Long>()

    // State, not plain fields: whether a stroke is live is what makes the chrome step back.
    private var penDrawing by mutableStateOf(false)
    private var mouseDrawing by mutableStateOf(false)

    /** A stroke is being drawn, by the pen or the mouse. */
    val drawing: Boolean get() = penDrawing || mouseDrawing
    private var penSeen = false
    private var lastPenNanos = 0L

    /** Strokes the mouse made — with no pen sample ever seen, that is the pen arriving as a mouse. */
    private var mouseStrokes by mutableStateOf(0)

    /** What each eraser pass lifts: a rubber's share, or everything. */
    val eraserStrength: Float get() = if (eraserSoft) SOFT_ERASER else 1f

    /**
     * Something to say when strokes come from the mouse and the pen has never spoken: on
     * Windows that is the XPPen driver not in Windows Ink mode, where the pen is a mouse to
     * everyone and has no pressure to give.
     */
    val penHint: String?
        get() = if (sampleCount == 0 && mouseStrokes > 0) {
            "No pen samples yet: the strokes arrive as a mouse, at one pressure. " +
                "In the XPPen driver, enable Windows Ink, then restart ActionDraw."
        } else null

    // ---- Entering, new, open ----

    /**
     * The screen was entered: listen to [pen] — the host's, hooked to the window and delivering on
     * the UI thread; null where the host has none — and have a page to draw on at once.
     */
    fun onEnter(pen: PenSource?) {
        attach(pen)
        ensurePage()
    }

    /** A page to draw on: the one there is, or a new one of the last size chosen. */
    fun ensurePage() {
        if (session == null) newSketch(lastSize, lastPaper)
    }

    fun sketchesHome(): File = lib.preferences.sketchesHome()

    fun setSketchesHomeDir(dir: File) {
        lib.moveHome(Home.SKETCHES, dir)
    }

    /** Sketches saved or opened lately, anywhere, and those in the sketches home; newest first. */
    fun recentSketches(): List<File> = lib.sketches.recent()

    fun newSketch(size: PageSize = lastSize, paper: Int = lastPaper, tooth: Paper = lastTooth) = guardUnsaved {
        session?.close()
        session = SketchSession(size.width, size.height, size.dpi, paper, tooth)
        lastSize = size
        lastPaper = paper
        lastTooth = tooth
        file = null
        title = "Untitled"
        pageName = size.name
        penDrawing = false
        mouseDrawing = false
        version++
        tick++
        fit()
    }

    /** Opens a `.sketch.json`: the page and every stroke, drawn again; undo goes on from there. */
    fun open(target: File): Boolean {
        val document = lib.sketches.read(target)?.let { runCatching { SketchDocument.fromJson(it) }.getOrNull() } ?: run {
            notice = "Couldn't read ${target.name}."
            return false
        }
        var opened = false
        guardUnsaved {
            session?.close()
            session = SketchSession.fromDocument(document)
            file = target
            title = target.name.removeSuffix(SketchDocument.FILE_SUFFIX)
            pageName = "${document.width} × ${document.height} px · ${document.dpi} dpi"
            penDrawing = false
            mouseDrawing = false
            lib.sketches.opened(target)
            version++
            tick++
            fit()
            opened = true
        }
        return opened
    }

    /** Runs [action] now, or after the user agrees to leave unsaved strokes behind. */
    fun guardUnsaved(action: () -> Unit) {
        if (dirty) editor = SketchEditor.Confirm(action) else action()
    }

    /** A page with [picture] beside it as the reference, to draw over or from. */
    fun sketchOver(picture: File?) {
        reference = picture
        ensurePage()
    }

    // ---- Taken from the other rooms (the hand-off seam) ----

    override val room: Room get() = Room.SKETCH

    /** A picture Live Sketch saved is gone on with; any other is drawn over. A page that is no file yet is not taken. */
    override fun offer(what: Handed): String? = when (what) {
        is Handed.Picture -> if (lib.sketches.documentOf(what.file) != null) "Continue sketch" else "Sketch over"
        is Handed.Drawn -> null
    }

    override fun take(what: Handed) {
        if (what !is Handed.Picture) return
        val document = lib.sketches.documentOf(what.file)
        if (document != null) open(document) else sketchOver(what.file)
    }

    // ---- The paper ----

    /** The tooth of the page: the sketch's paper, or the last one chosen while there is no page. */
    val tooth: Paper get() = session?.tooth ?: lastTooth

    /** The page's shade, ARGB: the sketch's paper colour, or the last one chosen while there is no page. */
    val shade: Int get() = session?.paper ?: lastPaper

    /**
     * Puts the sketch on another paper: every stroke is drawn again on the new grain — the
     * document keeps samples, not pixels — and the sketch is changed by it. Undo goes on from
     * the strokes; a redo that was pending is gone.
     */
    fun setTooth(tooth: Paper) {
        lastTooth = tooth
        val s = session ?: return
        if (s.tooth == tooth) return
        redrawOn(s.document().copy(tooth = tooth.name))
    }

    /** Puts the sketch on paper of another shade, the strokes drawn again on it as with [setTooth]. */
    fun setShade(argb: Int) {
        lastPaper = argb
        val s = session ?: return
        if (s.paper == argb) return
        redrawOn(s.document().copy(paper = argb))
    }

    private fun redrawOn(document: SketchDocument) {
        session?.close()
        session = SketchSession.fromDocument(document).also { it.markDirty() }
        penDrawing = false
        mouseDrawing = false
        version++
        tick++
    }

    // ---- The brush ----

    fun setLead(lead: Lead) {
        brush = brush.copy(lead = lead)
        eraser = false
    }

    fun setSize(size: Float) {
        brush = brush.copy(size = size.coerceIn(1f, 80f))
    }

    fun setColor(color: Int) {
        val opaque = color or 0xFF000000.toInt()
        brush = brush.copy(color = opaque)
        eraser = false
        recentColors = (listOf(opaque) + recentColors.filter { it != opaque }).take(8)
    }

    fun toggleEraser() {
        eraser = !eraser
    }

    fun toggleEraserMode() {
        eraserSoft = !eraserSoft
    }

    // ---- Presets: leads tuned and named ----

    /** Opens the naming dialog for the current lead's tuning. */
    fun askPresetName() {
        editor = SketchEditor.SavePreset
    }

    /** Keeps the current lead as it is tuned under [name]; returns what is wrong with the name, or null. */
    fun savePreset(name: String): String? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "A preset needs a name."
        val preset = LeadPreset(trimmed, brush.lead.name, Pencils.of(brush.lead))
        presets = presets.filter { it.name != trimmed } + preset
        lib.preferences.setLeadPresetsJson(LeadPresets.encode(presets))
        activePreset = trimmed
        return null
    }

    /** The preset's lead, tuned as the preset says, in hand. */
    fun applyPreset(preset: LeadPreset) {
        Pencils.set(preset.base, preset.model)
        setLead(preset.base)
        activePreset = preset.name
        tunablesVersion++
    }

    fun deletePreset(name: String) {
        presets = presets.filter { it.name != name }
        lib.preferences.setLeadPresetsJson(LeadPresets.encode(presets))
        if (activePreset == name) activePreset = null
    }

    /** A knob moved: whatever preset was applied, this is no longer it. */
    fun markTuned() {
        activePreset = null
    }

    /** No preset: the current tool as it comes, untuned. */
    fun clearPreset() {
        Pencils.reset(brush.lead)
        activePreset = null
        tunablesVersion++
    }

    // ---- Drawing ----

    /** Page coordinates of a point given in view pixels. */
    fun toPage(viewX: Float, viewY: Float): Offset = Offset((viewX - panX) / zoom, (viewY - panY) / zoom)

    /**
     * A pen reading, window-relative pixels: draws while the tip touches, ends when it lifts.
     * Windows also turns the pen into mouse events; if one of those began a stroke first, it is
     * taken back — the pen's own stroke, with its pressure, is the one that counts.
     */
    fun onPen(sample: PenSample) {
        last = sample
        penSeen = true
        lastPenNanos = sample.timeNanos
        sampleCount++
        note(sample.timeNanos)
        record(sample)
        val s = session ?: return
        if (sample.contact) {
            if (!penDrawing) {
                if (mouseDrawing) {
                    s.cancel()
                    mouseDrawing = false
                }
                s.begin(brush, eraser, eraserStrength)
                penDrawing = true
            }
            val page = toPage(sample.x - viewOrigin.x, sample.y - viewOrigin.y)
            val (tiltX, tiltY) = if (tiltShading) sample.tiltX.toFloat() to sample.tiltY.toFloat() else 0f to 0f
            s.add(InputSample(page.x, page.y, sample.pressure, tiltX, tiltY, sample.timeNanos, InputSample.Source.PEN))
            tick++
        } else if (penDrawing) {
            penDrawing = false
            s.end()
            version++
            tick++
        }
    }

    /**
     * Is a pen on or near the page? While it is, mouse input is the pen seen twice and is left
     * alone: the pen sends samples while it hovers, so this is true before the tip touches.
     */
    private fun penNearby(timeNanos: Long): Boolean =
        penDrawing || (penSeen && abs(timeNanos - lastPenNanos) < PEN_GRACE_NANOS)

    /**
     * The mouse in view pixels, at a middling pressure — a mouse has none to give, and full
     * pressure made every mouse line the fattest, darkest the lead has. A press with no movement
     * leaves a dot.
     */
    fun mouseDown(viewX: Float, viewY: Float, timeNanos: Long = System.nanoTime()) {
        if (penNearby(timeNanos)) return
        val s = session ?: return
        s.begin(brush, eraser, eraserStrength)
        mouseDrawing = true
        mouseMove(viewX, viewY, timeNanos)
    }

    fun mouseMove(viewX: Float, viewY: Float, timeNanos: Long = System.nanoTime()) {
        if (!mouseDrawing || penDrawing) return
        val s = session ?: return
        val page = toPage(viewX, viewY)
        s.add(InputSample(page.x, page.y, MOUSE_PRESSURE, timeNanos = timeNanos, source = InputSample.Source.MOUSE))
        tick++
    }

    fun mouseUp() {
        if (!mouseDrawing) return
        mouseDrawing = false
        if (session?.end() == true) mouseStrokes++
        version++
        tick++
    }

    fun undo() {
        session?.undo()
        version++
        tick++
    }

    fun redo() {
        session?.redo()
        version++
        tick++
    }

    // ---- The view ----

    fun viewResized(size: IntSize) {
        val first = viewSize == IntSize.Zero
        viewSize = size
        if (first) fit()
    }

    /** The whole page in the view, centred, with a margin. */
    fun fit() {
        val s = session ?: return
        if (viewSize.width <= 0 || viewSize.height <= 0) return
        val margin = 24f
        zoom = min((viewSize.width - 2 * margin) / s.width, (viewSize.height - 2 * margin) / s.height).coerceIn(MIN_ZOOM, MAX_ZOOM)
        panX = (viewSize.width - s.width * zoom) / 2f
        panY = (viewSize.height - s.height * zoom) / 2f
    }

    /** Zooms by [factor] about the view point ([aboutX], [aboutY]): what is under it stays put. */
    fun zoomBy(factor: Float, aboutX: Float, aboutY: Float) {
        val next = (zoom * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val page = toPage(aboutX, aboutY)
        zoom = next
        panX = aboutX - page.x * next
        panY = aboutY - page.y * next
    }

    /**
     * The wheel — or the XPPen's dial, which arrives as a wheel, often with Ctrl held: zoom about
     * the pointer either way, so the dial's zoom setting does what it says. Shift+wheel sizes the
     * lead instead. [delta] is the wheel's vertical step, or its horizontal one for a dial that
     * turns sideways.
     */
    fun wheel(delta: Float, shift: Boolean, aboutX: Float, aboutY: Float) {
        if (delta == 0f) return
        if (shift) setSize(brush.size + (if (delta < 0) 1f else -1f)) else zoomBy(wheelZoom(delta), aboutX, aboutY)
    }

    /** `+` / `−`: a step in or out about the middle of the view. */
    fun zoomStep(zoomIn: Boolean) = zoomBy(if (zoomIn) KEY_ZOOM else 1f / KEY_ZOOM, viewSize.width / 2f, viewSize.height / 2f)

    fun pan(dx: Float, dy: Float) {
        panX += dx
        panY += dy
    }

    // ---- Saving ----

    /** Ctrl+S: into the file this sketch has, or ask for one. */
    fun save(): String? {
        val target = file ?: run {
            editor = SketchEditor.SaveAs
            return null
        }
        return writeTo(target.parentFile ?: sketchesHome(), target.name.removeSuffix(SketchDocument.FILE_SUFFIX))
    }

    /** What a sketch with no name yet is saved as: "Sketch 2026-09-22 14.05". */
    fun suggestedName(): String = if (file != null) title else "Sketch " + timestamp()

    /**
     * Writes `<name>.png` and `<name>.sketch.json` into [dir]; the sketch is that file from now
     * on. A name some other sketch already has there is refused rather than overwritten.
     */
    fun saveAs(name: String, dir: File = sketchesHome()): String? {
        val clean = safeFileName(name)
        if (clean.isEmpty()) return "Give the sketch a name."
        val json = File(dir, clean + SketchDocument.FILE_SUFFIX)
        val own = file?.let { sameFile(it, json) } == true
        if (!own && lib.sketches.isTaken(dir, clean)) {
            return "There is already a “$clean” in that folder — pick another name."
        }
        return writeTo(dir, clean)
    }

    /** Into a board's folder, and onto the board. */
    fun saveToBoard(dir: File): String {
        val name = nameIn(dir)
        val problem = writeTo(dir, name)
        if (problem != null) return problem
        val line = boards.pin(dir, listOf(File(dir, "$name.png")))
        notice = "Saved $name. $line"
        return line
    }

    /** Into a concept's folder, and into the concept. */
    fun saveToConcept(id: String): String {
        val dir = concepts.folderOf(id) ?: return "That concept cannot be found."
        val name = nameIn(dir)
        val problem = writeTo(dir, name)
        if (problem != null) return problem
        val ok = concepts.addToConcept(id, listOf(File(dir, "$name.png")), emptyList()) != null
        val line = if (ok) "$name is in the concept now." else "Couldn't add to the concept."
        notice = line
        return line
    }

    /** The name to save under in [dir]: the sketch's own if it already lives there, else a free one. */
    private fun nameIn(dir: File): String {
        val current = file
        if (current != null && current.parentFile?.let { sameFile(it, dir) } == true) return title
        return uniqueName(dir, suggestedName())
    }

    private fun writeTo(dir: File, name: String): String? {
        val s = session ?: return "Nothing to save."
        return runCatching {
            val json = lib.sketches.write(dir, name, s.exportPng(), s.document().toJson()).getOrThrow()
            s.markSaved()
            file = json
            title = name
            notice = "Saved $name to ${dir.name}."
            // Drawn over a picture: a drawing of it, kept beside it to compare (F10.4) — saved again, it takes its own place.
            reference?.let { picture -> lib.attempts.add(picture, File(dir, "$name.png")) }
            version++
            null
        }.getOrElse { "Couldn't save: ${it.message}" }
    }

    private fun uniqueName(dir: File, wanted: String): String {
        val base = safeFileName(wanted).ifEmpty { "Sketch" }
        if (!lib.sketches.isTaken(dir, base)) return base
        var n = 2
        while (lib.sketches.isTaken(dir, "$base ($n)")) n++
        return "$base ($n)"
    }

    private fun sameFile(a: File, b: File): Boolean =
        runCatching { a.canonicalFile == b.canonicalFile }.getOrDefault(a.absoluteFile == b.absoluteFile)

    fun boards(): List<BoardRef> = boards.available()
    fun concepts(): List<ConceptRef> = concepts.available()

    // ---- Leaving ----

    /** The page as it is, to be handed on: drawn when it is taken. */
    private fun page(): Handed? = session?.let { s -> Handed.Drawn(title) { s.exportPng() } }

    /** Where the page can be taken: into the Lens, to check its values… */
    fun routes(): List<Route> = page()?.let { handoff.routes(it, Room.SKETCH) }.orEmpty()

    /** Takes the page as it is now into [to]'s room; the sketch waits as it is. */
    fun handOff(to: Room) {
        val page = page() ?: return
        mouseUp()
        handoff.send(page, to)
    }

    /** Back to where Live Sketch was opened from; the sketch stays for next time. */
    fun leave() {
        mouseUp()
        detach()
        host.leaveSketch()
    }

    fun openEditor(next: SketchEditor) {
        editor = next
    }

    fun closeEditor() {
        editor = null
    }

    // ---- The pen source ----

    /** Listens to [candidate], whose samples arrive on the UI thread; the mouse alone when it is null. */
    fun attach(candidate: PenSource?) {
        if (source != null) return
        if (candidate == null) {
            penStatus = "Mouse only — no native pen route on this platform yet."
            return
        }
        val started = runCatching { candidate.start { sample -> onPen(sample) } }.getOrDefault(false)
        if (started) {
            source = candidate
            sourceName = candidate.name
            penStatus = "Listening on ${candidate.name}" + (candidate.detail?.let { ", $it." } ?: ".")
        } else {
            penStatus = "${candidate.name} could not hook the window — mouse only."
        }
    }

    fun detach() {
        source?.stop()
        source = null
        sourceName = null
        if (penDrawing) {
            penDrawing = false
            session?.end()
            version++
        }
    }

    private fun note(timeNanos: Long) {
        recentTimes.addLast(timeNanos)
        while (recentTimes.isNotEmpty() && timeNanos - recentTimes.first() > 500_000_000L) recentTimes.removeFirst()
        rateHz = if (recentTimes.size >= 2) recentTimes.size * 2 else 0
    }

    fun toggleRecording() {
        if (recording) {
            recording = false
            return
        }
        val log = Diagnostics.Log.PEN_SAMPLES
        if (lib.diagnostics.begin(log, "timeNanos,x,y,pressure,tiltX,tiltY,rotation,contact,barrel,eraser,pointerType\n")) {
            recordedTo = lib.diagnostics.fileOf(log)
            recording = true
        }
    }

    private fun record(s: PenSample) {
        if (!recording) return
        lib.diagnostics.append(
            Diagnostics.Log.PEN_SAMPLES,
            "${s.timeNanos},${s.x},${s.y},${s.pressure},${s.tiltX},${s.tiltY},${s.rotation},${s.contact},${s.barrel},${s.eraser},${s.pointerType}\n",
        )
    }

    companion object {
        /** The shades a page comes in, ARGB, by name. */
        val SHADES = listOf(
            "White" to 0xFFFFFFFF.toInt(),
            "Cream" to 0xFFFBF5E4.toInt(),
            "Grey" to 0xFFD9D9D6.toInt(),
            "Toned" to 0xFFC9B99A.toInt(),
        )

        const val MIN_ZOOM = 0.05f
        const val MAX_ZOOM = 8f
        const val KEY_ZOOM = 1.25f

        /** What a mouse presses with: enough for a firm line, not the lead's heaviest. */
        const val MOUSE_PRESSURE = 0.7f

        /** What a soft eraser lifts per pass. */
        const val SOFT_ERASER = 0.45f

        /** How long after a pen sample mouse input still counts as that pen: hover to touch. */
        const val PEN_GRACE_NANOS = 300_000_000L

        /** A zoom factor for one step of the wheel or the dial. */
        fun wheelZoom(delta: Float): Float = if (delta < 0) 1.15f else 1 / 1.15f
    }
}

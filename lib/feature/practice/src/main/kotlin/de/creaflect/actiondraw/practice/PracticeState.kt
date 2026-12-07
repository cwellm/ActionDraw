package de.creaflect.actiondraw.practice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.creaflect.actiondraw.DrawingSource
import de.creaflect.actiondraw.Lib
import de.creaflect.actiondraw.Partner
import de.creaflect.actiondraw.PhaseNow
import de.creaflect.actiondraw.PosePhase
import de.creaflect.actiondraw.RampStep
import de.creaflect.actiondraw.Room
import de.creaflect.actiondraw.SessionPlan
import de.creaflect.actiondraw.SessionPlans
import de.creaflect.actiondraw.SessionSetup
import de.creaflect.actiondraw.Showing
import de.creaflect.actiondraw.ViewMode
import de.creaflect.actiondraw.board.BoardRef
import de.creaflect.actiondraw.board.BoardSource
import de.creaflect.actiondraw.handoff.Handed
import de.creaflect.actiondraw.handoff.Handoff
import de.creaflect.actiondraw.handoff.Receiver
import de.creaflect.actiondraw.handoff.Route
import de.creaflect.actiondraw.image.Pictures
import de.creaflect.actiondraw.image.relKey
import de.creaflect.actiondraw.lens.LensState
import de.creaflect.actiondraw.platform.FileDialogs
import de.creaflect.actiondraw.ui.HeightsSource
import de.creaflect.actiondraw.ui.keptIn
import java.io.File

/**
 * The Practice room: the folders and boards it draws from, the pictures chosen, a session's pool
 * and clock, the [lens] its pictures are seen through, and what has been drawn. Plain class backed
 * by Compose state so the UI recomposes on change; all mutations happen through the action methods
 * below. Where the room is — its menu, the picker, a session, the summary — is its own [page]; the
 * app shows the room, and a session started on a board in a window of its own ([windowPage]).
 *
 * [lib] is where the pictures, what has been drawn of them, and the preferences (the sources, the
 * timing) come from; a test hands in one over a temp folder, so it never touches the real user's.
 * [boards] are what the room draws from and pins to besides folders, [handoff] where a pose's
 * picture is taken into the other rooms.
 */
class PracticeState(
    private val lib: Lib,
    /** The host's file dialogs, for the room's screens to ask with. */
    val dialogs: FileDialogs = FileDialogs.None,
    private val boards: BoardSource = BoardSource.None,
    private val handoff: Handoff = Handoff.None,
    /** Where Back from a comparison another room opened goes: back to that room. */
    private val leave: () -> Unit = {},
) : Receiver {
    /** Where the room's pictures come from, decoded for the session. */
    val pictures: Pictures get() = lib.pictures

    /** Where the room is: its menu (the session setup), the picker, a session, the summary. */
    var page by mutableStateOf(PracticePage.Menu)
        private set

    // ---- Where the pictures come from (F12.4) ----

    /** The folders and boards the room draws from, each on or off — kept from one run to the next. */
    var sources by mutableStateOf<List<DrawingSource>>(emptyList())
        private set

    /** The pictures of each source that is on, as they were read last: what the picker shows. */
    var groups by mutableStateOf<List<PictureGroup>>(emptyList())
        private set

    /** Every picture drawn from: the groups' in their order, or a board session's. */
    private var allImages by mutableStateOf<List<File>>(emptyList())

    /** Every picture drawn from, for the picker grid. */
    val images: List<File> get() = allImages

    /** Where each picture's seen and redo are kept — the folder of the source it came from — by its path. */
    private var roots: Map<String, File> = emptyMap()

    /** A board session's folder while one runs: then the one place drawn from. */
    private var sessionRoot by mutableStateOf<File?>(null)

    /** The boards' names, as the boards say them, by folder. */
    private val boardNames = mutableMapOf<String, String>()

    /**
     * The paths of the pictures chosen in the picker; `null` means "all of them". Session pools
     * are always built from this subset. Not kept: the choice is made anew each time.
     */
    var selection by mutableStateOf<Set<String>?>(null)
        private set

    /** Where a Shift+click's run starts: the picture clicked last. */
    private var anchor: String? = null

    /** The current play set: redo-flagged images first, then unseen, shuffled within each group. */
    var pool by mutableStateOf<List<File>>(emptyList())
        private set
    var index by mutableStateOf(0)
        private set

    /** What has been drawn, and what is to be redrawn, of each source — read from its folder once (`lib.practice`). */
    private val seenIn = mutableMapOf<String, MutableSet<String>>()
    private val redoIn = mutableMapOf<String, MutableSet<String>>()

    /** Bumped whenever the redo set changes so [isCurrentRedo] recomposes. */
    var redoTick by mutableStateOf(0)
        private set

    // ---- Timing ----
    /** Per-image duration in fixed mode. */
    var intervalSeconds by mutableStateOf(120)

    /**
     * When true (default) the timer advances to the next image at 0. When false the countdown is
     * informational only: it runs into overtime and switching stays manual.
     */
    var autoAdvance by mutableStateOf(true)

    /** When non-null, the session runs this finite gesture ramp instead of fixed timing. */
    var rampPlan by mutableStateOf<SessionPlan?>(null)

    /** 0-based pose index within the ramp. */
    var rampPose by mutableStateOf(0)
        private set

    var elapsedSeconds by mutableStateOf(0)
        private set
    var isPaused by mutableStateOf(false)
        private set

    /** How often the clock was started from the top: the session's second hand starts again from each, so a second is a whole one. */
    var clockStarts by mutableStateOf(0)
        private set

    /**
     * How the pose's picture is seen: its lens, the knobs, the grid and the glass. It lives as long
     * as the room, so a lens chosen carries over from pose to pose; the glass is kept from one run
     * to the next; a relief's heights can be chosen from a picture.
     */
    val lens = LensState().also {
        it.glass.keptIn(lib.preferences)
        it.form.heightsFrom = HeightsSource(dialogs, lib.pictures)
    }

    // ---- Session stats ----
    var sessionPoses by mutableStateOf(0)
        private set
    var sessionSeconds by mutableStateOf(0)
        private set
    var lastSessionPoses by mutableStateOf(0)
        private set
    var lastSessionSeconds by mutableStateOf(0)
        private set
    var lastSessionCompleted by mutableStateOf(false)
        private set

    val isRamp: Boolean get() = rampPlan != null

    /** The ramp leg the current pose belongs to; null in fixed-interval mode. */
    private val currentStep: RampStep?
        get() = rampPlan?.steps?.getOrNull(rampStepIndex)

    /** Duration for the current image: the ramp step's time, or the fixed interval. */
    val currentIntervalSeconds: Int
        get() = currentStep?.seconds ?: intervalSeconds

    val remainingSeconds: Int
        get() = (currentIntervalSeconds - elapsedSeconds).coerceAtLeast(0)

    /** Seconds past the interval — only ever non-zero in manual (non-auto-advance) mode. */
    val overtimeSeconds: Int
        get() = (elapsedSeconds - currentIntervalSeconds).coerceAtLeast(0)

    // ---- Poses in phases ----
    //
    // A pose can run in phases, each showing the picture, nothing, or the picture through a lens
    // (`RampStep.phases`). Memory drawing is one: you study the reference, it goes away while you
    // draw, and at the end it comes back so you can see what you missed. Nothing here is stored —
    // the phase follows from the pose's own clock.

    /** The phase of the pose on screen and how long it has left; null for a pose of one piece, or its time up. */
    val currentPhase: PhaseNow? get() = currentStep?.phaseAt(elapsedSeconds)

    /** The phases of the pose on screen — none for a pose of one piece: what the ensō marks. */
    val posePhases: List<PosePhase> get() = currentStep?.phases.orEmpty()

    /** How long the reference stays up on this pose before it first goes away, or null when it never does. */
    val currentStudySeconds: Int? get() = currentStep?.studySeconds

    val isMemoryPose: Boolean get() = currentStep?.fromMemory == true

    /** Counts down to the moment the reference next goes away, so it is never a jump scare; 0 while it is away, or once it never will be again. */
    val studyRemainingSeconds: Int
        get() {
            var start = 0
            currentStep?.phases?.forEach { phase ->
                if (phase.showing == Showing.Away && start >= elapsedSeconds) return start - elapsedSeconds
                start += phase.seconds
            }
            return 0
        }

    /** The drawing time is up and the reference is back: the beat for comparing what you made. */
    val comparing: Boolean get() = isMemoryPose && elapsedSeconds >= currentIntervalSeconds

    /** What the pose itself would do — hide the reference while a phase shows nothing. */
    private val hiddenByPose: Boolean get() = currentPhase?.phase?.showing == Showing.Away

    /** The session's own lens while a phase shows the picture through another; null while none does. */
    private var ownLens: ViewMode? = null

    /** The phase the lens was last set for: a lens picked within a phase stays until the next one. */
    private var lensPhase = NEW_POSE

    /** A pose begins — the first, the next, again from the top: its phases set the lens afresh. */
    private fun newPose() {
        lensPhase = NEW_POSE
        followPhase()
    }

    /**
     * A phase that shows the picture through a lens puts that lens on as it begins; any other
     * phase — or none — gives the session its own lens back.
     */
    private fun followPhase() {
        val now = currentPhase
        val at = now?.index ?: NO_PHASE
        if (at == lensPhase) return
        lensPhase = at
        // A new phase, or a new pose: a flicker starts again from the pose's own picture.
        leaveFlicker()
        val wanted = (now?.phase?.showing as? Showing.Through)?.lens
        if (wanted == null) {
            ownLensBack()
        } else {
            if (ownLens == null) ownLens = lens.viewMode
            lens.viewMode = wanted
        }
    }

    private fun ownLensBack() {
        ownLens?.let { lens.viewMode = it }
        ownLens = null
    }

    // ---- A flicker (F10.2): the picture and its partner trading places ----

    /**
     * How the pose on screen flickers, or null when it does not. Where the pool holds one picture
     * there is no next to trade places with: it trades places with its own mirror.
     */
    val flicker: Showing.Flicker?
        get() = poseFlicker?.takeIf { currentPhase?.phase?.showing is Showing.Flicker }

    /**
     * How the pose flickers, whatever its clock says — so a pose whose time is up is still the
     * flicker of two it was, for what is seen and how far the pool moves on.
     */
    private val poseFlicker: Showing.Flicker?
        get() = currentStep?.phases?.firstNotNullOfOrNull { it.showing as? Showing.Flicker }
            ?.let { if (it.partner == Partner.NEXT && pool.size < 2) it.copy(partner = Partner.MIRROR) else it }

    /** Whether the flicker's second frame is up: the next picture, the mirror, the notan. */
    var partnerShown by mutableStateOf(false)
        private set

    /** How often the frames have traded places: what a cross-fade starts from. */
    var swaps by mutableStateOf(0)
        private set

    /** The picture a flicker of two pictures trades places with: the next of the pool. */
    val partnerImage: File?
        get() = poseFlicker?.takeIf { it.partner == Partner.NEXT }?.let { pool.getOrNull((index + 1) % pool.size) }

    /** The picture on screen: the pose's own, or — its turn — the next one it trades places with. */
    val shownImage: File? get() = (if (partnerShown) partnerImage else null) ?: currentImage

    /** The session's own mirroring while a flicker shows the picture mirrored; null while none does. */
    private var ownMirror: Boolean? = null

    /** The frames trade places: every [Showing.Flicker.everyMs] while a flickering pose runs, not paused. */
    fun swap() {
        val how = flicker ?: return
        partnerShown = !partnerShown
        swaps++
        when (how.partner) {
            Partner.NEXT -> Unit
            Partner.MIRROR -> mirrored(partnerShown)
            Partner.NOTAN -> if (partnerShown) {
                if (ownLens == null) ownLens = lens.viewMode
                lens.viewMode = ViewMode.NOTAN
            } else {
                ownLensBack()
            }
        }
    }

    private fun mirrored(on: Boolean) {
        if (on) {
            val own = ownMirror ?: lens.mirror.also { ownMirror = it }
            lens.mirror = !own
        } else {
            ownMirror?.let { lens.mirror = it }
            ownMirror = null
        }
    }

    /**
     * The pose's own picture up again, mirrored as the session has it. A notan frame's lens is
     * given back by whoever calls this: the next phase's lens, or the session's own.
     */
    private fun leaveFlicker() {
        partnerShown = false
        mirrored(false)
    }

    /** `↑`: the flicker a step faster — the plan follows, kept as last set. False where nothing flickers. */
    fun flickerFaster(): Boolean = stepFlicker(-1)

    /** `↓`: the flicker a step slower. */
    fun flickerSlower(): Boolean = stepFlicker(1)

    private fun stepFlicker(by: Int): Boolean {
        val plan = rampPlan ?: return false
        val how = SessionPlans.flickerOf(plan) ?: return false
        if (currentPhase?.phase?.showing !is Showing.Flicker) return false
        val steps = Showing.Flicker.STEPS_MS
        val at = steps.indexOfFirst { it >= how.everyMs }.takeIf { it >= 0 } ?: steps.lastIndex
        val next = steps.getOrNull(at + by) ?: return true
        rampPlan = SessionPlans.withFlicker(plan, how.copy(everyMs = next))
        if (!sessionFromBoard) lib.preferences.setPracticeSetup(currentSetup())
        return true
    }

    /** Whether the pose flickers with the next picture: then it takes two pictures of the pool. */
    private fun posePairs(): Boolean = poseFlicker?.partner == Partner.NEXT

    /**
     * `H` flips whatever the pose would show: a peek while drawing from memory, and cover on an
     * ordinary pose so any reference can be worked from memory. Cleared on every new pose.
     */
    var referenceFlipped by mutableStateOf(false)
        private set

    /** Whether the reference is out of sight right now, for whichever of the two reasons. */
    val referenceHidden: Boolean get() = hiddenByPose != referenceFlipped

    fun toggleReference() {
        referenceFlipped = !referenceFlipped
    }

    /** Index of the ramp leg the current pose belongs to. */
    val rampStepIndex: Int
        get() {
            val plan = rampPlan ?: return 0
            var n = rampPose
            plan.steps.forEachIndexed { i, step ->
                if (n < step.count) return i
                n -= step.count
            }
            return plan.steps.lastIndex
        }

    val rampTotalPoses: Int get() = rampPlan?.totalPoses ?: 0

    val currentImage: File?
        get() = pool.getOrNull(index)

    /** The images the next session will draw from: the picker's choice, or every picture. */
    val candidates: List<File>
        get() = selection?.let { sel -> allImages.filter { it.absolutePath in sel } } ?: allImages

    val totalCount: Int get() = allImages.size
    val selectedCount: Int get() = candidates.size
    val unseenCount: Int get() = candidates.count { !isSeen(it) }

    /** Whether the picture on screen is flagged for redo (reads [redoTick] so the control recomposes). */
    val isCurrentRedo: Boolean
        get() {
            redoTick // snapshot read: recompose when flags change
            return shownImage?.let(::isRedo) ?: false
        }

    // ---- Seen and redo, kept with each source ----

    private fun rootOf(f: File): File? = roots[f.absolutePath]

    /**
     * Store key for [f]: its path relative to its source's folder (`/`-separated). Identical to the
     * plain file name in the flat practice folders — existing seen/redo files stay valid — while
     * boards bring subfolder files, where names alone could collide.
     */
    private fun key(f: File): String = rootOf(f)?.let { relKey(it, f) } ?: f.name

    private fun seenOf(root: File): MutableSet<String> = seenIn.getOrPut(root.absolutePath) { lib.practice.seen(root).toMutableSet() }

    private fun redoOf(root: File): MutableSet<String> = redoIn.getOrPut(root.absolutePath) { lib.practice.redo(root).toMutableSet() }

    private fun isSeen(f: File): Boolean = rootOf(f)?.let { key(f) in seenOf(it) } ?: false

    private fun isRedo(f: File): Boolean = rootOf(f)?.let { key(f) in redoOf(it) } ?: false

    /** Seen and redo read again from the folders when next asked: what another session wrote counts. */
    private fun forgetWhatWasRead() {
        seenIn.clear()
        redoIn.clear()
    }

    // ---- Your drawings (F10.4): brought in, and laid over their pictures ----

    /** The pictures drawn this session, in order, each with the seconds spent on it: what the summary offers to compare. */
    var drawnThisSession by mutableStateOf<List<Pair<File, Int>>>(emptyList())
        private set

    /** The pose's time is up and it ends with the person's drawing: the beat for bringing it in. */
    val compareBeat: Boolean get() = currentStep?.compare == true && elapsedSeconds >= currentIntervalSeconds

    /** The comparison open — a drawing over its picture — or null while there is none. */
    var compareView by mutableStateOf<CompareView?>(null)
        private set

    /** The page a comparison was opened from, whether from another room, whether in a board session's window: where it closes to. */
    private var compareFrom = PracticePage.Menu
    private var compareFromElsewhere = false
    private var compareInWindow = false

    /** The drawings of [picture] kept so far: how many there are to compare. */
    fun drawingsOf(picture: File): Int = lib.attempts.of(picture).size

    /** Opens the comparison for [picture]; a session waits for it, paused. */
    fun openCompare(picture: File) {
        // From a board session's window it opens there; from anywhere else, in the room.
        compareInWindow = windowPage != null && !compareFromElsewhere
        val from = if (compareInWindow) windowPage!! else page
        if (from != PracticePage.Compare) compareFrom = from
        if (from == PracticePage.Session) isPaused = true
        compareView = CompareView(picture, lib.attempts)
        if (compareInWindow) windowPage = PracticePage.Compare else page = PracticePage.Compare
    }

    /** Back from the comparison: to where it was opened — the session, the summary — or the room that opened it. */
    fun closeCompare() {
        compareView = null
        if (compareInWindow) windowPage = compareFrom else page = compareFrom
        compareInWindow = false
        if (compareFromElsewhere) {
            compareFromElsewhere = false
            leave()
        }
    }

    /**
     * Asks for the person's drawing of [picture] — a photo of the paper, a scan, a page from
     * another program — keeps it beside the picture, and opens the comparison with it laid over.
     * [seconds] is how long it took, where that is known. False when none was chosen or kept.
     */
    fun addDrawing(picture: File, seconds: Int? = drawnThisSession.lastOrNull { it.first == picture }?.second): Boolean {
        val drawing = dialogs.chooseFile(picture.parentFile, "Your drawing of ${picture.nameWithoutExtension}", "Pictures", lib.pictures::isPicture)
            ?: return false
        lib.attempts.add(picture, drawing, seconds) ?: return false
        openCompare(picture)
        return true
    }

    // ---- Taken from the other rooms (the hand-off seam): a picture, to compare with the drawings of it ----

    override val room: Room get() = Room.PRACTICE

    override fun offer(what: Handed): String? = (what as? Handed.Picture)?.let { "Compare with my drawings" }

    override fun take(what: Handed) {
        val picture = (what as? Handed.Picture)?.file ?: return
        compareFromElsewhere = true
        openCompare(picture)
    }

    // ---- Board-session bookkeeping ----

    /** Whether the session was started on a board rather than from the menu (labels and navigation). */
    var sessionFromBoard by mutableStateOf(false)
        private set

    /**
     * Board sessions run in their own window so the board stays visible and closing the window
     * aborts back to it. null = no session window; otherwise the window shows this page (Session
     * or Summary).
     */
    var windowPage by mutableStateOf<PracticePage?>(null)
        private set

    /** Root + pool of the active board session, so "Go again" replays the same set. */
    private var boardSession: Pair<File, List<File>>? = null

    /** What the room drew from before a board session borrowed it, to be given back after. */
    private var practiceSnapshot: Snapshot? = null

    private class Snapshot(val images: List<File>, val roots: Map<String, File>, val selection: Set<String>?)

    // Reopen the sources of the previous run, with the timing and the lens they were drawn with.
    // Declared after the state above so those properties are initialised before this runs.
    init {
        lib.preferences.practiceSetup()?.let { apply(it) }
        lookAgain()
    }

    // ---- The sources ----

    /** The one place drawn from — the one source on and found, or a board session's folder — else null. */
    val folder: File? get() = sessionRoot ?: groups.filter { it.found }.singleOrNull()?.source?.dir

    /** The board drawn from, when a board is the one source on and found. */
    val practiceBoard: BoardRef?
        get() = groups.filter { it.found }.singleOrNull()?.takeIf { sessionRoot == null && it.source.board }?.let { BoardRef(it.name, it.source.dir) }

    /** What a source is called: a board by its name, a folder by its own. */
    fun nameOf(source: DrawingSource): String =
        if (source.board) boardNames[source.dir.absolutePath.lowercase()] ?: source.dir.name else source.dir.name

    /** What is drawn from, in a few words: the one source on, two by name, or the first and how many more. */
    val drawingFrom: String
        get() {
            val on = sources.filter { it.on }.map(::nameOf)
            return when (on.size) {
                0 -> "nothing yet"
                1 -> on.single()
                2 -> "${on[0]} + ${on[1]}"
                else -> "${on[0]} + ${on.size - 1} more"
            }
        }

    /**
     * The sources as kept, read again — at the start, and when the person's folders were found
     * where they moved (F12.3). Before any were kept, the folder or the board drawn from before.
     * Not while a session runs: its pictures stay what they are until it ends.
     */
    fun lookAgain() {
        if (page == PracticePage.Session || windowPage != null) return
        sources = lib.preferences.drawingSources() ?: before()
        reload()
    }

    /** What the room drew from before it kept its sources: one folder, or a board — the folder kept beside it, off. */
    private fun before(): List<DrawingSource> {
        val board = lib.preferences.practiceBoard()
        val folder = lib.preferences.lastFolderKept()
        return listOfNotNull(folder?.let { DrawingSource(it, on = board == null) }, board?.let { DrawingSource(it, board = true) })
    }

    /** The boards the room can draw from, and pin to. */
    fun boards(): List<BoardRef> = boards.available()

    /** Draws from [dir] too, from now on: added, or switched on if it is there. */
    fun addFolder(dir: File) = add(DrawingSource(dir.absoluteFile))

    /** Draws from [board] too, from now on. */
    fun addBoard(board: BoardRef) {
        boardNames[board.dir.absolutePath.lowercase()] = board.name
        add(DrawingSource(board.dir.absoluteFile, board = true))
    }

    /** Draws from [dir] alone: the others stay in the list, switched off. */
    fun selectFolder(dir: File) = only(DrawingSource(dir.absoluteFile))

    /** Draws from [board] alone: the others stay in the list, switched off. */
    fun selectBoard(board: BoardRef) {
        boardNames[board.dir.absolutePath.lowercase()] = board.name
        only(DrawingSource(board.dir.absoluteFile, board = true))
    }

    /** Switches [source] on or off as a whole. */
    fun switch(source: DrawingSource, on: Boolean) = keep(sources.map { if (it.isAt(source)) it.copy(on = on) else it })

    /** Takes [source] off the list; nothing in it is touched. */
    fun remove(source: DrawingSource) = keep(sources.filterNot { it.isAt(source) })

    /** [source] is in [dir] now — found where it moved, or another folder in its place. */
    fun replace(source: DrawingSource, dir: File) = keep(sources.map { if (it.isAt(source)) it.copy(dir = dir.absoluteFile) else it })

    private fun add(source: DrawingSource) =
        keep(if (sources.any { it.isAt(source) }) sources.map { if (it.isAt(source)) it.copy(on = true) else it } else sources + source)

    private fun only(source: DrawingSource) =
        keep((if (sources.any { it.isAt(source) }) sources else sources + source).map { it.copy(on = it.isAt(source)) })

    private fun keep(next: List<DrawingSource>) {
        sources = next
        lib.preferences.setDrawingSources(next)
        reload()
    }

    /**
     * Reads every source that is on as it is now: a folder's pictures added since are there, those
     * taken away are gone; a board shows what is on it. A picture in two sources is drawn once,
     * from the first. What was chosen and is still there stays chosen.
     */
    private fun reload() {
        val known = if (sources.any { it.board && it.on }) {
            boards.available().onEach { boardNames[it.dir.absolutePath.lowercase()] = it.name }.map { it.dir.absolutePath.lowercase() }.toSet()
        } else {
            emptySet()
        }
        val taken = LinkedHashMap<String, File>()
        groups = sources.filter { it.on }.map { source ->
            val found = source.dir.isDirectory && (!source.board || source.dir.absolutePath.lowercase() in known)
            val pictures = when {
                !found -> emptyList()
                source.board -> boards.pictures(source.dir)
                else -> lib.pictures.scan(source.dir)
            }
            PictureGroup(source, nameOf(source), found, pictures.filter { taken.putIfAbsent(it.absolutePath, source.dir) == null })
        }
        allImages = groups.flatMap { it.pictures }
        roots = taken
        selection = selection?.filterTo(mutableSetOf()) { it in taken }
        forgetWhatWasRead()
    }

    // ---- Picker ----

    /** Into the picker, the sources read as they are now. */
    fun openPicker() {
        reload()
        page = PracticePage.Picker
    }

    fun closePicker() {
        page = PracticePage.Menu
    }

    /**
     * The quick start (F12.4): straight into the picker, the timing and the lens as last set
     * beside it. A session running is not left for it.
     */
    fun quickStart() {
        if (page == PracticePage.Session) return
        openPicker()
    }

    fun isChosen(picture: File): Boolean = selection?.let { picture.absolutePath in it } ?: true

    /** A click: [picture] alone — a single picture is a whole session. */
    fun chooseOnly(picture: File) {
        anchor = picture.absolutePath
        settle(setOf(picture.absolutePath))
    }

    /** Ctrl+click: [picture] added to the choice, or taken out of it. */
    fun toggleChosen(picture: File) {
        val path = picture.absolutePath
        anchor = path
        val current = selection ?: allPaths()
        settle(if (path in current) current - path else current + path)
    }

    /** Shift+click: the run from the picture clicked last to [picture], as the picker lays them out. */
    fun chooseRun(picture: File) {
        val to = allImages.indexOfFirst { it.absolutePath == picture.absolutePath }.takeIf { it >= 0 } ?: return
        val from = allImages.indexOfFirst { it.absolutePath == anchor }.takeIf { it >= 0 } ?: to
        settle(allImages.subList(minOf(from, to), maxOf(from, to) + 1).mapTo(mutableSetOf()) { it.absolutePath })
    }

    /** A source's pictures, all of them chosen or none — a folder at a time. */
    fun chooseGroup(group: PictureGroup, chosen: Boolean) {
        val paths = group.pictures.map { it.absolutePath }
        val current = selection ?: allPaths()
        settle(if (chosen) current + paths else current - paths.toSet())
    }

    /** How many of [group]'s pictures are chosen. */
    fun chosenIn(group: PictureGroup): Int = group.pictures.count(::isChosen)

    fun chooseAll() {
        selection = null
    }

    fun chooseNone() {
        selection = emptySet()
    }

    /** A double-click: [picture] alone, and drawn at once. */
    fun startWith(picture: File) {
        chooseOnly(picture)
        start()
    }

    private fun allPaths(): Set<String> = allImages.mapTo(mutableSetOf()) { it.absolutePath }

    /** Every picture chosen is "all": a source switched on later comes in chosen too. */
    private fun settle(next: Set<String>) {
        selection = if (allImages.all { it.absolutePath in next }) null else next
    }

    // ---- Session lifecycle ----

    fun start() {
        // "Go again" on a board session's summary replays the same board pool.
        boardSession?.let { (root, images) ->
            if (sessionFromBoard) {
                startBoardSession(root, images)
                return
            }
        }
        // Read again in case a folder - or a board - changed since it was chosen.
        reload()
        if (candidates.isEmpty()) return
        sessionFromBoard = false
        lib.preferences.setPracticeSetup(currentSetup())
        beginSession()
        page = PracticePage.Session
    }

    /**
     * Session with an explicit pool (an Idea-Board selection): [images] are the candidates and
     * seen/redo state lives in [root]. It opens in its own window (the board stays visible in
     * the main one); practice state is snapshotted and restored when that window closes.
     */
    fun startBoardSession(root: File, images: List<File>, setup: SessionSetup? = null) {
        if (images.isEmpty()) return
        if (!sessionFromBoard) {
            practiceSnapshot = Snapshot(allImages, roots, selection)
        }
        setup?.let { apply(it) }
        sessionFromBoard = true
        boardSession = root to images
        sessionRoot = root // deliberately not kept: the room's own sources stay as they are
        allImages = images
        roots = images.associate { it.absolutePath to root }
        selection = null
        forgetWhatWasRead()
        beginSession()
        windowPage = PracticePage.Session
    }

    /** Takes over a board's remembered session settings for the run that is about to start. */
    private fun apply(setup: SessionSetup) {
        rampPlan = setup.plan
        intervalSeconds = setup.intervalSeconds
        autoAdvance = setup.autoAdvance
        lens.viewMode = setup.viewMode
        lens.gridMode = setup.gridMode
        lens.temperature = setup.temperature
    }

    /** The current settings, so a board can remember exactly what is on screen. */
    fun currentSetup(): SessionSetup =
        SessionSetup(rampPlan, intervalSeconds, autoAdvance, ownLens ?: lens.viewMode, lens.gridMode, lens.temperature)

    /** Files of this session's pool that are flagged for redo — what the summary offers to pin. */
    val sessionFlaggedFiles: List<File>
        get() {
            redoTick
            return pool.filter(::isRedo)
        }

    /** Result of the last pin from a session, shown briefly in the session/summary chrome. */
    var pinNotice by mutableStateOf<String?>(null)

    /**
     * The redo flags the session began with, by the pictures' paths. Drawing one of those pictures
     * is the redo, and clears its flag; a flag set during this session is for next time and stays.
     */
    private var flaggedAtStart: Set<String> = emptySet()

    private fun beginSession() {
        drawnThisSession = emptyList()
        flaggedAtStart = allImages.filter(::isRedo).mapTo(mutableSetOf()) { it.absolutePath }
        rebuildPool()
        index = 0
        rampPose = 0
        elapsedSeconds = 0
        isPaused = false
        sessionPoses = if (pool.isEmpty()) 0 else 1
        sessionSeconds = 0
        redoTick++
        newPose()
    }

    /** pool = redo-flagged first, then unseen — each group shuffled. If nothing is left, reshuffle. */
    private fun rebuildPool() {
        val cand = candidates
        val seen = cand.filter(::isSeen).mapTo(mutableSetOf()) { it.absolutePath }
        val redo = cand.filter(::isRedo).mapTo(mutableSetOf()) { it.absolutePath }
        val (redoFirst, rest) = poolGroups(cand, seen, redo) { it.absolutePath }
        pool = if (redoFirst.isEmpty() && rest.isEmpty()) {
            startFreshCycle(cand)
        } else {
            redoFirst.shuffled() + rest.shuffled()
        }
    }

    /**
     * Every candidate has been seen: forget ONLY the candidates' seen state (other images of their
     * sources keep theirs — matters when a picker subset is active) and reshuffle them all.
     */
    private fun startFreshCycle(cand: List<File>): List<File> {
        cand.groupBy(::rootOf).forEach { (root, files) ->
            if (root == null) return@forEach
            val seen = seenOf(root)
            seen.removeAll(files.mapTo(mutableSetOf(), ::key))
            lib.practice.setSeen(root, seen)
        }
        return cand.shuffled()
    }

    /**
     * `T`: the picture on screen given its whole time again — at 1:50 of 2:00 it is 2:00 again, a
     * ramp's pose its own length — running if it was, paused if it was. Pausing is another thing.
     */
    fun clockFromTheTop() {
        elapsedSeconds = 0
        clockStarts += 1
        newPose()
    }

    fun togglePause() {
        isPaused = !isPaused
    }

    /** Manual stop -> session summary (incomplete). */
    fun stop() = endSession(completed = false)

    private fun endSession(completed: Boolean) {
        markCurrentSeen()
        leavePhases()
        lastSessionPoses = sessionPoses
        lastSessionSeconds = sessionSeconds
        lastSessionCompleted = completed
        if (sessionFromBoard) {
            windowPage = PracticePage.Summary // summary shows inside the session window
        } else {
            page = PracticePage.Summary
        }
    }

    /** Leaves the summary — to the menu, or (board flow) by closing the session window. */
    fun backToMenu() {
        if (sessionFromBoard) {
            restorePractice()
            windowPage = null // the board is still on the main window
        } else {
            page = PracticePage.Menu
        }
    }

    /** The session window was closed (X): abort the drawing and return to the board. */
    fun abortBoardSession() {
        if (windowPage == PracticePage.Session) markCurrentSeen()
        leavePhases()
        restorePractice()
        windowPage = null
    }

    /** Pins [pictures] onto the board in [dir]; what came of it shows in the session's chrome. */
    fun pin(dir: File, pictures: List<File>) {
        pinNotice = boards.pin(dir, pictures)
    }

    /** Where the picture on screen can be taken: into Sketch, into the Lens… */
    fun routes(): List<Route> = shownImage?.let { handoff.routes(Handed.Picture(it), Room.PRACTICE) }.orEmpty()

    /**
     * Takes the picture on screen into [to]'s room; the session waits, paused, and Back from there
     * returns to it.
     */
    fun handOff(to: Room) {
        val picture = shownImage ?: return
        isPaused = true
        handoff.send(Handed.Picture(picture), to)
    }

    /** Undo what [startBoardSession] borrowed, so the menu shows the room's own sources again. */
    private fun restorePractice() {
        practiceSnapshot?.let {
            allImages = it.images
            roots = it.roots
            selection = it.selection
        }
        forgetWhatWasRead()
        practiceSnapshot = null
        boardSession = null
        sessionFromBoard = false
        sessionRoot = null
    }

    /** Flag/unflag the picture on screen for redo — in a flicker, whichever is up; kept at once, in its source's folder. */
    fun toggleRedoCurrent() {
        val picture = shownImage ?: return
        val root = rootOf(picture) ?: return
        val redo = redoOf(root)
        val k = key(picture)
        if (!redo.add(k)) redo.remove(k)
        lib.practice.setRedo(root, redo)
        redoTick++
    }

    /** The pose's picture drawn — and in a flicker of two, the one it traded places with too. */
    private fun markCurrentSeen() {
        currentImage?.let(::markSeen)
        if (posePairs()) partnerImage?.let(::markSeen)
    }

    private fun markSeen(picture: File) {
        // Drawn this session, for the summary to offer: once, with the time spent on it last.
        drawnThisSession = drawnThisSession.filterNot { it.first == picture } + (picture to elapsedSeconds)
        val root = rootOf(picture) ?: return
        val k = key(picture)
        val seen = seenOf(root)
        if (seen.add(k)) lib.practice.setSeen(root, seen)
        // Drawing an image that came into the session flagged counts as having redone it -> clear
        // the flag. One flagged during this session is for the next: clearing it as the pose ended
        // meant every R was lost the moment you moved on.
        val redo = redoOf(root)
        if (picture.absolutePath in flaggedAtStart && redo.remove(k)) {
            lib.practice.setRedo(root, redo)
            redoTick++
        }
    }

    /** On by [step] pictures — two after a flicker of two — or, every one shown, a new cycle. */
    private fun advanceImage(step: Int) {
        if (index + step >= pool.size) {
            // All candidates have now been shown -> forget their seen state and start a new cycle.
            pool = startFreshCycle(candidates)
            index = 0
        } else {
            index += step
        }
    }

    fun next() {
        val step = if (posePairs()) 2 else 1
        markCurrentSeen()
        if (isRamp) {
            rampPose += 1
            if (rampPose >= rampTotalPoses) {
                endSession(completed = true) // ramp finished
                return
            }
        }
        advanceImage(step)
        sessionPoses += 1
        elapsedSeconds = 0
        isPaused = false
        referenceFlipped = false
        newPose()
    }

    fun previous() {
        if (isRamp && rampPose > 0) rampPose -= 1
        // Back by the pose stepped back to: two pictures where it was a flicker of two.
        index = (index - if (posePairs()) 2 else 1).coerceAtLeast(0)
        elapsedSeconds = 0
        isPaused = false
        referenceFlipped = false
        newPose()
    }

    /** The session is over: whatever lens a phase put on, the session's own is back. */
    private fun leavePhases() {
        leaveFlicker()
        ownLensBack()
        lensPhase = NEW_POSE
    }

    /** Called once per second by the session timer (only while running). */
    fun tick() {
        elapsedSeconds += 1
        sessionSeconds += 1
        // A memory pose never advances on its own: at the end the reference comes back and waits
        // for you, because a comparison you get no time to make is no comparison at all.
        // Nor does a pose that ends with the drawing: it waits for it to be brought in.
        if (autoAdvance && !isMemoryPose && currentStep?.compare != true && elapsedSeconds >= currentIntervalSeconds) {
            next()
        }
        followPhase()
    }
}

/** [PracticeState]'s lens has not been set for any phase of the pose yet. */
private const val NEW_POSE = -2

/** The pose is past its phases, or has none. */
private const val NO_PHASE = -1

/**
 * The pictures of one source that is on, as the picker shows them: under the source's [name];
 * none when it is not [found] — a folder not there, a board no longer one.
 */
data class PictureGroup(val source: DrawingSource, val name: String, val found: Boolean, val pictures: List<File>)

/** Where the Practice room is. */
enum class PracticePage {
    /** The session setup: exercise, timing, source. */
    Menu,

    /** Choosing the pictures to draw from, the timing beside them: the quick start. */
    Picker,

    /** A session running. */
    Session,

    /** What a session came to. */
    Summary,

    /** The person's drawing laid over its picture (F10.4). */
    Compare,
}

/**
 * Splits the play set into the next session's groups: images flagged for **redo** come first
 * (regardless of seen state), then the **unseen, un-flagged** images. Seen, un-flagged images are
 * dropped. [keyOf] maps a file to its key in [seen] and [redo]. Pure and deterministic (no
 * shuffle) so the ordering rule is unit-testable.
 */
fun poolGroups(
    all: List<File>,
    seen: Set<String>,
    redo: Set<String>,
    keyOf: (File) -> String = { it.name },
): Pair<List<File>, List<File>> {
    val redoFirst = all.filter { keyOf(it) in redo }
    val rest = all.filter { keyOf(it) !in seen && keyOf(it) !in redo }
    return redoFirst to rest
}

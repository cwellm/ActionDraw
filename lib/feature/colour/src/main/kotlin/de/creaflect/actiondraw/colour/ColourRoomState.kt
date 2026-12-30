package de.creaflect.actiondraw.colour

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.creaflect.actiondraw.Lib
import de.creaflect.actiondraw.Room
import de.creaflect.actiondraw.board.BoardRef
import de.creaflect.actiondraw.board.BoardSource
import de.creaflect.actiondraw.handoff.Handed
import de.creaflect.actiondraw.handoff.Receiver
import de.creaflect.actiondraw.platform.FileDialogs
import de.creaflect.actiondraw.platform.SystemClipboard
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jetbrains.skia.Image
import java.io.File
import java.time.LocalDate
import kotlin.math.abs
import kotlin.random.Random

/** The way out of the Colour room, which the app fills: where the person came from. */
fun interface ColourHost {
    fun leave()
}

/** The workbench's tools, under the palettes: one shown at a time. */
enum class Tool(val label: String) {
    MIXING("Mixing"),
    VARIATIONS("Variations"),
    PROPORTIONS("Proportions"),
    SIMULTANEOUS("Simultaneous contrast"),
    PICTURE("On a picture"),
    RAMP("Contrast ramp"),
    LIMITED("Limited palette"),
    LIBRARY("Library"),
}

/** A palette kept in the library under a [name], to take out again into the room. */
data class SavedPalette(val name: String, val palette: Palette)

/**
 * The Colour room (ROADMAP M12): the wheel in use and the gamut mask on it, up to [MAX_PALETTES]
 * palettes — one of them the one the wheel works on — how they are shown ([view]), the contrast
 * checker's text and background, the workbench's tools and the library. Kept among the lib's
 * preferences as it changes, so the room is as it was left when it is opened again; every change
 * kept can be undone. A hex copied goes to the host's [clipboard]; a palette saved goes where the
 * host's [dialogs] say, through the lib; a palette pinned goes onto one of the [boards] as a
 * picture. It takes pictures handed from the other rooms, as palettes of their colours. New
 * palettes are generated with [random].
 */
class ColourRoomState(
    private val lib: Lib,
    private val host: ColourHost = ColourHost {},
    private val clipboard: SystemClipboard = SystemClipboard.None,
    private val dialogs: FileDialogs = FileDialogs.None,
    private val boards: BoardSource = BoardSource.None,
    private val random: Random = Random.Default,
) : Receiver {
    var wheel by mutableStateOf(Wheel.PAINTER)
        private set
    var palettes by mutableStateOf(listOf(Palette("A")))
        private set

    /** Which palette the wheel works on. */
    var active by mutableStateOf(0)
        private set

    /** How the colours are shown: as they are, as values, or as a colour-blind viewer sees them. */
    var view by mutableStateOf(View.NORMAL)
        private set

    /** How strong an anomalous view is, 0..1. */
    var severity by mutableStateOf(DEFAULT_SEVERITY)
        private set

    /** The gamut mask laid on the wheel, or null. */
    var mask by mutableStateOf<GamutMask?>(null)
        private set

    /** The contrast checker's text colour. */
    var text by mutableStateOf(DEFAULT_TEXT)
        private set

    /** The contrast checker's background. */
    var background by mutableStateOf(DEFAULT_BASE.toRgb())
        private set

    /** The colours put into the checker lately, newest first, for its picker. */
    var recentChecks by mutableStateOf(listOf<Rgb>())
        private set

    /** The pairs the grid shows: all, or only those that pass a level. */
    var pairFilter by mutableStateOf<ContrastLevel?>(null)
        private set

    /** How wide the checker's column is, in dp; the divider before it moves it. */
    var checkerWidth by mutableStateOf(CHECKER_WIDTH)
        private set

    /** The workbench's tool on show. */
    var tool by mutableStateOf(Tool.MIXING)
        private set

    /** Mixing's two colours; null: the chosen palette's first and last. */
    var mixFrom by mutableStateOf<Rgb?>(null)
        private set
    var mixTo by mutableStateOf<Rgb?>(null)
        private set

    /** How the proportions view gives room, and which colour leads by the rule. */
    var proportion by mutableStateOf(Proportion.RULE)
        private set
    var proportionLead by mutableStateOf(0)
        private set

    /** The paints of the limited palette. */
    var pigments by mutableStateOf(Pigments.ZORN)
        private set

    /** Palettes kept under a name, across runs. */
    var library by mutableStateOf(listOf<SavedPalette>())
        private set

    /** What just happened — a hex copied, a palette saved — for the room to say briefly. */
    var notice by mutableStateOf<String?>(null)
        private set

    /** A text field of the room has the keyboard: Space is a space there, not a new palette. */
    var typing by mutableStateOf(false)

    private var historyVersion by mutableStateOf(0)
    private val past = ArrayDeque<Moment>()
    private val future = ArrayDeque<Moment>()
    private var recorded: Moment? = null
    private val grids = mutableMapOf<String, PixelGrid?>()

    init {
        restore()
        recorded = moment()
    }

    val palette: Palette get() = palettes[active]

    /** The chosen palette's colours, as the wheel shows them. */
    val swatches: List<Swatch> get() = palette.swatches(wheel)

    val canAddPalette: Boolean get() = palettes.size < MAX_PALETTES

    /** The checker's contrast ratio, WCAG 2's. */
    val ratio: Double get() = contrastRatio(text, background)

    /** The checker's APCA contrast, Lc, signed by polarity. */
    val apca: Double get() = apcaContrast(text, background)

    /** [rgb] as the room shows it, in its [view]. */
    fun shown(rgb: Rgb): Rgb = view.of(rgb, severity)

    // ---- The wheel, the view, the mask ----

    fun useWheel(next: Wheel) {
        if (next == wheel) return
        wheel = next
        save()
    }

    fun useView(next: View) {
        if (next == view) return
        view = next
        save()
    }

    fun useSeverity(next: Float) {
        severity = next.coerceIn(0.1f, 1f)
    }

    /** The gamut mask laid on the wheel, or lifted off again. */
    fun toggleMask() {
        mask = if (mask == null) GamutMask() else null
        save()
    }

    fun useMaskShape(shape: MaskShape) {
        mask = (mask ?: GamutMask()).copy(shape = shape)
        save()
    }

    /** The mask moved by ([dx], [dy]) on a wheel of radius 1; [settle] keeps it. */
    fun moveMask(dx: Float, dy: Float) {
        mask = mask?.moved(dx, dy)
    }

    /** The mask's first corner dragged to ([x], [y]): turned and sized to follow; [settle] keeps it. */
    fun maskCornerTo(x: Float, y: Float) {
        mask = mask?.cornerAt(x, y)
    }

    /** A palette of what the mask shows, at the chosen palette's brightness. */
    fun paletteFromMask(): Boolean {
        val m = mask ?: return false
        return insertCustom(m.colours(wheel, palette.key.v).map { it.toRgb() }, "the mask")
    }

    // ---- The palettes ----

    /** The palette the wheel works on from now on. */
    fun choose(index: Int) {
        if (index !in palettes.indices || index == active) return
        active = index
        save()
    }

    /**
     * A further palette, below the others and chosen at once: the same harmony as the chosen one,
     * from the colour across the wheel from its base — a second palette to hold beside the first.
     * False once there are [MAX_PALETTES].
     */
    fun addPalette(): Boolean {
        if (!canAddPalette) return false
        val from = palette
        val rule = if (from.rule == Rule.CUSTOM) Rule.ANALOGOUS else from.rule
        insert(Palette(nextName(), rule, across(from.key, wheel), rule.spreadOf(from.spread), rule.stepsOf(from.steps), even = from.even))
        return true
    }

    /** Palette [index] once more, right below it, chosen. */
    fun duplicate(index: Int): Boolean {
        val p = palettes.getOrNull(index) ?: return false
        if (!canAddPalette) return false
        insert(p.copy(name = nextName(), folded = false), at = index + 1)
        notice = "Palette ${palette.name}: a copy of ${p.name}"
        return true
    }

    /**
     * A palette from the hex codes in [text] — any text, as another tool copies a palette:
     * `#3A6EA6`, `3a6ea6`, `#36A`. One code makes an analogous palette from it, more a custom one
     * of them, up to [MAX_CUSTOM]. False, with a word why, when there is none or no room for it.
     */
    fun paletteFrom(text: String): Boolean {
        val colours = HEX_CODE.findAll(text)
            .mapNotNull { m ->
                val six = m.groups[1]?.value
                when {
                    six != null && (m.value.startsWith("#") || six.any(Char::isDigit)) -> Rgb.parseHex(six)
                    m.groups[2] != null -> Rgb.parseHex(m.groups[2]!!.value, short = true)
                    else -> null
                }
            }
            .distinctBy { it.hex }
            .take(MAX_CUSTOM)
            .toList()
        if (colours.isEmpty()) {
            notice = "No hex codes in that text"
            return false
        }
        if (colours.size == 1) {
            if (!roomForOne()) return false
            insert(Palette(nextName(), Rule.ANALOGOUS, colours[0].toHsv()))
            notice = "Palette ${palette.name} from 1 hex code"
            return true
        }
        return insertCustom(colours, "${colours.size} hex codes")
    }

    /** A palette taken away; the last one stays. */
    fun removePalette(index: Int) {
        if (palettes.size <= 1 || index !in palettes.indices) return
        palettes = palettes.filterIndexed { i, _ -> i != index }
        active = if (active > index) active - 1 else active.coerceAtMost(palettes.lastIndex)
        save()
    }

    /** Palette [index] folded to one strip of colours, or unfolded again. */
    fun toggleFolded(index: Int) {
        val p = palettes.getOrNull(index) ?: return
        updateAt(index) { it.copy(folded = !p.folded) }
        save()
    }

    /** How tall palette [index]'s swatches are drawn, in dp, within [SWATCH_HEIGHTS]; [settle] keeps it. */
    fun setHeight(index: Int, dp: Float) {
        if (index !in palettes.indices) return
        updateAt(index) { it.copy(height = dp.coerceIn(SWATCH_HEIGHTS.start, SWATCH_HEIGHTS.endInclusive)) }
    }

    /** The checker's column [dp] wide, within [CHECKER_WIDTHS]; [settle] keeps it. */
    fun resizeChecker(dp: Float) {
        checkerWidth = dp.coerceIn(CHECKER_WIDTHS.start, CHECKER_WIDTHS.endInclusive)
    }

    /**
     * The chosen palette's harmony from now on. Into custom, the colours it had become its own;
     * out of custom, the colour chosen becomes the base and a picture it came from is let go. A
     * rule's spread and steps start at its own defaults.
     */
    fun setRule(rule: Rule) {
        update { p ->
            when {
                p.rule == rule -> p
                rule == Rule.CUSTOM -> {
                    val swatches = p.swatches(wheel)
                    p.copy(rule = rule, spread = 0f, steps = 0, custom = swatches.map { it.colour }, chosen = swatches.indexOfFirst { it.base }.coerceAtLeast(0), keep = emptySet())
                }
                else -> p.copy(rule = rule, base = p.key, spread = rule.defaultSpread, steps = rule.defaultSteps, picture = null, points = emptyList())
            }
        }
        save()
    }

    /** The chosen palette's spread, within its rule's range; [settle] keeps it. */
    fun setSpread(degrees: Float) = update { it.copy(spread = it.rule.spreadOf(degrees)) }

    /** The chosen palette's number of steps, within its rule's range; [settle] keeps it. */
    fun setSteps(n: Int) = update { it.copy(steps = it.rule.stepsOf(n)) }

    /** Even lightness on the chosen palette, or off: its hues made equally light in OKLCH. */
    fun toggleEven() {
        update { it.copy(even = !it.even) }
        save()
    }

    /** The key colour's brightness; [settle] keeps it. */
    fun setBrightness(brightness: Float) = setKey { it.copy(v = brightness.coerceIn(0f, 1f)) }

    /**
     * The key colour — the base, or in custom the colour chosen — typed or pasted as hex. False, and
     * nothing changes, for what is not a colour; the short `#36A` only where [short] allows it, so
     * typing `#3A6EA6` does not stop at `#3A6`. A grey keeps the hue it had, so its saturation can
     * be raised again into the same colour.
     */
    fun setKeyHex(text: String, short: Boolean = false): Boolean {
        val hsv = Rgb.parseHex(text, short)?.toHsv() ?: return false
        setKey { old -> if (hsv.s == 0f) hsv.copy(h = old.h) else hsv }
        save()
        return true
    }

    /** The key colour becomes [colour] — a variation taken from the workbench. */
    fun useAsKey(colour: Hsv) {
        setKey { colour }
        save()
    }

    /** A gradient's end colour typed or pasted as hex, as [setKeyHex] takes the base. */
    fun setEndHex(text: String, short: Boolean = false): Boolean {
        val hsv = Rgb.parseHex(text, short)?.toHsv() ?: return false
        update { p -> p.copy(end = if (hsv.s == 0f) hsv.copy(h = p.endOn(wheel).h) else hsv) }
        save()
        return true
    }

    /**
     * Swatch [index] of the chosen palette dragged to [angle] degrees round the wheel and
     * [saturation] out from its centre. In a harmony the whole of it moves with the swatch: turned
     * by as much as the swatch was, its saturation scaled as the swatch's was. A custom palette's
     * colour moves alone — or, [Palette.linked], takes the others along in the same way. A
     * gradient's ends move alone, a colour between them moves both. [settle] keeps it.
     */
    fun drag(index: Int, angle: Float, saturation: Float) {
        val s = saturation.coerceIn(0f, 1f)
        update { p ->
            val swatches = p.swatches(wheel)
            val marker = swatches.getOrNull(index)?.colour ?: return@update p
            val turn = angle - wheel.angleOf(marker.h)
            val scale = if (marker.s > 0f) s / marker.s else Float.NaN
            fun moved(c: Hsv) = c.copy(h = wheel.hueAt(wheel.angleOf(c.h) + turn), s = if (scale.isNaN()) s else (c.s * scale).coerceIn(0f, 1f))
            fun placed(c: Hsv) = c.copy(h = wheel.hueAt(angle), s = s)
            when (p.rule) {
                Rule.CUSTOM -> if (p.linked) {
                    p.copy(custom = p.custom.map(::moved), chosen = index)
                } else {
                    p.copy(custom = p.custom.toMutableList().also { it[index] = placed(it[index]) }, chosen = index)
                }
                Rule.GRADIENT -> when (index) {
                    0 -> p.copy(base = placed(p.base))
                    swatches.lastIndex -> p.copy(end = placed(p.endOn(wheel)))
                    else -> p.copy(base = moved(p.base), end = moved(p.endOn(wheel)))
                }
                else -> p.copy(base = moved(p.base))
            }
        }
    }

    /** In a custom palette, colour [index] becomes the one the slider and the hex field work on. */
    fun chooseColour(index: Int) {
        val p = palette
        if (p.rule != Rule.CUSTOM || index !in p.custom.indices || index == p.chosen) return
        update { it.copy(chosen = index) }
        save()
    }

    /** A custom palette's colours locked together, so one dragged takes the others along — or apart again. */
    fun toggleLinked() {
        if (palette.rule != Rule.CUSTOM) return
        update { it.copy(linked = !it.linked) }
        save()
    }

    /** In a custom palette, colour [index] kept when a new palette is generated — or let go again. */
    fun toggleKeep(index: Int) {
        val p = palette
        if (p.rule != Rule.CUSTOM || index !in p.custom.indices) return
        update { it.copy(keep = if (index in it.keep) it.keep - index else it.keep + index) }
        save()
    }

    /** In a custom palette, one more colour — beside the one chosen, a little way round — up to [MAX_CUSTOM]. */
    fun addColour(): Boolean {
        val p = palette
        if (p.rule != Rule.CUSTOM || p.custom.size >= MAX_CUSTOM) return false
        val at = p.chosen + 1
        val grid = gridOf(p)
        // From a picture, the new colour is taken from its middle; otherwise a little way round.
        val next = grid?.sample(0.5f, 0.5f)?.toHsv() ?: p.key.copy(h = wheel.hueAt(wheel.angleOf(p.key.h) + 30f))
        update {
            it.copy(
                custom = it.custom.toMutableList().also { list -> list.add(at, next) },
                chosen = at,
                keep = it.keep.map { k -> if (k >= at) k + 1 else k }.toSet(),
                points = if (grid != null && it.points.size == it.custom.size) it.points.toMutableList().also { list -> list.add(at, 0.5f to 0.5f) } else it.points,
            )
        }
        save()
        return true
    }

    /** In a custom palette, the colour chosen taken away; two stay at least. */
    fun removeColour(): Boolean {
        val p = palette
        if (p.rule != Rule.CUSTOM || p.custom.size <= 2) return false
        val gone = p.chosen
        update {
            it.copy(
                custom = it.custom.filterIndexed { i, _ -> i != gone },
                chosen = gone.coerceAtMost(it.custom.size - 2),
                keep = it.keep.filter { k -> k != gone }.map { k -> if (k > gone) k - 1 else k }.toSet(),
                points = it.points.filterIndexed { i, _ -> i != gone },
            )
        }
        save()
        return true
    }

    // ---- Pictures ----

    /** Palette [p]'s picture, made small enough to read colour by colour, or null when it has none or it cannot be read. */
    fun gridOf(p: Palette): PixelGrid? = p.picture?.let { path -> grids.getOrPut(path) { readPicture(File(path)) } }

    private fun readPicture(file: File): PixelGrid? = runCatching { lib.pictures.decode(file)?.let(PixelGrid::of) }.getOrNull()

    /** A palette of [file]'s colours — its dominant ones and an accent — with markers on the picture to refine them. */
    fun paletteFromPicture(file: File): Boolean {
        val grid = readPicture(file) ?: run {
            notice = "Could not read ${file.name}"
            return false
        }
        if (!roomForOne()) return false
        grids[file.absolutePath] = grid
        val spots = colourSpots(grid)
        val colours = spots.map { (x, y) -> grid.sample(x, y).toHsv() }
        insert(Palette(nextName(), Rule.CUSTOM, colours.first(), custom = colours, picture = file.absolutePath, points = spots))
        notice = "Palette ${palette.name}: the colours of ${file.name}"
        return true
    }

    /** A palette of the colours in a picture that is no file — a sketch's page — without markers, since there is nothing to keep them on. */
    fun paletteFromPng(png: ByteArray, name: String): Boolean {
        val grid = runCatching { PixelGrid.of(Image.makeFromEncoded(png)) }.getOrNull() ?: return false
        if (!roomForOne()) return false
        val colours = colourSpots(grid).map { (x, y) -> grid.sample(x, y).toHsv() }
        insert(Palette(nextName(), Rule.CUSTOM, colours.first(), custom = colours))
        notice = "Palette ${palette.name}: the colours of $name"
        return true
    }

    /** A picture chosen in the file dialog, as a palette of its colours. */
    fun chooseAPicture(): Boolean {
        val file = dialogs.chooseFile(null, "Take colours from a picture", "Pictures", lib.pictures::isPicture) ?: return false
        return paletteFromPicture(file)
    }

    /** Palette [index]'s marker [point] moved to ([x], [y]) on its picture: its colour taken from there; [settle] keeps it. */
    fun movePoint(index: Int, point: Int, x: Float, y: Float) {
        val p = palettes.getOrNull(index) ?: return
        val grid = gridOf(p) ?: return
        if (point !in p.points.indices || point !in p.custom.indices) return
        val at = x.coerceIn(0f, 1f) to y.coerceIn(0f, 1f)
        updateAt(index) {
            it.copy(
                points = it.points.toMutableList().also { list -> list[point] = at },
                custom = it.custom.toMutableList().also { list -> list[point] = grid.sample(at.first, at.second).toHsv() },
                chosen = point,
            )
        }
    }

    override val room: Room get() = Room.COLOUR

    /** Any picture, a file or a page, is taken as a palette of its colours. */
    override fun offer(what: Handed): String = "Its colours"

    override fun take(what: Handed) {
        when (what) {
            is Handed.Picture -> paletteFromPicture(what.file)
            is Handed.Drawn -> paletteFromPng(what.png(), what.name)
        }
    }

    // ---- Generating, and the whole palette at once ----

    /**
     * A new palette in place of the chosen one, as Coolors' space bar makes one. A harmony gets a new
     * base — and, where it has them, a new spread and a new end — the harmony itself kept. A custom
     * palette keeps the colours marked [Palette.keep] and fills the rest from a harmony of a rule
     * drawn at random round the first colour kept, or round a new colour when none is.
     */
    fun generate() {
        update { p ->
            when (p.rule) {
                Rule.CUSTOM -> generatedCustom(p)
                else -> p.copy(
                    base = randomColour(),
                    spread = p.rule.spread?.let { r -> r.start + random.nextFloat() * (r.endInclusive - r.start) } ?: p.spread,
                    end = if (p.rule == Rule.GRADIENT) randomColour() else p.end,
                )
            }
        }
        notice = "A new palette ${palette.name}" + if (palette.rule == Rule.CUSTOM && palette.keep.isNotEmpty()) ", ${palette.keep.size} kept" else ""
        save()
    }

    private fun generatedCustom(p: Palette): Palette {
        val kept = p.keep.filter { it in p.custom.indices }.sorted()
        val anchor = kept.firstOrNull()?.let { p.custom[it] } ?: randomColour()
        val rule = GENERATED_FROM.random(random)
        val spread = rule.spread?.let { r -> r.start + random.nextFloat() * (r.endInclusive - r.start) } ?: rule.defaultSpread
        val harmony = harmony(rule, anchor, wheel, spread).filter { kept.isEmpty() || !it.base }.map { it.colour }
        // More than the harmony has: its colours again, lighter and darker.
        val pool = harmony + harmony.map { it.copy(v = it.v * 0.65f) } + harmony.map { it.copy(s = it.s * 0.55f, v = it.v + (1f - it.v) * 0.5f) }
        var next = 0
        return p.copy(custom = p.custom.mapIndexed { i, c -> if (i in kept) c else pool[next++ % pool.size] }, picture = null, points = emptyList())
    }

    /** A colour to start a palette from: any hue, neither washed out nor muddy. */
    private fun randomColour() = Hsv(random.nextFloat() * 360f, 0.35f + random.nextFloat() * 0.55f, 0.45f + random.nextFloat() * 0.5f)

    private var adjusting: Palette? = null

    /**
     * The whole of the chosen palette changed at once, from where it was when the change began:
     * every colour [turn]ed round the wheel (degrees), its [saturation] and [brightness] raised
     * towards full or lowered towards none (-1..1), and drawn towards warm or cool by [warmth]
     * (-1 cool .. 1 warm): its hue turned part of the way towards orange or towards blue. A
     * harmony changes through its base (and a gradient's end), so it stays the harmony it was.
     * [endAdjust] keeps it.
     */
    fun adjust(turn: Float, saturation: Float, brightness: Float, warmth: Float) {
        val from = adjusting ?: palette.also { adjusting = it }
        fun Hsv.adjusted(): Hsv {
            var a = wheel.angleOf(h) + turn
            if (warmth != 0f) {
                val target = wheel.angleOf(if (warmth > 0f) WARM else COOL)
                val towards = ((target - a) % 360f + 540f) % 360f - 180f
                a += towards * abs(warmth) * WARMTH_PULL
            }
            val s2 = if (saturation >= 0f) s + (1f - s) * saturation else s * (1f + saturation)
            val v2 = if (brightness >= 0f) v + (1f - v) * brightness else v * (1f + brightness)
            return Hsv(wheel.hueAt(a), s2.coerceIn(0f, 1f), v2.coerceIn(0f, 1f))
        }
        update {
            when (from.rule) {
                Rule.CUSTOM -> from.copy(custom = from.custom.map { c -> c.adjusted() })
                Rule.GRADIENT -> from.copy(base = from.base.adjusted(), end = from.endOn(wheel).adjusted())
                else -> from.copy(base = from.base.adjusted())
            }
        }
    }

    /** The change [adjust] made is kept, and the next starts from here. */
    fun endAdjust() {
        adjusting = null
        save()
    }

    /** A drag or a slide has ended: what it changed is kept. */
    fun settle() = save()

    // ---- The workbench ----

    fun useTool(next: Tool) {
        tool = next
        save(record = false)
    }

    /** Mixing's two colours: as chosen, or the chosen palette's first and last. */
    val mixEnds: Pair<Rgb, Rgb> get() = (mixFrom ?: swatches.first().colour.toRgb()) to (mixTo ?: swatches.last().colour.toRgb())

    fun useMixFrom(colour: Rgb?) {
        mixFrom = colour
        save()
    }

    fun useMixTo(colour: Rgb?) {
        mixTo = colour
        save()
    }

    /** The two colours mixed in [steps] steps: as light mixes (RGB), and as paint mixes. */
    fun mixes(steps: Int = MIX_STEPS): Pair<List<Rgb>, List<Rgb>> {
        val (a, b) = mixEnds
        val ts = (0 until steps).map { it / (steps - 1f) }
        return ts.map { t -> Rgb(a.r + (b.r - a.r) * t, a.g + (b.g - a.g) * t, a.b + (b.b - a.b) * t) } to ts.map { t -> mixPaint(a, b, t) }
    }

    /** A palette of the paint mixes between mixing's two colours. */
    fun paletteFromMixes(): Boolean = insertCustom(mixes().second, "a paint mix")

    fun useProportion(next: Proportion) {
        proportion = next
        save(record = false)
    }

    /** The colour that leads by the rule: its index in the chosen palette. */
    fun leadWith(index: Int) {
        proportionLead = index
        save(record = false)
    }

    /** A contrast ramp of the key colour's hue against the checker's background. */
    fun ramp(): List<Pair<Double, Rgb?>> = contrastRamp(palette.key, background)

    /** A palette of the contrast ramp's colours. */
    fun paletteFromRamp(): Boolean = insertCustom(ramp().mapNotNull { it.second }, "a contrast ramp")

    fun usePigments(next: Pigments) {
        pigments = next
        save(record = false)
    }

    /** The limited palette's paints: the preset's, or the chosen palette's first four. */
    fun paints(): List<Rgb> = if (pigments == Pigments.PALETTE) swatches.take(4).map { it.colour.toRgb() } else pigments.paints.map { it.second }

    /** A palette of the paints and the half-and-half mix of each pair of them. */
    fun paletteFromPaints(): Boolean {
        val paints = paints()
        return insertCustom(paints + limitedMixes(paints).map { it[2] }, "${pigments.label}'s paints")
    }

    /** The pairs the grid shows from now on: all (null), or those that pass [level]. */
    fun usePairFilter(level: ContrastLevel?) {
        pairFilter = level
        save(record = false)
    }

    // ---- The library ----

    /** Palette [index] kept in the library, under its letter, its harmony and the day. */
    fun keepInLibrary(index: Int) {
        val p = palettes.getOrNull(index) ?: return
        val name = "Palette ${p.name} · ${p.rule.label} · ${LocalDate.now()}"
        library = library + SavedPalette(name, p.copy(folded = false))
        notice = "Kept in the library: $name"
        save(record = false)
    }

    /** Library palette [index] taken out into the room, as a further palette. */
    fun takeFromLibrary(index: Int): Boolean {
        val saved = library.getOrNull(index) ?: return false
        if (!roomForOne()) return false
        insert(saved.palette.copy(name = nextName()))
        notice = "Palette ${palette.name}: ${saved.name}"
        return true
    }

    fun renameInLibrary(index: Int, name: String) {
        if (index !in library.indices) return
        library = library.toMutableList().also { it[index] = it[index].copy(name = name) }
        save(record = false)
    }

    fun removeFromLibrary(index: Int) {
        if (index !in library.indices) return
        library = library.filterIndexed { i, _ -> i != index }
        save(record = false)
    }

    // ---- Undo, redo ----

    val canUndo: Boolean get() = historyVersion >= 0 && past.isNotEmpty()
    val canRedo: Boolean get() = historyVersion >= 0 && future.isNotEmpty()

    /** The last change kept, undone: the palettes, the wheel, the mask and the checker as before it. */
    fun undo(): Boolean {
        val before = past.removeLastOrNull() ?: return false
        future.addLast(moment())
        back(before)
        return true
    }

    /** The change last undone, made again. */
    fun redo(): Boolean {
        val after = future.removeLastOrNull() ?: return false
        past.addLast(moment())
        back(after)
        return true
    }

    private fun back(to: Moment) {
        wheel = to.wheel
        palettes = to.palettes
        active = to.active.coerceIn(0, palettes.lastIndex)
        text = to.text
        background = to.background
        mask = to.mask
        recorded = moment()
        historyVersion++
        save(record = false)
    }

    // ---- Copying, saving, pinning ----

    /** [colour]'s hex onto the clipboard. */
    fun copy(colour: Rgb) {
        clipboard.copyText(colour.hex)
        notice = "Copied ${colour.hex}"
    }

    /** [colour] as CSS writes it — `rgb(58, 110, 166)` — onto the clipboard. */
    fun copyRgb(colour: Rgb) {
        clipboard.copyText(colour.css)
        notice = "Copied ${colour.css}"
    }

    /** Every hex of palette [index] onto the clipboard, one per line. */
    fun copyPalette(index: Int) {
        val p = palettes.getOrNull(index) ?: return
        val hexes = p.swatches(wheel).map { it.colour.hex }
        clipboard.copyText(hexes.joinToString("\n"))
        notice = "Copied palette ${p.name}: ${hexes.joinToString(" ")}"
    }

    /** Palette [index] — or every palette, when null — as it goes out of the room. */
    fun named(index: Int?): List<NamedPalette> =
        (if (index == null) palettes else listOfNotNull(palettes.getOrNull(index)))
            .map { p -> NamedPalette("Palette ${p.name} · ${p.rule.label}", p.swatches(wheel).map { it.colour.toRgb() }) }

    /**
     * Palette [index] — every palette, when null — saved as [format] where the save dialog says.
     * False when the dialog was cancelled or the file could not be written.
     */
    fun export(format: PaletteFormat, index: Int? = null): Boolean {
        val stem = if (index == null) "Palettes" else "Palette ${palettes.getOrNull(index)?.name ?: return false}"
        val target = dialogs.chooseSaveFile("$stem.${format.extension}", null) ?: return false
        val bytes = encode(format, named(index))
        val written = if (format == PaletteFormat.PNG) lib.pictures.writePng(bytes, target) else lib.palettes.write(target, bytes)
        notice = if (written != null) "Saved as ${written.name}" else "Could not save ${target.name}"
        return written != null
    }

    /** The boards a palette can be pinned to. */
    fun boards(): List<BoardRef> = boards.available()

    /** Palette [index] as a swatch sheet, written into the board in [dir] and pinned there as a card. */
    fun pinTo(index: Int, dir: File): Boolean {
        val p = palettes.getOrNull(index) ?: return false
        val written = lib.pictures.writePng(encode(PaletteFormat.PNG, named(index)), File(dir, "Palette ${p.name}.png"), beside = true)
        notice = if (written == null) "Could not write into the board" else boards.pin(dir, listOf(written))
        return written != null
    }

    fun clearNotice() {
        notice = null
    }

    // ---- The contrast checker ----

    fun useAsText(colour: Rgb) {
        text = colour
        rememberCheck(colour)
        save()
    }

    fun useAsBackground(colour: Rgb) {
        background = colour
        rememberCheck(colour)
        save()
    }

    private fun rememberCheck(colour: Rgb) {
        recentChecks = (listOf(colour) + recentChecks.filter { it.hex != colour.hex }).take(RECENT_CHECKS)
    }

    /** The checker's text colour as hex; false, and nothing changes, for what is not one. */
    fun useAsTextHex(hex: String, short: Boolean = false): Boolean = Rgb.parseHex(hex, short)?.also(::useAsText) != null

    /** The checker's background as hex; false, and nothing changes, for what is not one. */
    fun useAsBackgroundHex(hex: String, short: Boolean = false): Boolean = Rgb.parseHex(hex, short)?.also(::useAsBackground) != null

    fun swap() {
        val t = text
        text = background
        background = t
        save()
    }

    /** A pair put into the checker at once — from the grid of a palette's pairs. */
    fun check(text: Rgb, background: Rgb) {
        this.text = text
        this.background = background
        save()
    }

    /** Back where the person came from. */
    fun leave() {
        save()
        host.leave()
    }

    // ---- Kept between runs ----

    private fun nextName(): String = ('A'..'Z').map(Char::toString).first { letter -> palettes.none { it.name == letter } }

    private fun roomForOne(): Boolean {
        if (canAddPalette) return true
        notice = "Eight palettes: take one away for another"
        return false
    }

    /** A further custom palette of [colours], said to come from [what]. */
    private fun insertCustom(colours: List<Rgb>, what: String): Boolean {
        val hsv = colours.take(MAX_CUSTOM).map { it.toHsv() }
        if (hsv.size < 2 || !roomForOne()) return false
        insert(Palette(nextName(), Rule.CUSTOM, hsv.first(), custom = hsv))
        notice = "Palette ${palette.name} from $what"
        return true
    }

    private fun insert(p: Palette, at: Int = palettes.size) {
        palettes = palettes.toMutableList().also { it.add(at, p) }
        active = at
        save()
    }

    private fun update(change: (Palette) -> Palette) = updateAt(active, change)

    private fun updateAt(index: Int, change: (Palette) -> Palette) {
        palettes = palettes.toMutableList().also { it[index] = change(it[index]) }
    }

    private fun setKey(change: (Hsv) -> Hsv) = update { p ->
        if (p.rule == Rule.CUSTOM && p.chosen in p.custom.indices) {
            p.copy(custom = p.custom.toMutableList().also { it[p.chosen] = change(it[p.chosen]) })
        } else {
            p.copy(base = change(p.base))
        }
    }

    /** What undo goes back to: the room's colours, not how it is looked at. */
    private data class Moment(val wheel: Wheel, val palettes: List<Palette>, val active: Int, val text: Rgb, val background: Rgb, val mask: GamutMask?)

    private fun moment() = Moment(wheel, palettes, active, text, background, mask)

    /** Kept among the preferences; with [record], a step back to before it is remembered when the room's colours changed. */
    private fun save(record: Boolean = true) {
        val now = moment()
        val before = recorded
        if (record && before != null && before != now) {
            past.addLast(before)
            while (past.size > MAX_UNDO) past.removeFirst()
            future.clear()
            historyVersion++
        }
        recorded = now
        val kept = Kept(
            wheel = wheel.name,
            active = active,
            view = view.name,
            severity = severity,
            palettes = palettes.map { it.kept() },
            text = text.hex,
            background = background.hex,
            checkerWidth = checkerWidth,
            mask = mask?.let { KeptMask(it.shape.name, it.x, it.y, it.turn, it.size) },
            tool = tool.name,
            mixFrom = mixFrom?.hex,
            mixTo = mixTo?.hex,
            proportion = proportion.name,
            proportionLead = proportionLead,
            pigments = pigments.name,
            pairFilter = pairFilter?.name,
            library = library.map { KeptSaved(it.name, it.palette.kept()) },
        )
        runCatching { lib.preferences.setColourRoomJson(json.encodeToString(Kept.serializer(), kept)) }
    }

    private fun restore() {
        val kept = lib.preferences.colourRoomJson()?.let { runCatching { json.decodeFromString(Kept.serializer(), it) }.getOrNull() } ?: return
        wheel = Wheel.entries.firstOrNull { it.name == kept.wheel } ?: Wheel.PAINTER
        val restored = kept.palettes.take(MAX_PALETTES).map { it.palette() }
        if (restored.isNotEmpty()) palettes = restored
        active = kept.active.coerceIn(0, palettes.lastIndex)
        // Before views there was a switch for values alone.
        view = View.entries.firstOrNull { it.name == kept.view } ?: if (kept.values) View.VALUES else View.NORMAL
        severity = (kept.severity ?: DEFAULT_SEVERITY).coerceIn(0.1f, 1f)
        kept.text?.let(Rgb::parseHex)?.let { text = it }
        kept.background?.let(Rgb::parseHex)?.let { background = it }
        checkerWidth = (kept.checkerWidth ?: CHECKER_WIDTH).coerceIn(CHECKER_WIDTHS.start, CHECKER_WIDTHS.endInclusive)
        mask = kept.mask?.let { m ->
            GamutMask(MaskShape.entries.firstOrNull { it.name == m.shape } ?: MaskShape.TRIANGLE, m.x, m.y, m.turn, m.size.coerceIn(GamutMask.MIN_SIZE, GamutMask.MAX_SIZE))
        }
        tool = Tool.entries.firstOrNull { it.name == kept.tool } ?: Tool.MIXING
        mixFrom = kept.mixFrom?.let(Rgb::parseHex)
        mixTo = kept.mixTo?.let(Rgb::parseHex)
        proportion = Proportion.entries.firstOrNull { it.name == kept.proportion } ?: Proportion.RULE
        proportionLead = kept.proportionLead
        pigments = Pigments.entries.firstOrNull { it.name == kept.pigments } ?: Pigments.ZORN
        pairFilter = ContrastLevel.entries.firstOrNull { it.name == kept.pairFilter }
        library = kept.library.map { SavedPalette(it.name, it.palette.palette()) }
    }

    companion object {
        /** How many palettes can stand one below the other. */
        const val MAX_PALETTES = 8

        /** How many colours a custom palette holds at most. */
        const val MAX_CUSTOM = 12

        /** How many changes can be undone. */
        const val MAX_UNDO = 100

        /** The checker's column as it opens, and how far the divider moves it, in dp. */
        const val CHECKER_WIDTH = 330f
        val CHECKER_WIDTHS = 280f..560f

        /** The checker's text colour in a new room: near black, on the room's first base. */
        val DEFAULT_TEXT = Rgb.ofArgb(0xFF111111.toInt())

        /** Warm and cool, as the warm–cool slider pulls hues: orange and blue, in light's degrees. */
        const val WARM = 30f
        const val COOL = 210f

        /** How far a full warm–cool slide turns a hue towards warm or cool: half the way. */
        const val WARMTH_PULL = 0.5f

        /** How many steps mixing shows between its two colours, both ends among them. */
        const val MIX_STEPS = 7

        private const val RECENT_CHECKS = 8

        /** The rules a custom palette's free colours are drawn from when generated. */
        private val GENERATED_FROM = Rule.entries.filter { it.hues } + Rule.MONOCHROMATIC

        /** A hex code in any text: six digits with or without `#` (a word of six letters only with it), or `#` and three. */
        private val HEX_CODE = Regex("""(?<![0-9A-Za-z#])#?([0-9A-Fa-f]{6})(?![0-9A-Za-z])|(?<![0-9A-Za-z])(#[0-9A-Fa-f]{3})(?![0-9A-Za-z])""")

        private val json = Json { ignoreUnknownKeys = true }
    }
}

@Serializable
private data class Kept(
    val wheel: String = "PAINTER",
    val active: Int = 0,
    val values: Boolean = false,
    val view: String? = null,
    val severity: Float? = null,
    val palettes: List<KeptPalette> = emptyList(),
    val text: String? = null,
    val background: String? = null,
    val checkerWidth: Float? = null,
    val mask: KeptMask? = null,
    val tool: String? = null,
    val mixFrom: String? = null,
    val mixTo: String? = null,
    val proportion: String? = null,
    val proportionLead: Int = 0,
    val pigments: String? = null,
    val pairFilter: String? = null,
    val library: List<KeptSaved> = emptyList(),
)

@Serializable
private data class KeptPalette(
    val name: String,
    val rule: String,
    val base: KeptColour,
    val spread: Float = 0f,
    val custom: List<KeptColour> = emptyList(),
    val chosen: Int = 0,
    val steps: Int? = null,
    val end: KeptColour? = null,
    val even: Boolean = false,
    val keep: List<Int> = emptyList(),
    val linked: Boolean = false,
    val height: Float = SWATCH_HEIGHT,
    val folded: Boolean = false,
    val picture: String? = null,
    val points: List<KeptPoint> = emptyList(),
) {
    fun palette(): Palette {
        val r = Rule.entries.firstOrNull { it.name == rule } ?: Rule.ANALOGOUS
        val colours = custom.take(ColourRoomState.MAX_CUSTOM).map { it.colour() }
        val h = height.coerceIn(SWATCH_HEIGHTS.start, SWATCH_HEIGHTS.endInclusive)
        if (r == Rule.CUSTOM && colours.size < 2) return Palette(name, Rule.ANALOGOUS, base.colour(), height = h, folded = folded)
        return Palette(
            name, r, base.colour(), r.spreadOf(spread), r.stepsOf(steps ?: r.defaultSteps), end?.colour(), even,
            colours, chosen.coerceIn(0, (colours.size - 1).coerceAtLeast(0)), keep.filter { it in colours.indices }.toSet(), linked, h, folded,
            picture, points.take(colours.size).map { it.x to it.y },
        )
    }
}

private fun Palette.kept() = KeptPalette(
    name, rule.name, base.kept(), spread, custom.map { it.kept() }, chosen,
    steps = steps, end = end?.kept(), even = even, keep = keep.sorted(), linked = linked, height = height, folded = folded,
    picture = picture, points = points.map { KeptPoint(it.first, it.second) },
)

@Serializable
private data class KeptColour(val h: Float, val s: Float, val v: Float) {
    fun colour() = Hsv(normalised(h), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
}

@Serializable
private data class KeptPoint(val x: Float, val y: Float)

@Serializable
private data class KeptMask(val shape: String, val x: Float, val y: Float, val turn: Float, val size: Float)

@Serializable
private data class KeptSaved(val name: String, val palette: KeptPalette)

private fun Hsv.kept() = KeptColour(h, s, v)

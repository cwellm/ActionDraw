package de.creaflect.actiondraw.colour

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.creaflect.actiondraw.Lib
import de.creaflect.actiondraw.board.BoardRef
import de.creaflect.actiondraw.board.BoardSource
import de.creaflect.actiondraw.platform.FileDialogs
import de.creaflect.actiondraw.platform.SystemClipboard
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.math.abs
import kotlin.random.Random

/** The way out of the Colour room, which the app fills: where the person came from. */
fun interface ColourHost {
    fun leave()
}

/**
 * The Colour room (ROADMAP M12): the wheel in use, up to [MAX_PALETTES] palettes — one of them the
 * one the wheel works on — how they are shown ([view]), and the contrast checker's text and
 * background. Kept among the lib's preferences as it changes, so the room is as it was left when it
 * is opened again. A hex copied goes to the host's [clipboard]; a palette saved goes where the
 * host's [dialogs] say, through the lib; a palette pinned goes onto one of the [boards] as a
 * picture. New palettes are generated with [random].
 */
class ColourRoomState(
    private val lib: Lib,
    private val host: ColourHost = ColourHost {},
    private val clipboard: SystemClipboard = SystemClipboard.None,
    private val dialogs: FileDialogs = FileDialogs.None,
    private val boards: BoardSource = BoardSource.None,
    private val random: Random = Random.Default,
) {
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

    /** The contrast checker's text colour. */
    var text by mutableStateOf(DEFAULT_TEXT)
        private set

    /** The contrast checker's background. */
    var background by mutableStateOf(DEFAULT_BASE.toRgb())
        private set

    /** The colours put into the checker lately, newest first, for its picker. */
    var recentChecks by mutableStateOf(listOf<Rgb>())
        private set

    /** How wide the checker's column is, in dp; the divider before it moves it. */
    var checkerWidth by mutableStateOf(CHECKER_WIDTH)
        private set

    /** What just happened — a hex copied, a palette saved — for the room to say briefly. */
    var notice by mutableStateOf<String?>(null)
        private set

    /** A text field of the room has the keyboard: Space is a space there, not a new palette. */
    var typing by mutableStateOf(false)

    init {
        restore()
    }

    val palette: Palette get() = palettes[active]

    /** The chosen palette's colours, as the wheel shows them. */
    val swatches: List<Swatch> get() = palette.swatches(wheel)

    val canAddPalette: Boolean get() = palettes.size < MAX_PALETTES

    /** The checker's contrast ratio, WCAG 2's. */
    val ratio: Double get() = contrastRatio(text, background)

    /** [rgb] as the room shows it, in its [view]. */
    fun shown(rgb: Rgb): Rgb = view.of(rgb)

    // ---- The wheel, the view ----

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
        if (!canAddPalette) {
            notice = "Eight palettes: take one away for another"
            return false
        }
        val hsv = colours.map { it.toHsv() }
        val made = if (hsv.size == 1) Palette(nextName(), Rule.ANALOGOUS, hsv[0]) else Palette(nextName(), Rule.CUSTOM, hsv[0], custom = hsv)
        insert(made)
        notice = "Palette ${made.name} from ${colours.size} hex code" + if (colours.size == 1) "" else "s"
        return true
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
     * out of custom, the colour chosen becomes the base. A rule's spread and steps start at its own
     * defaults; a gradient starts towards the colour across the wheel.
     */
    fun setRule(rule: Rule) {
        update { p ->
            when {
                p.rule == rule -> p
                rule == Rule.CUSTOM -> {
                    val swatches = p.swatches(wheel)
                    p.copy(rule = rule, spread = 0f, steps = 0, custom = swatches.map { it.colour }, chosen = swatches.indexOfFirst { it.base }.coerceAtLeast(0), keep = emptySet())
                }
                else -> p.copy(rule = rule, base = p.key, spread = rule.defaultSpread, steps = rule.defaultSteps)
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
        val from = p.key
        val at = p.chosen + 1
        val next = from.copy(h = wheel.hueAt(wheel.angleOf(from.h) + 30f))
        update {
            it.copy(
                custom = it.custom.toMutableList().also { list -> list.add(at, next) },
                chosen = at,
                keep = it.keep.map { k -> if (k >= at) k + 1 else k }.toSet(),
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
            )
        }
        save()
        return true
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
        return p.copy(custom = p.custom.mapIndexed { i, c -> if (i in kept) c else pool[next++ % pool.size] })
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

    private fun save() {
        val kept = Kept(
            wheel = wheel.name,
            active = active,
            view = view.name,
            palettes = palettes.map { p ->
                KeptPalette(
                    p.name, p.rule.name, p.base.kept(), p.spread, p.custom.map { it.kept() }, p.chosen,
                    steps = p.steps, end = p.end?.kept(), even = p.even, keep = p.keep.sorted(), linked = p.linked, height = p.height, folded = p.folded,
                )
            },
            text = text.hex,
            background = background.hex,
            checkerWidth = checkerWidth,
        )
        runCatching { lib.preferences.setColourRoomJson(json.encodeToString(Kept.serializer(), kept)) }
    }

    private fun restore() {
        val kept = lib.preferences.colourRoomJson()?.let { runCatching { json.decodeFromString(Kept.serializer(), it) }.getOrNull() } ?: return
        wheel = Wheel.entries.firstOrNull { it.name == kept.wheel } ?: Wheel.PAINTER
        val restored = kept.palettes.take(MAX_PALETTES).map { k ->
            val rule = Rule.entries.firstOrNull { it.name == k.rule } ?: Rule.ANALOGOUS
            val custom = k.custom.take(MAX_CUSTOM).map { it.colour() }
            val height = k.height.coerceIn(SWATCH_HEIGHTS.start, SWATCH_HEIGHTS.endInclusive)
            if (rule == Rule.CUSTOM && custom.size < 2) {
                Palette(k.name, Rule.ANALOGOUS, k.base.colour(), height = height, folded = k.folded)
            } else {
                Palette(
                    k.name, rule, k.base.colour(), rule.spreadOf(k.spread), rule.stepsOf(k.steps ?: rule.defaultSteps), k.end?.colour(), k.even,
                    custom, k.chosen.coerceIn(0, (custom.size - 1).coerceAtLeast(0)), k.keep.filter { it in custom.indices }.toSet(), k.linked, height, k.folded,
                )
            }
        }
        if (restored.isNotEmpty()) palettes = restored
        active = kept.active.coerceIn(0, palettes.lastIndex)
        // Before views there was a switch for values alone.
        view = View.entries.firstOrNull { it.name == kept.view } ?: if (kept.values) View.VALUES else View.NORMAL
        kept.text?.let(Rgb::parseHex)?.let { text = it }
        kept.background?.let(Rgb::parseHex)?.let { background = it }
        checkerWidth = (kept.checkerWidth ?: CHECKER_WIDTH).coerceIn(CHECKER_WIDTHS.start, CHECKER_WIDTHS.endInclusive)
    }

    companion object {
        /** How many palettes can stand one below the other. */
        const val MAX_PALETTES = 8

        /** How many colours a custom palette holds at most. */
        const val MAX_CUSTOM = 12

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
    val palettes: List<KeptPalette> = emptyList(),
    val text: String? = null,
    val background: String? = null,
    val checkerWidth: Float? = null,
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
)

@Serializable
private data class KeptColour(val h: Float, val s: Float, val v: Float) {
    fun colour() = Hsv(normalised(h), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
}

private fun Hsv.kept() = KeptColour(h, s, v)

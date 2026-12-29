package de.creaflect.actiondraw.colour

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.creaflect.actiondraw.Preferences
import de.creaflect.actiondraw.platform.SystemClipboard
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The way out of the Colour room, which the app fills: where the person came from. */
fun interface ColourHost {
    fun leave()
}

/**
 * The Colour room (ROADMAP M12): the wheel in use, up to [MAX_PALETTES] palettes — one of them the
 * one the wheel works on — whether they show as their values, and the contrast checker's text and
 * background. Kept among the [preferences] as it changes, so the room is as it was left when it is
 * opened again; a hex copied goes to the host's [clipboard].
 */
class ColourRoomState(
    private val preferences: Preferences,
    private val host: ColourHost = ColourHost {},
    private val clipboard: SystemClipboard = SystemClipboard.None,
) {
    var wheel by mutableStateOf(Wheel.PAINTER)
        private set
    var palettes by mutableStateOf(listOf(Palette("A")))
        private set

    /** Which palette the wheel works on. */
    var active by mutableStateOf(0)
        private set

    /** Every swatch shown as the grey of its lightness, for a palette's value structure. */
    var values by mutableStateOf(false)
        private set

    /** The contrast checker's text colour. */
    var text by mutableStateOf(DEFAULT_TEXT)
        private set

    /** The contrast checker's background. */
    var background by mutableStateOf(DEFAULT_BASE.toRgb())
        private set

    /** What just happened — a hex copied — for the room to say briefly. */
    var notice by mutableStateOf<String?>(null)
        private set

    init {
        restore()
    }

    val palette: Palette get() = palettes[active]

    /** The chosen palette's colours, as the wheel shows them. */
    val swatches: List<Swatch> get() = palette.swatches(wheel)

    val canAddPalette: Boolean get() = palettes.size < MAX_PALETTES

    /** The checker's contrast ratio, WCAG 2's. */
    val ratio: Double get() = contrastRatio(text, background)

    // ---- The wheel and the palettes ----

    fun useWheel(next: Wheel) {
        if (next == wheel) return
        wheel = next
        save()
    }

    fun toggleValues() {
        values = !values
        save()
    }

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
        val name = ('A'..'Z').map(Char::toString).first { letter -> palettes.none { it.name == letter } }
        val across = from.key.copy(h = wheel.hueAt(wheel.angleOf(from.key.h) + 180f))
        val rule = if (from.rule == Rule.CUSTOM) Rule.ANALOGOUS else from.rule
        palettes = palettes + Palette(name, rule, across, rule.spreadOf(from.spread))
        active = palettes.lastIndex
        save()
        return true
    }

    /** A palette taken away; the last one stays. */
    fun removePalette(index: Int) {
        if (palettes.size <= 1 || index !in palettes.indices) return
        palettes = palettes.filterIndexed { i, _ -> i != index }
        active = if (active > index) active - 1 else active.coerceAtMost(palettes.lastIndex)
        save()
    }

    /**
     * The chosen palette's harmony from now on. Into custom, the colours it had become its own;
     * out of custom, the colour chosen becomes the base. A rule's spread starts at its own default.
     */
    fun setRule(rule: Rule) {
        update { p ->
            when {
                p.rule == rule -> p
                rule == Rule.CUSTOM -> {
                    val swatches = p.swatches(wheel)
                    p.copy(rule = rule, custom = swatches.map { it.colour }, chosen = swatches.indexOfFirst { it.base }.coerceAtLeast(0))
                }
                else -> p.copy(rule = rule, base = p.key, spread = rule.defaultSpread)
            }
        }
        save()
    }

    /** The chosen palette's spread, within its rule's range; [settle] keeps it. */
    fun setSpread(degrees: Float) = update { it.copy(spread = it.rule.spreadOf(degrees)) }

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

    /**
     * Swatch [index] of the chosen palette dragged to [angle] degrees round the wheel and
     * [saturation] out from its centre: the whole harmony turns with it and takes the saturation it
     * was dragged to. In a custom palette that colour alone moves, and becomes the one chosen.
     * [settle] keeps it.
     */
    fun drag(index: Int, angle: Float, saturation: Float) {
        val s = saturation.coerceIn(0f, 1f)
        update { p ->
            if (p.rule == Rule.CUSTOM) {
                if (index !in p.custom.indices) {
                    p
                } else {
                    val moved = p.custom.toMutableList().also { it[index] = it[index].copy(h = wheel.hueAt(angle), s = s) }
                    p.copy(custom = moved, chosen = index)
                }
            } else {
                val swatch = p.swatches(wheel).getOrNull(index) ?: return@update p
                val saturationOfBase = if (swatch.saturation > 0f) (s / swatch.saturation).coerceIn(0f, 1f) else p.base.s
                p.copy(base = p.base.copy(h = wheel.hueAt(angle - swatch.turn), s = saturationOfBase))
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

    /** In a custom palette, one more colour — beside the one chosen, a little way round — up to [MAX_CUSTOM]. */
    fun addColour(): Boolean {
        val p = palette
        if (p.rule != Rule.CUSTOM || p.custom.size >= MAX_CUSTOM) return false
        val from = p.key
        val next = from.copy(h = wheel.hueAt(wheel.angleOf(from.h) + 30f))
        update { it.copy(custom = it.custom.toMutableList().also { list -> list.add(it.chosen + 1, next) }, chosen = it.chosen + 1) }
        save()
        return true
    }

    /** In a custom palette, the colour chosen taken away; two stay at least. */
    fun removeColour(): Boolean {
        val p = palette
        if (p.rule != Rule.CUSTOM || p.custom.size <= 2) return false
        update { it.copy(custom = it.custom.filterIndexed { i, _ -> i != it.chosen }, chosen = it.chosen.coerceAtMost(it.custom.size - 2)) }
        save()
        return true
    }

    /** A drag or a slide has ended: what it changed is kept. */
    fun settle() = save()

    // ---- Copying ----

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

    fun clearNotice() {
        notice = null
    }

    // ---- The contrast checker ----

    fun useAsText(colour: Rgb) {
        text = colour
        save()
    }

    fun useAsBackground(colour: Rgb) {
        background = colour
        save()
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

    private fun update(change: (Palette) -> Palette) {
        palettes = palettes.toMutableList().also { it[active] = change(it[active]) }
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
            values = values,
            palettes = palettes.map { p -> KeptPalette(p.name, p.rule.name, p.base.kept(), p.spread, p.custom.map { it.kept() }, p.chosen) },
            text = text.hex,
            background = background.hex,
        )
        runCatching { preferences.setColourRoomJson(json.encodeToString(Kept.serializer(), kept)) }
    }

    private fun restore() {
        val kept = preferences.colourRoomJson()?.let { runCatching { json.decodeFromString(Kept.serializer(), it) }.getOrNull() } ?: return
        wheel = Wheel.entries.firstOrNull { it.name == kept.wheel } ?: Wheel.PAINTER
        val restored = kept.palettes.take(MAX_PALETTES).map { k ->
            val rule = Rule.entries.firstOrNull { it.name == k.rule } ?: Rule.ANALOGOUS
            val custom = k.custom.take(MAX_CUSTOM).map { it.colour() }
            if (rule == Rule.CUSTOM && custom.size < 2) {
                Palette(k.name, Rule.ANALOGOUS, k.base.colour())
            } else {
                Palette(k.name, rule, k.base.colour(), rule.spreadOf(k.spread), custom, k.chosen.coerceIn(0, (custom.size - 1).coerceAtLeast(0)))
            }
        }
        if (restored.isNotEmpty()) palettes = restored
        active = kept.active.coerceIn(0, palettes.lastIndex)
        values = kept.values
        kept.text?.let(Rgb::parseHex)?.let { text = it }
        kept.background?.let(Rgb::parseHex)?.let { background = it }
    }

    companion object {
        /** How many palettes can stand one below the other. */
        const val MAX_PALETTES = 4

        /** How many colours a custom palette holds at most — as many as fit their hex side by side. */
        const val MAX_CUSTOM = 6

        /** The checker's text colour in a new room: near black, on the room's first base. */
        val DEFAULT_TEXT = Rgb.ofArgb(0xFF111111.toInt())

        private val json = Json { ignoreUnknownKeys = true }
    }
}

@Serializable
private data class Kept(
    val wheel: String = "PAINTER",
    val active: Int = 0,
    val values: Boolean = false,
    val palettes: List<KeptPalette> = emptyList(),
    val text: String? = null,
    val background: String? = null,
)

@Serializable
private data class KeptPalette(
    val name: String,
    val rule: String,
    val base: KeptColour,
    val spread: Float = 0f,
    val custom: List<KeptColour> = emptyList(),
    val chosen: Int = 0,
)

@Serializable
private data class KeptColour(val h: Float, val s: Float, val v: Float) {
    fun colour() = Hsv(normalised(h), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
}

private fun Hsv.kept() = KeptColour(h, s, v)

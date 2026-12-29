package de.creaflect.actiondraw.colour.ui

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedButton
import androidx.compose.material.Slider
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.creaflect.actiondraw.Room
import de.creaflect.actiondraw.colour.ColourRoomState
import de.creaflect.actiondraw.colour.Palette
import de.creaflect.actiondraw.colour.Rgb
import de.creaflect.actiondraw.colour.Rule
import de.creaflect.actiondraw.colour.Swatch
import de.creaflect.actiondraw.colour.Wheel
import de.creaflect.actiondraw.colour.grey
import de.creaflect.actiondraw.colour.harmony
import de.creaflect.actiondraw.colour.lightness
import de.creaflect.actiondraw.ui.Design
import de.creaflect.actiondraw.ui.RoomHeader
import de.creaflect.actiondraw.ui.SelectChip
import de.creaflect.actiondraw.ui.confirmOnEnter
import de.creaflect.actiondraw.ui.pigment
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * The Colour room (ROADMAP M12), everything on one screen at once: on the left the wheel, its
 * sliders and every harmony of the base colour; in the middle the palettes, one below the other,
 * every colour with its hex; on the right the contrast checker and the pairs of the chosen palette.
 * A click on a swatch copies its hex.
 */
@Composable
fun ColourRoomScreen(state: ColourRoomState, onHome: (() -> Unit)? = null) {
    // What was copied is said for a moment, then goes.
    LaunchedEffect(state.notice) {
        if (state.notice != null) {
            delay(NOTICE_MILLIS)
            state.clearNotice()
        }
    }
    Column(Modifier.fillMaxSize()) {
        Header(state, onHome)
        Row(
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.weight(1f).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        ) {
            WheelColumn(state, Modifier.width(WHEEL_COLUMN).fillMaxHeight())
            PalettesColumn(state, Modifier.weight(1f).fillMaxHeight())
            ContrastColumn(state, Modifier.width(CHECKER_COLUMN).fillMaxHeight())
        }
    }
}

private const val NOTICE_MILLIS = 2500L
private val WHEEL_COLUMN = 300.dp
private val CHECKER_COLUMN = 330.dp

@Composable
private fun Header(state: ColourRoomState, onHome: (() -> Unit)?) {
    RoomHeader(
        Room.COLOUR,
        onHome,
        modifier = Modifier.padding(horizontal = 16.dp).testTag("colour-header"),
        title = {
            Text("harmonies and contrast", style = MaterialTheme.typography.body2, color = Design.colors.muted, maxLines = 1)
            state.notice?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.body2,
                    color = Room.COLOUR.pigment.glow,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 320.dp).testTag("colour-notice"),
                )
            }
        },
        actions = {
            Wheel.entries.forEach { wheel ->
                SelectChip(wheel.label, state.wheel == wheel, tag = "colour-wheel-${wheel.name}") { state.useWheel(wheel) }
            }
            SelectChip("Values", state.values, tag = "colour-values") { state.toggleValues() }
        },
    )
}

// ---------------- The wheel, and every harmony ----------------

@Composable
private fun WheelColumn(state: ColourRoomState, modifier: Modifier) {
    val palette = state.palette
    val key = palette.key
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Palette ${palette.name}", style = MaterialTheme.typography.subtitle2, fontWeight = FontWeight.Bold, color = Design.colors.text)
            Text("  ${palette.rule.label} · ${state.wheel.short}", style = MaterialTheme.typography.caption, color = Design.colors.muted, maxLines = 1)
        }
        ColourWheel(state, WHEEL_SIZE, Modifier.align(Alignment.CenterHorizontally))
        Knob("Brightness", key.v, 0f..1f, "${(key.v * 100).roundToInt()} %", "colour-brightness", state::setBrightness, state::settle)
        palette.rule.spread?.let { range ->
            Knob("Spread", palette.spread, range, "${palette.spread.roundToInt()}°", "colour-spread", state::setSpread, state::settle)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(key.toRgb(), 26.dp)
            Text(if (palette.rule == Rule.CUSTOM) "Chosen" else "Base", style = MaterialTheme.typography.caption, color = Design.colors.muted)
            HexField(key.hex, onHex = { state.setKeyHex(it) }, onEnter = { state.setKeyHex(it, short = true) }, tag = "colour-key-hex")
            Flat("Copy", "colour-copy-key") { state.copy(key.toRgb()) }
        }
        if (palette.rule == Rule.CUSTOM) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Flat("+ Colour", "colour-add-colour", enabled = palette.custom.size < ColourRoomState.MAX_CUSTOM) { state.addColour() }
                Flat("− Colour", "colour-remove-colour", enabled = palette.custom.size > 2) { state.removeColour() }
            }
        }
        Text("Every harmony of ${key.hex}", style = MaterialTheme.typography.caption, color = Design.colors.muted)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Rule.entries.forEach { rule -> HarmonyRow(state, palette, rule) }
        }
    }
}

private val WHEEL_SIZE = 210.dp

/** One harmony of the base colour, as it would be: a click takes it for the chosen palette. */
@Composable
private fun HarmonyRow(state: ColourRoomState, palette: Palette, rule: Rule) {
    val chosen = palette.rule == rule
    val swatches: List<Swatch> = when {
        chosen -> state.swatches
        // Into custom, the colours the palette has now become its own.
        rule == Rule.CUSTOM -> state.swatches
        else -> harmony(rule, palette.key, state.wheel)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (chosen) Design.colors.raised else Color.Transparent)
            .clickable { state.setRule(rule) }
            .padding(horizontal = 4.dp)
            .testTag("colour-rule-${rule.name}"),
    ) {
        Text(
            rule.label,
            style = MaterialTheme.typography.caption,
            fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
            color = if (chosen) Room.COLOUR.pigment.glow else Design.colors.textSoft,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(180.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            swatches.forEach { sw -> Chip(shownOf(state, sw.colour.toRgb()), 16.dp) }
        }
    }
}

// ---------------- The palettes ----------------

@Composable
private fun PalettesColumn(state: ColourRoomState, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        state.palettes.forEachIndexed { i, palette -> PaletteCard(state, i, palette) }
        OutlinedButton(
            onClick = { state.addPalette() },
            enabled = state.canAddPalette,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            modifier = Modifier.testTag("colour-add-palette"),
        ) {
            Text(if (state.canAddPalette) "+ Add a palette" else "Four palettes: take one away for another", style = MaterialTheme.typography.body2)
        }
    }
}

/** A palette: its letter and harmony, its colours with their hex, RGB and value. Clicked, the wheel works on it. */
@Composable
private fun PaletteCard(state: ColourRoomState, index: Int, palette: Palette) {
    val chosen = index == state.active
    val pigment = Room.COLOUR.pigment
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (chosen) Design.colors.raised else Design.colors.board)
            .border(if (chosen) 2.dp else 1.dp, if (chosen) pigment.glow else Design.colors.line, RoundedCornerShape(8.dp))
            .clickable { state.choose(index) }
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("colour-palette-$index"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Palette ${palette.name}", style = MaterialTheme.typography.subtitle2, fontWeight = FontWeight.Bold, color = if (chosen) pigment.glow else Design.colors.text)
            val spread = palette.rule.spread?.let { " · ${palette.spread.roundToInt()}°" } ?: ""
            Text("  ${palette.rule.label}$spread", style = MaterialTheme.typography.caption, color = Design.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Flat("Copy all", "colour-copy-palette-$index") { state.copyPalette(index) }
            if (state.palettes.size > 1) Flat("Remove", "colour-remove-palette-$index") { state.removePalette(index) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            palette.swatches(state.wheel).forEachIndexed { j, sw -> SwatchTile(state, sw, "colour-swatch-$index-$j", Modifier.weight(1f)) }
        }
    }
}

/**
 * A colour of a palette: the colour — as its grey, with *Values* on — and under it its hex, its
 * channels and its lightness. A click copies the hex; the context menu copies it as CSS too, or
 * puts it into the checker.
 */
@Composable
private fun SwatchTile(state: ColourRoomState, swatch: Swatch, tag: String, modifier: Modifier) {
    val rgb = swatch.colour.toRgb()
    Box(modifier) {
        ContextMenuArea(
            items = {
                listOf(
                    ContextMenuItem("Copy ${rgb.hex}") { state.copy(rgb) },
                    ContextMenuItem("Copy ${rgb.css}") { state.copyRgb(rgb) },
                    ContextMenuItem("Check it as text") { state.useAsText(rgb) },
                    ContextMenuItem("Check it as background") { state.useAsBackground(rgb) },
                )
            },
        ) {
            Column(Modifier.fillMaxWidth().clickable { state.copy(rgb) }.testTag(tag)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(shownOf(state, rgb).argb))
                        .border(1.dp, Design.colors.line, RoundedCornerShape(4.dp)),
                ) {
                    if (swatch.base) {
                        val dot = if (shownOf(state, rgb).lightness() > 62) Color(0xFF1E1A16) else Color.White
                        Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(7.dp).clip(CircleShape).background(dot))
                    }
                }
                Text(rgb.hex, style = MaterialTheme.typography.body2.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp), color = Design.colors.text, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
                Text(rgb.channels, style = MaterialTheme.typography.caption.copy(fontSize = 10.sp), color = Design.colors.muted, maxLines = 1)
                Text("L* ${rgb.lightness().roundToInt()}", style = MaterialTheme.typography.caption.copy(fontSize = 10.sp), color = Design.colors.muted, maxLines = 1)
            }
        }
    }
}

// ---------------- Small parts ----------------

/** [rgb] as the room shows it: itself, or with *Values* on the grey of its lightness. */
internal fun shownOf(state: ColourRoomState, rgb: Rgb): Rgb = if (state.values) rgb.grey() else rgb

/** A square of [rgb], [size] across. */
@Composable
internal fun Chip(rgb: Rgb, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(RoundedCornerShape(3.dp)).background(Color(rgb.argb)).border(1.dp, Design.colors.line, RoundedCornerShape(3.dp)))
}

/** A slider with its name and its value as text; [onDone] when the slide ends. */
@Composable
private fun Knob(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    shown: String,
    tag: String,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(30.dp)) {
        Text(label, style = MaterialTheme.typography.caption, color = Design.colors.muted, modifier = Modifier.width(70.dp))
        Slider(value = value, onValueChange = onChange, valueRange = range, onValueChangeFinished = onDone, modifier = Modifier.weight(1f).testTag(tag))
        Text(shown, style = MaterialTheme.typography.caption, color = Design.colors.text, modifier = Modifier.width(44.dp).padding(start = 6.dp))
    }
}

/**
 * A hex typed or pasted: applied as soon as it is a whole `#RRGGBB`, the short `#RGB` on Enter.
 * The field follows [hex] when the colour changes elsewhere, and leaves what is being typed alone.
 */
@Composable
internal fun HexField(hex: String, onHex: (String) -> Boolean, onEnter: (String) -> Boolean, tag: String) {
    var text by remember { mutableStateOf(hex) }
    LaunchedEffect(hex) {
        if (Rgb.parseHex(text)?.hex != hex) text = hex
    }
    BasicTextField(
        value = text,
        onValueChange = { typed ->
            text = typed.take(9)
            onHex(text)
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.body2.copy(fontFamily = FontFamily.Monospace, color = Design.colors.text),
        cursorBrush = SolidColor(Design.colors.text),
        modifier = Modifier
            .width(96.dp)
            .border(1.dp, Design.colors.line, RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp)
            .confirmOnEnter { onEnter(text) }
            .testTag(tag),
    )
}

/** A quiet text button. */
@Composable
internal fun Flat(label: String, tag: String, enabled: Boolean = true, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        modifier = Modifier.height(28.dp).testTag(tag),
    ) {
        Text(label, style = MaterialTheme.typography.body2, maxLines = 1)
    }
}

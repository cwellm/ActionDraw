package de.creaflect.actiondraw.colour.ui

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.Divider
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedButton
import androidx.compose.material.Slider
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import de.creaflect.actiondraw.Room
import de.creaflect.actiondraw.colour.ColourRoomState
import de.creaflect.actiondraw.colour.MaskShape
import de.creaflect.actiondraw.colour.Palette
import de.creaflect.actiondraw.colour.PaletteFormat
import de.creaflect.actiondraw.colour.Rgb
import de.creaflect.actiondraw.colour.Rule
import de.creaflect.actiondraw.colour.Swatch
import de.creaflect.actiondraw.colour.View
import de.creaflect.actiondraw.colour.Wheel
import de.creaflect.actiondraw.colour.harmony
import de.creaflect.actiondraw.colour.lightness
import de.creaflect.actiondraw.ui.Design
import de.creaflect.actiondraw.ui.RoomHeader
import de.creaflect.actiondraw.ui.SelectChip
import de.creaflect.actiondraw.ui.confirmOnEnter
import de.creaflect.actiondraw.ui.pigment
import kotlinx.coroutines.delay
import java.awt.Cursor
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * The Colour room (ROADMAP M12), everything on one screen at once: on the left the wheel, its
 * sliders and every harmony of the base colour; in the middle the palettes, one below the other,
 * every colour with its hex; on the right, past a divider that moves, the contrast checker and the
 * pairs of the chosen palette. A click on a swatch copies its hex; Space makes a new palette.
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
    Column(
        Modifier
            .fillMaxSize()
            // Space here, before any button that holds the focus takes it as a click (the
            // desktop's buttons do), and never while a field is being typed in.
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Spacebar && !state.typing) {
                    if (event.type == KeyEventType.KeyDown) state.generate()
                    true
                } else {
                    false
                }
            },
    ) {
        Header(state, onHome)
        Row(Modifier.weight(1f).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
            WheelColumn(state, Modifier.width(WHEEL_COLUMN).fillMaxHeight())
            Spacer(Modifier.width(20.dp))
            PalettesColumn(state, Modifier.weight(1f).fillMaxHeight())
            ColumnDivider(state)
            ContrastColumn(state, Modifier.width(state.checkerWidth.dp).fillMaxHeight())
        }
    }
}

private const val NOTICE_MILLIS = 2500L
private val WHEEL_COLUMN = 300.dp

@Composable
private fun Header(state: ColourRoomState, onHome: (() -> Unit)?) {
    RoomHeader(
        Room.COLOUR,
        onHome,
        modifier = Modifier.padding(horizontal = 16.dp).testTag("colour-header"),
        title = {
            val notice = state.notice
            if (notice == null) {
                Text("harmonies and contrast", style = MaterialTheme.typography.body2, color = Design.colors.muted, maxLines = 1)
            } else {
                Text(
                    notice,
                    style = MaterialTheme.typography.body2,
                    color = Room.COLOUR.pigment.glow,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 230.dp).testTag("colour-notice"),
                )
            }
        },
        actions = {
            Wheel.entries.forEach { wheel ->
                SelectChip(wheel.label, state.wheel == wheel, tag = "colour-wheel-${wheel.name}") { state.useWheel(wheel) }
            }
            ViewMenu(state)
            OutlinedButton(onClick = { state.generate() }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), modifier = Modifier.testTag("colour-generate")) {
                Text("Generate", style = MaterialTheme.typography.body2)
            }
            SaveMenu(state, index = null, label = "Save all ▾", tag = "colour-save-all")
        },
    )
}

/** How the room shows its colours: as they are, as values, as a colour-blind viewer sees them. */
@Composable
private fun ViewMenu(state: ColourRoomState) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), modifier = Modifier.testTag("colour-view")) {
            Text("View: ${state.view.label} ▾", style = MaterialTheme.typography.body2, maxLines = 1)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            View.entries.forEach { view ->
                DropdownMenuItem(onClick = { state.useView(view); if (!view.graded) open = false }, modifier = Modifier.testTag("colour-view-${view.name}")) {
                    Text((if (view == state.view) "• " else "   ") + view.label, style = MaterialTheme.typography.body2)
                }
            }
            if (state.view.graded) {
                // Steps, not a slider: a menu measures what is in it, and a slider will not be measured so.
                Text("Severity", style = MaterialTheme.typography.caption, color = Design.colors.muted, modifier = Modifier.padding(horizontal = 16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).testTag("colour-severity")) {
                    listOf(0.2f, 0.4f, 0.6f, 0.8f, 1f).forEach { step ->
                        Tab("${(step * 100).roundToInt()} %", abs(state.severity - step) < 0.01f, "colour-severity-${(step * 100).roundToInt()}") {
                            state.useSeverity(step)
                            state.settle()
                        }
                    }
                }
            }
        }
    }
}

/** Saving palette [index] — every palette, when null — as any of the formats. */
@Composable
private fun SaveMenu(state: ColourRoomState, index: Int?, label: String, tag: String) {
    var open by remember { mutableStateOf(false) }
    Box {
        Flat(label, tag) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            PaletteFormat.entries.forEach { format ->
                DropdownMenuItem(onClick = { open = false; state.export(format, index) }, modifier = Modifier.testTag("$tag-${format.name}")) {
                    Text("As ${format.label}…", style = MaterialTheme.typography.body2)
                }
            }
        }
    }
}

// ---------------- The wheel, and every harmony ----------------

@Composable
private fun WheelColumn(state: ColourRoomState, modifier: Modifier) {
    val palette = state.palette
    val key = palette.key
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Palette ${palette.name}", style = MaterialTheme.typography.subtitle2, fontWeight = FontWeight.Bold, color = Design.colors.text)
            Text("  ${palette.rule.label} · ${state.wheel.short}", style = MaterialTheme.typography.caption, color = Design.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        ColourWheel(state, WHEEL_SIZE, Modifier.align(Alignment.CenterHorizontally))
        Knob("Brightness", key.v, 0f..1f, "${(key.v * 100).roundToInt()} %", "colour-brightness", state::setBrightness, state::settle)
        palette.rule.spread?.let { range ->
            Knob("Spread", palette.spread, range, "${palette.spread.roundToInt()}°", "colour-spread", state::setSpread, state::settle)
        }
        palette.rule.steps?.let { range ->
            Knob("Steps", palette.steps.toFloat(), range.first.toFloat()..range.last.toFloat(), "${palette.steps}", "colour-steps", { state.setSteps(it.roundToInt()) }, state::settle)
        }
        if (palette.rule == Rule.GRADIENT) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip(state.shown(key.toRgb()), 22.dp)
                HexField(key.hex, onHex = { state.setKeyHex(it) }, onEnter = { state.setKeyHex(it, short = true) }, tag = "colour-key-hex", onFocus = { state.typing = it })
                Text("to", style = MaterialTheme.typography.caption, color = Design.colors.muted)
                val end = palette.endOn(state.wheel)
                Chip(state.shown(end.toRgb()), 22.dp)
                HexField(end.hex, onHex = { state.setEndHex(it) }, onEnter = { state.setEndHex(it, short = true) }, tag = "colour-end-hex", onFocus = { state.typing = it })
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(state.shown(key.toRgb()), 22.dp)
                Text(if (palette.rule == Rule.CUSTOM) "Chosen" else "Base", style = MaterialTheme.typography.caption, color = Design.colors.muted)
                HexField(key.hex, onHex = { state.setKeyHex(it) }, onEnter = { state.setKeyHex(it, short = true) }, tag = "colour-key-hex", onFocus = { state.typing = it })
                Flat("Copy", "colour-copy-key") { state.copy(key.toRgb()) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (palette.rule.hues) Toggle("Even lightness", palette.even, "colour-even") { state.toggleEven() }
            Toggle("Gamut mask", state.mask != null, "colour-mask") { state.toggleMask() }
        }
        state.mask?.let { mask ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                MaskShape.entries.forEach { shape -> Tab(shape.label, mask.shape == shape, "colour-mask-${shape.name}") { state.useMaskShape(shape) } }
                Spacer(Modifier.weight(1f))
                Flat("Palette of it", "colour-mask-palette", enabled = state.canAddPalette) { state.paletteFromMask() }
            }
        }
        if (palette.rule == Rule.CUSTOM) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Toggle("Lock together", palette.linked, "colour-linked") { state.toggleLinked() }
                Spacer(Modifier.weight(1f))
                Flat("+ Colour", "colour-add-colour", enabled = palette.custom.size < ColourRoomState.MAX_CUSTOM) { state.addColour() }
                Flat("− Colour", "colour-remove-colour", enabled = palette.custom.size > 2) { state.removeColour() }
            }
        }
        Text("Every harmony of ${key.hex}", style = MaterialTheme.typography.caption, color = Design.colors.muted)
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Rule.entries.forEach { rule -> HarmonyRow(state, palette, rule) }
        }
    }
}

private val WHEEL_SIZE = 186.dp

/** One harmony of the base colour, as it would be: a click takes it for the chosen palette. */
@Composable
private fun HarmonyRow(state: ColourRoomState, palette: Palette, rule: Rule) {
    val chosen = palette.rule == rule
    val swatches: List<Swatch> = when {
        chosen -> state.swatches
        // Into custom, the colours the palette has now become its own.
        rule == Rule.CUSTOM -> state.swatches
        else -> harmony(rule, palette.key, state.wheel, even = palette.even)
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val room = maxWidth - LABEL_WIDTH - 8.dp
        val chip = min(13.dp, room / swatches.size.coerceAtLeast(1) - 2.dp)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(17.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (chosen) Design.colors.raised else Color.Transparent)
                .clickable { state.setRule(rule) }
                .padding(horizontal = 4.dp)
                .testTag("colour-rule-${rule.name}"),
        ) {
            Text(
                rule.label,
                style = MaterialTheme.typography.caption.copy(fontSize = 11.sp),
                fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
                color = if (chosen) Room.COLOUR.pigment.glow else Design.colors.textSoft,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(LABEL_WIDTH),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                swatches.forEach { sw -> Chip(state.shown(sw.colour.toRgb()), chip) }
            }
        }
    }
}

private val LABEL_WIDTH = 176.dp

// ---------------- The palettes ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PalettesColumn(state: ColourRoomState, modifier: Modifier) {
    var pasting by remember { mutableStateOf(false) }
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        state.palettes.forEachIndexed { i, palette -> PaletteCard(state, i, palette) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = { state.addPalette() },
                enabled = state.canAddPalette,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                modifier = Modifier.testTag("colour-add-palette"),
            ) {
                Text(if (state.canAddPalette) "+ Add a palette" else "Eight palettes: take one away for another", style = MaterialTheme.typography.body2)
            }
            OutlinedButton(
                onClick = { pasting = !pasting },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                modifier = Modifier.testTag("colour-from-hex"),
            ) {
                Text("From hex codes…", style = MaterialTheme.typography.body2)
            }
            OutlinedButton(
                onClick = { state.chooseAPicture() },
                enabled = state.canAddPalette,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                modifier = Modifier.testTag("colour-from-picture"),
            ) {
                Text("From a picture…", style = MaterialTheme.typography.body2)
            }
            Flat("↶ Undo", "colour-undo", enabled = state.canUndo) { state.undo() }
            Flat("↷ Redo", "colour-redo", enabled = state.canRedo) { state.redo() }
        }
        if (pasting) HexList(state, onDone = { pasting = false })
        Workbench(state)
    }
}

/** A field to paste hex codes into — from any text — and make a palette of them. */
@Composable
private fun HexList(state: ColourRoomState, onDone: () -> Unit) {
    var text by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Paste hex codes, from any text: #3A6EA6, 3a6ea6, #36A …", style = MaterialTheme.typography.caption, color = Design.colors.muted)
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            textStyle = MaterialTheme.typography.body2.copy(fontFamily = FontFamily.Monospace, color = Design.colors.text),
            cursorBrush = SolidColor(Design.colors.text),
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .border(1.dp, Design.colors.line, RoundedCornerShape(4.dp))
                .padding(8.dp)
                .onFocusChanged { state.typing = it.isFocused }
                .testTag("colour-hex-list"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Flat("Make a palette", "colour-hex-list-make") {
                if (state.paletteFrom(text)) {
                    state.typing = false
                    onDone()
                }
            }
            Flat("Cancel", "colour-hex-list-cancel") {
                state.typing = false
                onDone()
            }
        }
    }
}

/**
 * A palette: its letter and harmony, its colours with their hex, RGB and value, and — for the one
 * the wheel works on — the sliders that change it whole. Clicked, the wheel works on it; folded,
 * it is one strip; dragged at its bottom edge, its swatches grow taller.
 */
@Composable
private fun PaletteCard(state: ColourRoomState, index: Int, palette: Palette) {
    val chosen = index == state.active
    val pigment = Room.COLOUR.pigment
    val swatches = palette.swatches(state.wheel)
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (chosen) Design.colors.raised else Design.colors.board)
            .border(if (chosen) 2.dp else 1.dp, if (chosen) pigment.glow else Design.colors.line, RoundedCornerShape(8.dp))
            .clickable { state.choose(index) }
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = if (palette.folded) 6.dp else 0.dp)
            .testTag("colour-palette-$index"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Flat(if (palette.folded) "▸" else "▾", "colour-fold-$index") { state.toggleFolded(index) }
            Text("Palette ${palette.name}", style = MaterialTheme.typography.subtitle2, fontWeight = FontWeight.Bold, color = if (chosen) pigment.glow else Design.colors.text)
            if (palette.folded) {
                Spacer(Modifier.width(10.dp))
                Row(Modifier.weight(1f).height(18.dp).clip(RoundedCornerShape(3.dp)).testTag("colour-strip-$index")) {
                    swatches.forEach { sw -> Box(Modifier.weight(1f).fillMaxHeight().background(Color(state.shown(sw.colour.toRgb()).argb))) }
                }
                Spacer(Modifier.width(6.dp))
            } else {
                val detail = palette.rule.spread?.let { " · ${palette.spread.roundToInt()}°" } ?: palette.rule.steps?.let { " · ${palette.steps} steps" } ?: ""
                val even = if (palette.even && palette.rule.hues) " · even" else ""
                Text("  ${palette.rule.label}$detail$even", style = MaterialTheme.typography.caption, color = Design.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
            Flat("Copy all", "colour-copy-palette-$index") { state.copyPalette(index) }
            PaletteMenu(state, index, palette)
        }
        if (!palette.folded) {
            if (palette.rule == Rule.CUSTOM && palette.points.size == palette.custom.size) {
                state.gridOf(palette)?.let { grid -> PictureMarkers(state, index, palette, grid) }
            }
            Tiles(state, index, palette, swatches, keeps = chosen && palette.rule == Rule.CUSTOM)
            if (chosen) Adjust(state, index)
            GrowHandle(state, index)
        }
    }
}

/** The palette's colours as tiles, as many to a row as fit, in even rows. */
@Composable
private fun Tiles(state: ColourRoomState, index: Int, palette: Palette, swatches: List<Swatch>, keeps: Boolean) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fit = ((maxWidth + TILE_GAP) / (MIN_TILE + TILE_GAP)).toInt().coerceAtLeast(1)
        val rows = ceil(swatches.size / fit.toFloat()).toInt().coerceAtLeast(1)
        val perRow = ceil(swatches.size / rows.toFloat()).toInt().coerceAtLeast(1)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            swatches.withIndex().chunked(perRow).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(TILE_GAP)) {
                    row.forEach { (j, sw) ->
                        SwatchTile(state, sw, palette.height.dp, "colour-swatch-$index-$j", Modifier.weight(1f), keep = if (keeps) j in palette.keep else null) {
                            state.toggleKeep(j)
                        }
                    }
                    repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private val MIN_TILE = 64.dp
private val TILE_GAP = 6.dp

/**
 * A colour of a palette: the colour — as the room's view shows it — and under it its hex, its
 * channels and its lightness. A click copies the hex; the context menu copies it as CSS too, or
 * puts it into the checker. In the chosen custom palette a ring in its corner keeps it when a new
 * palette is generated ([keep] true or false; null: no ring).
 */
@Composable
private fun SwatchTile(state: ColourRoomState, swatch: Swatch, height: Dp, tag: String, modifier: Modifier, keep: Boolean?, onKeep: () -> Unit) {
    val rgb = swatch.colour.toRgb()
    val shown = state.shown(rgb)
    val mark = if (shown.lightness() > 62) Color(0xFF1E1A16) else Color.White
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
                        .height(height)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(shown.argb))
                        .border(1.dp, Design.colors.line, RoundedCornerShape(4.dp)),
                ) {
                    if (swatch.base) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(7.dp).clip(CircleShape).background(mark))
                    if (keep != null) {
                        Box(
                            Modifier
                                .align(Alignment.TopStart)
                                .padding(3.dp)
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(if (keep) mark else Color.Transparent)
                                .border(1.5.dp, mark, CircleShape)
                                .clickable(onClick = onKeep)
                                .semantics { contentDescription = if (keep) "Kept when generating" else "Keep when generating" }
                                .testTag("$tag-keep"),
                        )
                    }
                }
                Text(rgb.hex, style = MaterialTheme.typography.body2.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp), color = Design.colors.text, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
                Text(rgb.channels, style = MaterialTheme.typography.caption.copy(fontSize = 10.sp), color = Design.colors.muted, maxLines = 1)
                Text("L* ${rgb.lightness().roundToInt()}", style = MaterialTheme.typography.caption.copy(fontSize = 10.sp), color = Design.colors.muted, maxLines = 1)
            }
        }
    }
}

/** A palette's menu: a copy of it, folding, saving it as a file, pinning it to a board, taking it away. */
@Composable
private fun PaletteMenu(state: ColourRoomState, index: Int, palette: Palette) {
    var open by remember { mutableStateOf(false) }
    Box {
        Flat("⋯", "colour-menu-$index") { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(onClick = { open = false; state.duplicate(index) }, enabled = state.canAddPalette, modifier = Modifier.testTag("colour-menu-duplicate-$index")) {
                Text("Duplicate", style = MaterialTheme.typography.body2)
            }
            DropdownMenuItem(onClick = { open = false; state.toggleFolded(index) }, modifier = Modifier.testTag("colour-menu-fold-$index")) {
                Text(if (palette.folded) "Unfold" else "Fold to a strip", style = MaterialTheme.typography.body2)
            }
            DropdownMenuItem(onClick = { open = false; state.keepInLibrary(index) }, modifier = Modifier.testTag("colour-menu-library-$index")) {
                Text("Keep in the library", style = MaterialTheme.typography.body2)
            }
            Divider()
            PaletteFormat.entries.forEach { format ->
                DropdownMenuItem(onClick = { open = false; state.export(format, index) }, modifier = Modifier.testTag("colour-menu-save-${format.name}-$index")) {
                    Text("Save as ${format.label}…", style = MaterialTheme.typography.body2)
                }
            }
            val boards = remember(open) { if (open) state.boards() else emptyList() }
            if (boards.isNotEmpty()) {
                Divider()
                boards.take(8).forEachIndexed { b, board ->
                    DropdownMenuItem(onClick = { open = false; state.pinTo(index, board.dir) }, modifier = Modifier.testTag("colour-menu-board-$b-$index")) {
                        Text("Onto the board “${board.name}”", style = MaterialTheme.typography.body2)
                    }
                }
            }
            Divider()
            DropdownMenuItem(onClick = { open = false; state.removePalette(index) }, enabled = state.palettes.size > 1, modifier = Modifier.testTag("colour-menu-remove-$index")) {
                Text("Remove", style = MaterialTheme.typography.body2)
            }
        }
    }
}

/**
 * The whole of the chosen palette at once: turned round the wheel, more or less saturated, lighter
 * or darker, warmer or cooler. Each slider rests in the middle; a slide changes the palette from
 * where it was, and on letting go the change is kept and the slider comes back to the middle.
 */
@Composable
private fun Adjust(state: ColourRoomState, index: Int) {
    var turn by remember(index) { mutableFloatStateOf(0f) }
    var saturation by remember(index) { mutableFloatStateOf(0f) }
    var brightness by remember(index) { mutableFloatStateOf(0f) }
    var warmth by remember(index) { mutableFloatStateOf(0f) }
    fun changed() = state.adjust(turn, saturation, brightness, warmth)
    fun done() {
        state.endAdjust()
        turn = 0f
        saturation = 0f
        brightness = 0f
        warmth = 0f
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("colour-adjust")) {
        Slide("Turn", turn, -180f..180f, "colour-adjust-turn", Modifier.weight(1f), { turn = it; changed() }, ::done)
        Slide("Saturation", saturation, -1f..1f, "colour-adjust-saturation", Modifier.weight(1f), { saturation = it; changed() }, ::done)
        Slide("Brightness", brightness, -1f..1f, "colour-adjust-brightness", Modifier.weight(1f), { brightness = it; changed() }, ::done)
        Slide("Cool – warm", warmth, -1f..1f, "colour-adjust-warmth", Modifier.weight(1f), { warmth = it; changed() }, ::done)
    }
}

@Composable
private fun Slide(label: String, value: Float, range: ClosedFloatingPointRange<Float>, tag: String, modifier: Modifier, onChange: (Float) -> Unit, onDone: () -> Unit) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.caption.copy(fontSize = 10.sp), color = Design.colors.muted, maxLines = 1)
        Slider(value = value, onValueChange = onChange, valueRange = range, onValueChangeFinished = onDone, modifier = Modifier.height(22.dp).testTag(tag))
    }
}

/** The palette's bottom edge: drawn down, its swatches grow taller; drawn up, shorter. */
@Composable
private fun GrowHandle(state: ColourRoomState, index: Int) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(12.dp)
            .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.S_RESIZE_CURSOR)))
            .pointerInput(state, index) {
                detectDragGestures(onDragEnd = { state.settle() }) { change, amount ->
                    change.consume()
                    state.palettes.getOrNull(index)?.let { state.setHeight(index, it.height + amount.y.toDp().value) }
                }
            }
            .semantics { contentDescription = "Drag to make the swatches taller" }
            .testTag("colour-grow-$index"),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.width(36.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Design.colors.line))
    }
}

/** Between the palettes and the checker: drawn sideways, the checker's column narrows or widens. */
@Composable
private fun ColumnDivider(state: ColourRoomState) {
    Box(
        Modifier
            .width(20.dp)
            .fillMaxHeight()
            .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR)))
            .pointerInput(state) {
                detectDragGestures(onDragEnd = { state.settle() }) { change, amount ->
                    change.consume()
                    state.resizeChecker(state.checkerWidth - amount.x.toDp().value)
                }
            }
            .semantics { contentDescription = "Drag to widen the checker" }
            .testTag("colour-divider"),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.width(1.dp).fillMaxHeight().background(Design.colors.line))
    }
}

// ---------------- Small parts ----------------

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
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(28.dp)) {
        Text(label, style = MaterialTheme.typography.caption, color = Design.colors.muted, modifier = Modifier.width(70.dp))
        Slider(value = value, onValueChange = onChange, valueRange = range, onValueChangeFinished = onDone, modifier = Modifier.weight(1f).testTag(tag))
        Text(shown, style = MaterialTheme.typography.caption, color = Design.colors.text, modifier = Modifier.width(44.dp).padding(start = 6.dp))
    }
}

/** A small switch: a box ticked or not, and its label; the whole row clicks. */
@Composable
internal fun Toggle(label: String, on: Boolean, tag: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.height(24.dp).clip(RoundedCornerShape(4.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp).testTag(tag),
    ) {
        val glow = Room.COLOUR.pigment.glow
        Box(Modifier.size(12.dp).clip(RoundedCornerShape(2.dp)).background(if (on) glow else Color.Transparent).border(1.5.dp, if (on) glow else Design.colors.muted, RoundedCornerShape(2.dp)))
        Text(label, style = MaterialTheme.typography.caption, color = if (on) Design.colors.text else Design.colors.textSoft, maxLines = 1)
    }
}

/**
 * A hex typed or pasted: applied as soon as it is a whole `#RRGGBB`, the short `#RGB` on Enter.
 * The field follows [hex] when the colour changes elsewhere, and leaves what is being typed alone;
 * [onFocus] says when it has the keyboard.
 */
@Composable
internal fun HexField(hex: String, onHex: (String) -> Boolean, onEnter: (String) -> Boolean, tag: String, onFocus: (Boolean) -> Unit = {}) {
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
            .width(88.dp)
            .border(1.dp, Design.colors.line, RoundedCornerShape(4.dp))
            .padding(horizontal = 7.dp, vertical = 4.dp)
            .onFocusChanged { onFocus(it.isFocused) }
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
        // As wide as its label: Material's 64 dp least width made "▾" and "⋯" as wide as words.
        modifier = Modifier.height(28.dp).widthIn(min = 28.dp).testTag(tag),
    ) {
        Text(label, style = MaterialTheme.typography.body2, maxLines = 1)
    }
}

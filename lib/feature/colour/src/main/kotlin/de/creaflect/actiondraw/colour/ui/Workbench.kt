package de.creaflect.actiondraw.colour.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.creaflect.actiondraw.Room
import de.creaflect.actiondraw.colour.ColourRoomState
import de.creaflect.actiondraw.colour.Palette
import de.creaflect.actiondraw.colour.Pigments
import de.creaflect.actiondraw.colour.PixelGrid
import de.creaflect.actiondraw.colour.Proportion
import de.creaflect.actiondraw.colour.Rgb
import de.creaflect.actiondraw.colour.Tool
import de.creaflect.actiondraw.colour.lightness
import de.creaflect.actiondraw.colour.limitedMixes
import de.creaflect.actiondraw.colour.proportions
import de.creaflect.actiondraw.colour.sceneRoles
import de.creaflect.actiondraw.colour.variations
import de.creaflect.actiondraw.ui.Design
import de.creaflect.actiondraw.ui.pigment
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The workbench, under the palettes: one tool at a time, chosen from a row of tabs — mixing as
 * light and as paint, a colour's variations, the palette in proportion, one colour on many grounds,
 * the palette on a picture, a ramp to set contrast ratios, a limited palette, the library. Each
 * works on the chosen palette, and most can make a palette of what they show.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Workbench(state: ColourRoomState) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Design.colors.board)
            .border(1.dp, Design.colors.line, RoundedCornerShape(8.dp))
            .padding(12.dp)
            .testTag("colour-workbench"),
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Tool.entries.forEach { tool -> Tab(tool.label, state.tool == tool, "colour-tool-${tool.name}") { state.useTool(tool) } }
        }
        when (state.tool) {
            Tool.MIXING -> Mixing(state)
            Tool.VARIATIONS -> Variations(state)
            Tool.PROPORTIONS -> Proportions(state)
            Tool.SIMULTANEOUS -> Simultaneous(state)
            Tool.PICTURE -> OnAPicture(state)
            Tool.RAMP -> Ramp(state)
            Tool.LIMITED -> Limited(state)
            Tool.LIBRARY -> Library(state)
        }
    }
}

/** A small tab: lit in the room's pigment when chosen. */
@Composable
internal fun Tab(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    val glow = Room.COLOUR.pigment.glow
    Box(
        Modifier
            .height(24.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) glow else Color.Transparent)
            .border(1.dp, if (selected) glow else Design.colors.line, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.caption, color = if (selected) Design.colors.onGlow else Design.colors.textSoft, maxLines = 1)
    }
}

@Composable
private fun Caption(text: String) = Text(text, style = MaterialTheme.typography.caption, color = Design.colors.muted)

/** A row of colours, each [size] across: a click does [onClick] with it. */
@Composable
private fun Strip(state: ColourRoomState, colours: List<Rgb>, tag: String, size: Int = 26, onClick: (Rgb) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        colours.forEachIndexed { i, c ->
            Chip(state.shown(c), size.dp, Modifier.clickable { onClick(c) }.semantics { contentDescription = c.hex }.testTag("$tag-$i"))
        }
    }
}

// ---------------- Mixing ----------------

/** Two colours mixed in steps, as light mixes and as paint mixes: blue and yellow make grey in one and green in the other. */
@Composable
private fun Mixing(state: ColourRoomState) {
    val (from, to) = state.mixEnds
    val (light, paint) = state.mixes()
    val picks = state.swatches.map { it.colour.toRgb() }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Caption("From ${from.hex} to ${to.hex} — the chosen palette's first and last, unless picked here:")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("From", style = MaterialTheme.typography.caption, color = Design.colors.textSoft, modifier = Modifier.width(36.dp))
            Strip(state, picks, "colour-mix-from", size = 18) { state.useMixFrom(it) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("To", style = MaterialTheme.typography.caption, color = Design.colors.textSoft, modifier = Modifier.width(36.dp))
            Strip(state, picks, "colour-mix-to", size = 18) { state.useMixTo(it) }
        }
        Text("As light mixes (RGB)", style = MaterialTheme.typography.caption, color = Design.colors.textSoft)
        Strip(state, light, "colour-mix-light") { state.copy(it) }
        Text("As paint mixes (Kubelka–Munk, after spectral.js)", style = MaterialTheme.typography.caption, color = Design.colors.textSoft)
        Strip(state, paint, "colour-mix-paint") { state.copy(it) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Flat("Palette of the paint mix", "colour-mix-palette", enabled = state.canAddPalette) { state.paletteFromMixes() }
            if (state.mixFrom != null || state.mixTo != null) {
                Flat("The palette's ends again", "colour-mix-reset") {
                    state.useMixFrom(null)
                    state.useMixTo(null)
                }
            }
        }
    }
}

// ---------------- Variations ----------------

/** The key colour's shades, tints, tones, neighbours, cooler and warmer: a click makes one the key colour. */
@Composable
private fun Variations(state: ColourRoomState) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Caption("Of ${state.palette.key.hex} — a click makes one the ${if (state.palette.rule == de.creaflect.actiondraw.colour.Rule.CUSTOM) "chosen colour" else "base"}")
        variations(state.palette.key, state.wheel).forEachIndexed { r, (label, colours) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.caption, color = Design.colors.textSoft, modifier = Modifier.width(110.dp))
                Strip(state, colours.map { it.toRgb() }, "colour-variation-$r", size = 22) { picked -> state.useAsKey(picked.toHsv()) }
            }
        }
    }
}

// ---------------- Proportions ----------------

/** The chosen palette as areas in proportion: by 60/30/10, evenly, or by Itten's contrast of extension. */
@Composable
private fun Proportions(state: ColourRoomState) {
    val colours = state.swatches.map { it.colour }
    val shares = proportions(colours, state.proportion, state.proportionLead)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Proportion.entries.forEach { p -> Tab(p.label, state.proportion == p, "colour-proportion-${p.name}") { state.useProportion(p) } }
        }
        Caption(
            when (state.proportion) {
                Proportion.RULE -> "60 to the leading colour, 30 to the next, 10 shared by the rest — a click on a colour makes it lead"
                Proportion.EVEN -> "Every colour the same room"
                Proportion.ITTEN -> "Room in inverse proportion to Goethe's light values: violet three times yellow's"
            },
        )
        Row(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(4.dp)).testTag("colour-proportion-bar")) {
            colours.forEachIndexed { i, c ->
                val share = shares.getOrElse(i) { 0f }
                if (share > 0f) {
                    Box(
                        Modifier
                            .weight(share)
                            .fillMaxHeight()
                            .background(Color(state.shown(c.toRgb()).argb))
                            .clickable { state.leadWith(i) }
                            .testTag("colour-proportion-$i"),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (share >= 0.08f) {
                            Text("${(share * 100).roundToInt()}", fontSize = 10.sp, color = if (c.toRgb().lightness() > 60) Color(0xFF1E1A16) else Color.White)
                        }
                    }
                }
            }
        }
    }
}

// ---------------- Simultaneous contrast ----------------

/** One colour on every other colour of the palette, and on grey: the same colour, looking different on each ground. */
@Composable
private fun Simultaneous(state: ColourRoomState) {
    val key = state.palette.key.toRgb()
    val grounds = (state.swatches.map { it.colour.toRgb() }.filter { it.hex != key.hex } + listOf(Rgb(0.5f, 0.5f, 0.5f))).take(6)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Caption("${key.hex} on each ground — the same colour throughout (Chevreul, Albers)")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            grounds.forEachIndexed { i, g ->
                Box(
                    Modifier.size(width = 58.dp, height = 48.dp).clip(RoundedCornerShape(4.dp)).background(Color(state.shown(g).argb)).testTag("colour-ground-$i"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(18.dp).background(Color(state.shown(key).argb)))
                }
            }
        }
    }
}

// ---------------- On a picture ----------------

/** A small landscape painted in the chosen palette: the lightest colour the sky, the darkest the darks, the most colourful the accent. */
@Composable
private fun OnAPicture(state: ColourRoomState) {
    val roles = sceneRoles(state.swatches.map { state.shown(it.colour.toRgb()) })
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Caption("The palette by its values: lightest the sky, then the far hills, the near ones, the ground; darkest the darks; the most colourful the sun and the door")
        Canvas(Modifier.size(width = 300.dp, height = 160.dp).clip(RoundedCornerShape(4.dp)).testTag("colour-scene")) {
            val w = size.width
            val h = size.height
            fun c(rgb: Rgb) = Color(rgb.argb)
            drawRect(c(roles.sky))
            drawCircle(c(roles.accent), h * 0.11f, Offset(w * 0.78f, h * 0.24f))
            drawPath(Path().apply { moveTo(0f, h * 0.62f); cubicTo(w * 0.2f, h * 0.38f, w * 0.45f, h * 0.5f, w * 0.62f, h * 0.42f); cubicTo(w * 0.78f, h * 0.35f, w * 0.9f, h * 0.5f, w, h * 0.46f); lineTo(w, h); lineTo(0f, h); close() }, c(roles.far))
            drawPath(Path().apply { moveTo(0f, h * 0.74f); cubicTo(w * 0.25f, h * 0.6f, w * 0.5f, h * 0.78f, w * 0.75f, h * 0.66f); cubicTo(w * 0.88f, h * 0.6f, w * 0.95f, h * 0.7f, w, h * 0.68f); lineTo(w, h); lineTo(0f, h); close() }, c(roles.near))
            drawRect(c(roles.ground), topLeft = Offset(0f, h * 0.84f), size = Size(w, h * 0.16f))
            val hx = w * 0.18f
            val hy = h * 0.6f
            drawRect(c(roles.dark), topLeft = Offset(hx, hy), size = Size(w * 0.16f, h * 0.26f))
            drawPath(Path().apply { moveTo(hx - w * 0.02f, hy); lineTo(hx + w * 0.08f, hy - h * 0.14f); lineTo(hx + w * 0.18f, hy); close() }, c(roles.dark))
            drawRect(c(roles.accent), topLeft = Offset(hx + w * 0.06f, hy + h * 0.12f), size = Size(w * 0.04f, h * 0.14f))
            drawCircle(c(roles.dark), h * 0.09f, Offset(w * 0.56f, h * 0.66f))
            drawRect(c(roles.dark), topLeft = Offset(w * 0.553f, h * 0.7f), size = Size(w * 0.014f, h * 0.15f))
        }
    }
}

// ---------------- Contrast ramp ----------------

/** The key colour's hue at the contrast ratios Leonardo builds to, against the checker's background. */
@Composable
private fun Ramp(state: ColourRoomState) {
    val ramp = state.ramp()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Caption("The hue of ${state.palette.key.hex} at each ratio against the checker's background, ${state.background.hex}")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ramp.forEachIndexed { i, (ratio, colour) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.testTag("colour-ramp-$i")) {
                    Box(
                        Modifier.size(width = 46.dp, height = 34.dp).clip(RoundedCornerShape(4.dp)).background(Color(state.shown(state.background).argb)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (colour != null) Box(Modifier.size(width = 34.dp, height = 22.dp).background(Color(state.shown(colour).argb)).clickable { state.copy(colour) })
                    }
                    Text(String.format(Locale.ROOT, "%.1f", ratio), fontSize = 10.sp, color = Design.colors.textSoft)
                    Text(colour?.hex ?: "—", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = Design.colors.muted)
                }
            }
        }
        Flat("Palette of the ramp", "colour-ramp-palette", enabled = state.canAddPalette) { state.paletteFromRamp() }
    }
}

// ---------------- A limited palette ----------------

/** A few paints, and what each two mix to at a quarter, a half and three quarters — as paint mixes. */
@Composable
private fun Limited(state: ColourRoomState) {
    val paints = state.paints()
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Pigments.entries.forEach { p -> Tab(p.label, state.pigments == p, "colour-pigments-${p.name}") { state.usePigments(p) } }
        }
        val names = if (state.pigments == Pigments.PALETTE) paints.map { it.hex } else state.pigments.paints.map { it.first }
        Caption(names.joinToString(" · ") + if (state.pigments == Pigments.PALETTE) "" else " — near stand-ins for the paints")
        limitedMixes(paints).forEachIndexed { r, row -> Strip(state, row, "colour-limited-$r", size = 22) { state.copy(it) } }
        Flat("Palette of the paints and their mixes", "colour-limited-palette", enabled = state.canAddPalette) { state.paletteFromPaints() }
    }
}

// ---------------- The library ----------------

/** The palettes kept under a name: renamed in place, taken out into the room, or let go. */
@Composable
private fun Library(state: ColourRoomState) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (state.library.isEmpty()) {
            Caption("Nothing kept yet: a palette's ⋯ menu keeps it here, across runs.")
        }
        state.library.forEachIndexed { i, saved ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("colour-library-$i")) {
                Row(Modifier.width(110.dp).height(18.dp).clip(RoundedCornerShape(3.dp))) {
                    saved.palette.swatches(state.wheel).forEach { sw -> Box(Modifier.weight(1f).fillMaxHeight().background(Color(state.shown(sw.colour.toRgb()).argb))) }
                }
                BasicTextField(
                    value = saved.name,
                    onValueChange = { state.renameInLibrary(i, it) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.caption.copy(color = Design.colors.text),
                    cursorBrush = SolidColor(Design.colors.text),
                    modifier = Modifier.weight(1f).onFocusChanged { state.typing = it.isFocused }.testTag("colour-library-name-$i"),
                )
                Flat("Take out", "colour-library-take-$i", enabled = state.canAddPalette) { state.takeFromLibrary(i) }
                Flat("×", "colour-library-remove-$i") { state.removeFromLibrary(i) }
            }
        }
    }
}

// ---------------- A picture palette's picture ----------------

/** A picture palette's picture, its markers on it where its colours were taken: dragged, a marker takes its colour from where it is let go. */
@Composable
internal fun PictureMarkers(state: ColourRoomState, index: Int, palette: Palette, grid: PixelGrid) {
    val bitmap = remember(grid) { grid.image.toComposeImageBitmap() }
    val ratio = grid.width.toFloat() / grid.height
    Box(Modifier.fillMaxWidth().height(PICTURE_HEIGHT.dp), contentAlignment = Alignment.CenterStart) {
        Canvas(
            Modifier
                .size(width = (PICTURE_HEIGHT * ratio).dp, height = PICTURE_HEIGHT.dp)
                .clip(RoundedCornerShape(4.dp))
                .pointerInput(state, index) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val p = state.palettes.getOrNull(index) ?: return@awaitEachGesture
                        fun at(i: Int) = Offset(p.points[i].first * size.width, p.points[i].second * size.height)
                        val grab = 16.dp.toPx()
                        val hit = p.points.indices.minByOrNull { (at(it) - down.position).getDistance() }?.takeIf { (at(it) - down.position).getDistance() <= grab }
                            ?: return@awaitEachGesture
                        down.consume()
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            if (change.positionChanged()) {
                                state.movePoint(index, hit, change.position.x / size.width, change.position.y / size.height)
                                change.consume()
                            }
                        }
                        state.settle()
                    }
                }
                .testTag("colour-picture-$index"),
        ) {
            drawImage(bitmap, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), dstOffset = IntOffset.Zero)
            palette.points.forEachIndexed { i, (x, y) ->
                val c = Offset(x * size.width, y * size.height)
                val colour = palette.custom.getOrNull(i)?.toRgb() ?: return@forEachIndexed
                drawCircle(Color(colour.argb), 7.dp.toPx(), c)
                drawCircle(Color.White, 7.dp.toPx(), c, style = Stroke(2.dp.toPx()))
                drawCircle(Color.Black.copy(alpha = 0.5f), 8.5.dp.toPx(), c, style = Stroke(1.dp.toPx()))
            }
        }
    }
}

private const val PICTURE_HEIGHT = 120f

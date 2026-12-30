package de.creaflect.actiondraw.colour.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.DropdownMenu
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import de.creaflect.actiondraw.colour.ColourRoomState
import de.creaflect.actiondraw.colour.ContrastLevel
import de.creaflect.actiondraw.colour.Rgb
import de.creaflect.actiondraw.colour.apcaUseOf
import de.creaflect.actiondraw.colour.contrastRatio
import de.creaflect.actiondraw.colour.grey
import de.creaflect.actiondraw.colour.greys
import de.creaflect.actiondraw.colour.lightness
import de.creaflect.actiondraw.colour.ratioText
import de.creaflect.actiondraw.ui.ColorPicker
import de.creaflect.actiondraw.ui.Design
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * The contrast checker: text and background — typed as hex, taken from the chosen palette, the text
 * from a row of greys too, either from a picker of its own behind its square — a sample of the text
 * on the background, the WCAG 2 ratio and what it passes, the value contrast a drawing needs, and
 * every pair of the chosen palette as a grid of ratios. The colours are drawn as the room's view
 * shows them; the ratio is the colours' own.
 */
@Composable
internal fun ContrastColumn(room: ColourRoomState, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Contrast", style = MaterialTheme.typography.subtitle2, fontWeight = FontWeight.Bold, color = Design.colors.text)
        val picks = room.swatches.map { it.colour.toRgb() }
        ColourInput(room, "Text", room.text, picks, greys(), "colour-text", { room.useAsTextHex(it) }, { room.useAsTextHex(it, short = true) }, room::useAsText)
        ColourInput(room, "Background", room.background, picks, null, "colour-background", { room.useAsBackgroundHex(it) }, { room.useAsBackgroundHex(it, short = true) }, room::useAsBackground)
        Flat("⇅ Swap", "colour-swap") { room.swap() }
        Sample(room.shown(room.text), room.shown(room.background), Modifier.fillMaxWidth())
        Text(
            ratioText(room.ratio),
            style = MaterialTheme.typography.h5.copy(fontWeight = FontWeight.Bold),
            color = Design.colors.text,
            modifier = Modifier.testTag("colour-ratio"),
        )
        Verdicts(room.ratio)
        Values(room.text, room.background)
        Apca(room.apca)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Pairs in ${room.palette.name}", style = MaterialTheme.typography.caption, color = Design.colors.muted, modifier = Modifier.padding(end = 4.dp))
            Tab("All", room.pairFilter == null, "colour-pairs-all") { room.usePairFilter(null) }
            listOf(ContrastLevel.AA_LARGE, ContrastLevel.AA_NORMAL, ContrastLevel.AAA_NORMAL).forEach { level ->
                Tab(String.format(Locale.ROOT, "%.1f", level.needs), room.pairFilter == level, "colour-pairs-${level.name}") { room.usePairFilter(level) }
            }
        }
        PairGrid(room)
    }
}

/**
 * One of the checker's two colours: its square — clicked, a picker of its own opens — its name and
 * hex, and rows of colours to take with a click: the chosen palette's, and [greys] where given.
 */
@Composable
private fun ColourInput(
    room: ColourRoomState,
    label: String,
    colour: Rgb,
    picks: List<Rgb>,
    greys: List<Rgb>?,
    tag: String,
    onHex: (String) -> Boolean,
    onEnter: (String) -> Boolean,
    onPick: (Rgb) -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box {
            Chip(
                room.shown(colour),
                26.dp,
                Modifier.clickable { picking = true }.semantics { contentDescription = "Choose the $label colour" }.testTag("$tag-chip"),
            )
            DropdownMenu(expanded = picking, onDismissRequest = { picking = false }) {
                Box(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).testTag("$tag-picker")) {
                    ColorPicker(
                        current = colour.argb,
                        recent = room.recentChecks.map { it.argb },
                        palettes = room.palettes.map { p -> "Palette ${p.name}" to p.swatches(room.wheel).map { it.colour.toRgb().argb } },
                        onPick = { onPick(Rgb.ofArgb(it)) },
                    )
                }
            }
        }
        Text(label, style = MaterialTheme.typography.caption, color = Design.colors.muted, maxLines = 1, modifier = Modifier.width(80.dp))
        HexField(colour.hex, onHex = onHex, onEnter = onEnter, tag = "$tag-hex", onFocus = { room.typing = it })
    }
    PickRow(room, picks, "$tag-pick", onPick)
    if (greys != null) PickRow(room, greys, "$tag-grey", onPick)
}

@Composable
private fun PickRow(room: ColourRoomState, colours: List<Rgb>, tag: String, onPick: (Rgb) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 34.dp)) {
        val size = min(16.dp, maxWidth / colours.size.coerceAtLeast(1) - 3.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            colours.forEachIndexed { i, pick ->
                Chip(room.shown(pick), size, Modifier.clickable { onPick(pick) }.semantics { contentDescription = pick.hex }.testTag("$tag-$i"))
            }
        }
    }
}

/** The text on the background, at the sizes WCAG names: normal text, and large (18 pt, or 14 pt bold). */
@Composable
private fun Sample(text: Rgb, background: Rgb, modifier: Modifier) {
    val ink = Color(text.argb)
    Column(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(background.argb))
            .border(1.dp, Design.colors.line, RoundedCornerShape(6.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("colour-sample"),
    ) {
        Text("Aa", color = ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Normal text reads like this.", color = ink, fontSize = 14.sp)
        Text("Large text, 18 pt.", color = ink, fontSize = 18.sp)
    }
}

/** What the ratio passes, two levels to a row; a mark and a word each, so it does not rest on colour alone. */
@Composable
private fun Verdicts(ratio: Double) {
    val rows = listOf(
        listOf(ContrastLevel.AA_NORMAL, ContrastLevel.AAA_NORMAL),
        listOf(ContrastLevel.AA_LARGE, ContrastLevel.AAA_LARGE),
        listOf(ContrastLevel.GRAPHICS),
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEach { levels ->
            Row(Modifier.fillMaxWidth()) {
                levels.forEach { level ->
                    val passes = level.passes(ratio)
                    // Shapes and controls alone in its row: the whole row, so its words fit.
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).testTag("colour-level-${level.name}")) {
                        Text(
                            if (passes) "✓ pass" else "✗ fail",
                            style = MaterialTheme.typography.caption,
                            fontWeight = FontWeight.Bold,
                            color = if (passes) PASS else FAIL,
                            modifier = Modifier.width(48.dp),
                        )
                        Text(
                            "${level.short} " + String.format(Locale.ROOT, "%.1f", level.needs),
                            style = MaterialTheme.typography.caption,
                            color = Design.colors.textSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private val PASS = Color(0xFF7FCF8E)
private val FAIL = Color(0xFFF08A7E)

/** Both colours' lightness, how far apart, and the pair in grey — whether they hold apart in a drawing. */
@Composable
private fun Values(text: Rgb, background: Rgb) {
    val lt = text.lightness()
    val lb = background.lightness()
    val apart = abs(lt - lb)
    val verdict = when {
        apart >= 50 -> "far apart in value"
        apart >= 20 -> "some way apart in value"
        else -> "close in value: one mass when squinted at"
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.size(width = 44.dp, height = 30.dp).clip(RoundedCornerShape(4.dp)).background(Color(background.grey().argb)).border(1.dp, Design.colors.line, RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text("Aa", color = Color(text.grey().argb), fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Column {
            Text(
                "Value L* ${lt.roundToInt()} on ${lb.roundToInt()}: ${apart.roundToInt()} apart",
                style = MaterialTheme.typography.caption,
                color = Design.colors.text,
                modifier = Modifier.testTag("colour-value"),
            )
            Text(verdict, style = MaterialTheme.typography.caption, color = Design.colors.muted)
        }
    }
}

/** Every pair of the chosen palette: text down the side, background across, as wide as the column allows. A click checks the pair. */
@Composable
private fun PairGrid(room: ColourRoomState) {
    val colours = room.swatches.map { it.colour.toRgb() }
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("colour-pairs")) {
        val width = min(40.dp, (maxWidth - HEAD - 2.dp) / colours.size.coerceAtLeast(1) - 2.dp)
        val height = min(24.dp, width)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Spacer(Modifier.size(HEAD, 10.dp))
                colours.forEach { c -> Box(Modifier.size(width = width, height = 10.dp).clip(RoundedCornerShape(2.dp)).background(Color(room.shown(c).argb))) }
            }
            colours.forEachIndexed { row, text ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Chip(room.shown(text), HEAD)
                    colours.forEachIndexed { column, background ->
                        val ratio = contrastRatio(text, background)
                        // A pair the filter leaves out shows faintly, without its number.
                        val shown = row == column || room.pairFilter?.passes(ratio) != false
                        Box(
                            Modifier
                                .size(width = width, height = height)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(room.shown(background).argb).copy(alpha = if (shown) 1f else 0.15f))
                                .clickable { room.check(text, background) }
                                .testTag("colour-pair-$row-$column"),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (shown) {
                                Text(
                                    if (row == column) "—" else String.format(Locale.ROOT, "%.1f", floor(ratio * 10) / 10),
                                    color = Color(room.shown(text).argb),
                                    fontSize = if (width < 30.dp) 9.sp else 11.sp,
                                    fontWeight = if (ContrastLevel.AA_NORMAL.passes(ratio)) FontWeight.Bold else FontWeight.Normal,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private val HEAD = 16.dp

/** APCA's contrast as a second opinion: Lc, which way round, and the most it is enough for — a draft for WCAG 3, not a verdict. */
@Composable
private fun Apca(lc: Double) {
    val use = apcaUseOf(lc)
    Column(Modifier.testTag("colour-apca")) {
        Text(
            "APCA Lc ${abs(lc).roundToInt()}, ${if (lc < 0) "light on dark" else "dark on light"} (WCAG 3 draft)",
            style = MaterialTheme.typography.caption,
            color = Design.colors.text,
        )
        Text(
            use?.let { "enough for ${it.label}: Lc ${it.needs.roundToInt()}" } ?: "below Lc 15: not to be seen",
            style = MaterialTheme.typography.caption,
            color = Design.colors.muted,
        )
    }
}

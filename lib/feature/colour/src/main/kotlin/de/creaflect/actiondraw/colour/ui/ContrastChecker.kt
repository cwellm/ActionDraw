package de.creaflect.actiondraw.colour.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.creaflect.actiondraw.colour.ColourRoomState
import de.creaflect.actiondraw.colour.ContrastLevel
import de.creaflect.actiondraw.colour.Rgb
import de.creaflect.actiondraw.colour.contrastRatio
import de.creaflect.actiondraw.colour.grey
import de.creaflect.actiondraw.colour.lightness
import de.creaflect.actiondraw.colour.ratioText
import de.creaflect.actiondraw.ui.Design
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * The contrast checker: text and background — typed as hex, or taken from the chosen palette, from
 * black or white — a sample of the text on the background, the WCAG 2 ratio and what it passes,
 * the value contrast a drawing needs, and every pair of the chosen palette as a grid of ratios.
 */
@Composable
internal fun ContrastColumn(room: ColourRoomState, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Contrast", style = MaterialTheme.typography.subtitle2, fontWeight = FontWeight.Bold, color = Design.colors.text)
        val picks = room.swatches.map { it.colour.toRgb() } + listOf(Rgb(0f, 0f, 0f), Rgb(1f, 1f, 1f))
        ColourInput("Text", room.text, picks, "colour-text", { room.useAsTextHex(it) }, { room.useAsTextHex(it, short = true) }, room::useAsText)
        ColourInput("Background", room.background, picks, "colour-background", { room.useAsBackgroundHex(it) }, { room.useAsBackgroundHex(it, short = true) }, room::useAsBackground)
        Flat("⇅ Swap", "colour-swap") { room.swap() }
        Sample(room.text, room.background, Modifier.fillMaxWidth())
        Text(
            ratioText(room.ratio),
            style = MaterialTheme.typography.h5.copy(fontWeight = FontWeight.Bold),
            color = Design.colors.text,
            modifier = Modifier.testTag("colour-ratio"),
        )
        ContrastLevel.entries.forEach { level -> Verdict(level, room.ratio) }
        Values(room.text, room.background)
        Text("Pairs in palette ${room.palette.name}: text down, background across", style = MaterialTheme.typography.caption, color = Design.colors.muted)
        PairGrid(room)
    }
}

@Composable
private fun ColourInput(
    label: String,
    colour: Rgb,
    picks: List<Rgb>,
    tag: String,
    onHex: (String) -> Boolean,
    onEnter: (String) -> Boolean,
    onPick: (Rgb) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip(colour, 26.dp)
        Text(label, style = MaterialTheme.typography.caption, color = Design.colors.muted, maxLines = 1, modifier = Modifier.width(86.dp))
        HexField(colour.hex, onHex = onHex, onEnter = onEnter, tag = "$tag-hex")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(start = 34.dp)) {
        picks.forEachIndexed { i, pick ->
            Chip(pick, 16.dp, Modifier.clickable { onPick(pick) }.semantics { contentDescription = pick.hex }.testTag("$tag-pick-$i"))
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
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("colour-sample"),
    ) {
        Text("Aa", color = ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Normal text reads like this.", color = ink, fontSize = 14.sp)
        Text("Large text, 18 pt.", color = ink, fontSize = 18.sp)
    }
}

@Composable
private fun Verdict(level: ContrastLevel, ratio: Double) {
    val passes = level.passes(ratio)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().testTag("colour-level-${level.name}")) {
        // A mark and a word, so the verdict does not rest on colour alone.
        Text(
            if (passes) "✓ pass" else "✗ fail",
            style = MaterialTheme.typography.caption,
            fontWeight = FontWeight.Bold,
            color = if (passes) PASS else FAIL,
            modifier = Modifier.width(52.dp),
        )
        Text(level.label, style = MaterialTheme.typography.caption, color = Design.colors.textSoft)
        Spacer(Modifier.weight(1f))
        Text(String.format(Locale.ROOT, "%.1f : 1", level.needs), style = MaterialTheme.typography.caption, color = Design.colors.muted)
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

/** Every pair of the chosen palette: text down the side, background across. A click checks the pair. */
@Composable
private fun PairGrid(room: ColourRoomState) {
    val colours = room.swatches.map { it.colour.toRgb() }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.testTag("colour-pairs")) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Spacer(Modifier.size(CELL_HEAD, 12.dp))
            colours.forEach { c -> Chip(c, 12.dp, Modifier.size(width = CELL_WIDTH, height = 12.dp)) }
        }
        colours.forEachIndexed { row, text ->
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                Chip(text, CELL_HEAD)
                colours.forEachIndexed { column, background ->
                    val ratio = contrastRatio(text, background)
                    Box(
                        Modifier
                            .size(width = CELL_WIDTH, height = CELL_HEIGHT)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(background.argb))
                            .clickable { room.check(text, background) }
                            .testTag("colour-pair-$row-$column"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (row == column) "—" else String.format(Locale.ROOT, "%.1f", floor(ratio * 10) / 10),
                            color = Color(text.argb),
                            fontSize = 11.sp,
                            fontWeight = if (ContrastLevel.AA_NORMAL.passes(ratio)) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

private val CELL_WIDTH = 40.dp
private val CELL_HEIGHT = 24.dp
private val CELL_HEAD = 16.dp

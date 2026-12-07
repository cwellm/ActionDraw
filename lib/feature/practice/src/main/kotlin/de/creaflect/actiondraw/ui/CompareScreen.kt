package de.creaflect.actiondraw.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Button
import androidx.compose.material.OutlinedButton
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.creaflect.actiondraw.Room
import de.creaflect.actiondraw.image.Attempt
import de.creaflect.actiondraw.image.Pictures
import de.creaflect.actiondraw.practice.CompareView
import de.creaflect.actiondraw.practice.PracticeState
import de.creaflect.actiondraw.practice.fitInside
import de.creaflect.actiondraw.practice.placementOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/** A comparison's flicker: each of the two alone for this long. */
private const val COMPARE_FLICKER_MS = 1000L

/**
 * Comparing (F10.4): the person's drawing laid over its picture — or the picture over it — at a
 * strength, lined up by two points, mirrored, or flickering between the two; beside it every
 * drawing of the picture, oldest first — one subject over months — and a way to bring in another.
 */
@Composable
fun CompareScreen(state: PracticeState, thumbs: Pictures) {
    val view = state.compareView ?: return
    Column(Modifier.fillMaxSize().grain().padding(horizontal = 24.dp, vertical = 6.dp).testTag("compare")) {
        RoomHeader(
            Room.PRACTICE,
            onHome = null,
            title = { Text("Compare · ${view.picture.nameWithoutExtension}", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Design.colors.text) },
            actions = { TextButton(onClick = state::closeCompare, modifier = Modifier.testTag("compare-back")) { Text("Back") } },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp), modifier = Modifier.fillMaxSize().padding(top = 6.dp, bottom = 18.dp)) {
            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(Color.Black)) {
                if (view.chosen == null) {
                    NoDrawingYet(state, view)
                } else {
                    Overlay(state.pictures, view, Modifier.fillMaxSize())
                }
            }
            ComparePanel(state, view, thumbs, Modifier.width(300.dp).fillMaxHeight())
        }
    }
}

/** No drawing of the picture yet: the picture alone, and the way to bring one in. */
@Composable
private fun NoDrawingYet(state: PracticeState, view: CompareView) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        modifier = Modifier.fillMaxSize().padding(24.dp),
    ) {
        Text("No drawing of this picture yet", fontSize = 18.sp, color = Color.White)
        Text("A photo of the paper, a scan, a page from another program — or a sketch saved over it.", fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f))
        Button(onClick = { addTo(state, view) }, modifier = Modifier.testTag("compare-add-empty")) { Text("Add my drawing…") }
    }
}

/** Asks for a drawing of the comparison's picture and lays it over. */
private fun addTo(state: PracticeState, view: CompareView) {
    val drawing = state.dialogs.chooseFile(view.picture.parentFile, "Your drawing of ${view.picture.nameWithoutExtension}", "Pictures", state.pictures::isPicture)
        ?: return
    view.add(drawing, seconds = state.drawnThisSession.lastOrNull { it.first == view.picture }?.second)
}

/**
 * The picture and the drawing as one: what lies below whole, what lies on top at the view's
 * strength — or, flickering, each alone in turn. While lining up, the one to pick points on alone,
 * the points picked marked; a click picks the next.
 */
@Composable
private fun Overlay(pictures: Pictures, view: CompareView, modifier: Modifier) {
    val pictureBitmap by decoded(pictures, view.picture)
    val drawingBitmap by decoded(pictures, view.chosen?.drawing)
    LaunchedEffect(view.flickering) {
        while (view.flickering) {
            delay(COMPARE_FLICKER_MS)
            view.flick()
        }
    }
    val picture = pictureBitmap
    val drawing = drawingBitmap
    val lining = view.lining
    val glow = Room.PRACTICE.pigment.glow
    // While lining up: the picture alone for its two points, then the drawing alone for its two.
    val pickingOn = when {
        lining == null -> null
        lining.size < 2 -> picture
        else -> drawing
    }
    Canvas(
        modifier
            .graphicsLayer { if (view.mirrored && lining == null) scaleX = -1f }
            .pointerInput(lining, pickingOn) {
                detectTapGestures { at ->
                    val shown = pickingOn ?: return@detectTapGestures
                    val fit = fitInside(size.width.toFloat(), size.height.toFloat(), shown.width.toFloat(), shown.height.toFloat())
                    view.pick((at.x - fit.dx) / (shown.width * fit.scale), (at.y - fit.dy) / (shown.height * fit.scale))
                }
            }
            .semantics { contentDescription = if (lining != null) "Lining up" else "Your drawing over the picture" }
            .testTag("compare-overlay"),
    ) {
        if (pickingOn != null) {
            val fit = fitInside(size.width, size.height, pickingOn.width.toFloat(), pickingOn.height.toFloat())
            drawPlaced(pickingOn, fit.scale, 0f, fit.dx, fit.dy, 1f)
            val mine = lining.orEmpty().let { if (lining.orEmpty().size < 2) it else it.drop(2) }
            mine.forEachIndexed { i, (x, y) ->
                val at = Offset(fit.dx + x * pickingOn.width * fit.scale, fit.dy + y * pickingOn.height * fit.scale)
                drawCircle(glow, 9.dp.toPx(), at, style = Stroke(2.5.dp.toPx()))
                drawCircle(glow, 2.dp.toPx(), at)
                if (i == 0) drawCircle(Color.White.copy(alpha = 0.6f), 13.dp.toPx(), at, style = Stroke(1.dp.toPx()))
            }
            return@Canvas
        }
        if (picture == null) return@Canvas
        // The picture fitted to the view; the drawing placed over it as it is lined up, in the picture's pixels.
        val view0 = fitInside(size.width, size.height, picture.width.toFloat(), picture.height.toFloat())
        val placed = drawing?.let { placementOf(view.chosen?.linedUp, picture.width.toFloat(), picture.height.toFloat(), it.width.toFloat(), it.height.toFloat()) }
        fun drawPicture(alpha: Float) = drawPlaced(picture, view0.scale, 0f, view0.dx, view0.dy, alpha)
        fun drawDrawing(alpha: Float) {
            if (drawing == null || placed == null) return
            // drawing → picture → view: scaled and turned by both, moved by the placement then the fit.
            drawPlaced(drawing, view0.scale * placed.scale, placed.degrees, view0.dx + view0.scale * placed.dx, view0.dy + view0.scale * placed.dy, alpha)
        }
        when {
            view.flickering -> if (view.flickerShowsDrawing) drawDrawing(1f) else drawPicture(1f)
            view.drawingOnTop -> {
                drawPicture(1f)
                drawDrawing(view.strength)
            }
            else -> {
                drawDrawing(1f)
                drawPicture(view.strength)
            }
        }
    }
}

/** [bitmap] at [dx], [dy], scaled by [scale] and turned by [degrees] about its own top left, at [alpha]. */
private fun DrawScope.drawPlaced(bitmap: ImageBitmap, scale: Float, degrees: Float, dx: Float, dy: Float, alpha: Float) {
    translate(dx, dy) {
        rotate(degrees, pivot = Offset.Zero) {
            scale(scale, scale, pivot = Offset.Zero) {
                drawImage(bitmap, IntOffset.Zero, IntSize(bitmap.width, bitmap.height), alpha = alpha)
            }
        }
    }
}

@Composable
private fun decoded(pictures: Pictures, file: File?) = produceState<ImageBitmap?>(null, file) {
    value = file?.let { f -> withContext(Dispatchers.IO) { runCatching { pictures.decode(f)?.toComposeImageBitmap() }.getOrNull() } }
}

/** Beside the overlay: how it is laid, lining up, and every drawing of the picture. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComparePanel(state: PracticeState, view: CompareView, thumbs: Pictures, modifier: Modifier) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.clip(RoundedCornerShape(12.dp)).background(Design.colors.board).padding(18.dp).verticalScroll(rememberScrollState()),
    ) {
        OutlinedButton(onClick = { addTo(state, view) }, modifier = Modifier.fillMaxWidth().testTag("compare-add")) { Text("Add my drawing…") }
        if (view.chosen != null) {
            val lining = view.lining
            if (lining != null) {
                Text(
                    when (lining.size) {
                        0 -> "Click a point on the picture — the top of the head, say"
                        1 -> "And a second, far from the first — a foot"
                        2 -> "Now the same first point on your drawing"
                        else -> "And the same second point on your drawing"
                    },
                    fontSize = 13.sp,
                    color = Room.PRACTICE.pigment.glow,
                    modifier = Modifier.testTag("compare-lining-note"),
                )
                TextButton(onClick = view::cancelLining, modifier = Modifier.testTag("compare-lining-cancel")) { Text("Never mind") }
            } else {
                Text("How it lies", fontSize = 12.sp, color = Design.colors.muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SelectChip("Drawing on top", view.drawingOnTop, tag = "compare-drawing-on-top") { if (!view.drawingOnTop) view.swapOrder() }
                    SelectChip("Picture on top", !view.drawingOnTop, tag = "compare-picture-on-top") { if (view.drawingOnTop) view.swapOrder() }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Strength", fontSize = 13.sp, color = Design.colors.textSoft, modifier = Modifier.weight(1f))
                    SmallSign("−", "compare-weaker", "Show what lies on top less", view::weaker)
                    Text("${(view.strength * 100).roundToInt()} %", fontSize = 13.sp, color = Design.colors.text, modifier = Modifier.width(44.dp).testTag("compare-strength"))
                    SmallSign("+", "compare-stronger", "Show what lies on top more", view::stronger)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SelectChip("Mirrored", view.mirrored, tag = "compare-mirror") { view.toggleMirror() }
                    SelectChip("Flicker", view.flickering, tag = "compare-flicker") { view.toggleFlicker() }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = view::startLining, modifier = Modifier.testTag("compare-line-up")) {
                        Text(if (view.chosen?.linedUp != null) "Line up again" else "Line up by two points")
                    }
                    if (view.chosen?.linedUp != null) {
                        TextButton(onClick = view::clearLineUp, modifier = Modifier.testTag("compare-unline")) { Text("Fit it again") }
                    }
                }
            }
        }
        if (view.all.isNotEmpty()) {
            Text("Your drawings of it", fontSize = 12.sp, color = Design.colors.muted)
            view.all.asReversed().forEach { attempt -> AttemptRow(attempt, attempt.drawing == view.chosen?.drawing, thumbs, view) }
        }
    }
}

/** One drawing of the picture: a print, when it was made, how long it took; a click lays it over, × takes it away. */
@Composable
private fun AttemptRow(attempt: Attempt, chosen: Boolean, thumbs: Pictures, view: CompareView) {
    val thumb by produceState<ImageBitmap?>(null, attempt.drawing) {
        value = withContext(Dispatchers.IO) { thumbs.thumbnail(attempt.drawing)?.toComposeImageBitmap() }
    }
    val glow = Room.PRACTICE.pigment.glow
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .border(if (chosen) 2.dp else 1.dp, if (chosen) glow else Design.colors.line, RoundedCornerShape(6.dp))
            .clickable(onClickLabel = "Lay this drawing over") { view.choose(attempt) }
            .padding(6.dp)
            .testTag("attempt-" + attempt.drawing.name),
    ) {
        Box(Modifier.size(48.dp).background(Color(0xFF3A342E))) {
            thumb?.let { Image(it, contentDescription = attempt.drawing.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
        Column(Modifier.weight(1f)) {
            Text(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(attempt.date)), fontSize = 13.sp, color = Design.colors.text)
            Text(
                listOfNotNull(attempt.seconds?.let { formatDuration(it) + " drawing" }, if (attempt.linedUp != null) "lined up" else null).joinToString(" · ").ifEmpty { " " },
                fontSize = 11.sp,
                color = Design.colors.muted,
            )
        }
        SmallSign("×", "attempt-remove-" + attempt.drawing.name, "Take this drawing away") { view.remove(attempt) }
    }
}

/** A small round button with a sign on it, and what it does said for a screen reader. */
@Composable
private fun SmallSign(sign: String, tag: String, label: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(13.dp))
            .border(1.dp, Design.colors.line, RoundedCornerShape(13.dp))
            .clickable(onClickLabel = label, onClick = onClick)
            .testTag(tag),
    ) { Text(sign, fontSize = 14.sp, color = Design.colors.text) }
}

/** The comparison's keys: Esc back; M mirrors; ↑ ↓ what lies on top more or less; F flickers; S puts the other on top; L lines up. */
fun handleCompareKey(key: androidx.compose.ui.input.key.Key, state: PracticeState): Boolean {
    val view = state.compareView ?: return false
    return when (key) {
        androidx.compose.ui.input.key.Key.Escape -> {
            if (view.lining != null) view.cancelLining() else state.closeCompare()
            true
        }
        androidx.compose.ui.input.key.Key.M -> { view.toggleMirror(); true }
        androidx.compose.ui.input.key.Key.DirectionUp -> { view.stronger(); true }
        androidx.compose.ui.input.key.Key.DirectionDown -> { view.weaker(); true }
        androidx.compose.ui.input.key.Key.F -> { view.toggleFlicker(); true }
        androidx.compose.ui.input.key.Key.S -> { view.swapOrder(); true }
        androidx.compose.ui.input.key.Key.L -> { view.startLining(); true }
        else -> false
    }
}

/** The comparison's keys, for the hotkey sheet. */
object CompareHotkeys {
    const val TITLE = "Compare"
    val ROWS: List<Pair<String, String>> = listOf(
        "↑ / ↓" to "what lies on top more / less",
        "S" to "the other one on top",
        "M" to "all of it mirrored",
        "F" to "flicker between the two",
        "L" to "line up by two points",
        "Esc" to "stop lining up · back",
    )
}

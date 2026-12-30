package de.creaflect.actiondraw.colour.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.creaflect.actiondraw.colour.ColourRoomState
import de.creaflect.actiondraw.colour.GamutMask
import de.creaflect.actiondraw.colour.Hsv
import de.creaflect.actiondraw.colour.Rgb
import de.creaflect.actiondraw.colour.Rule
import de.creaflect.actiondraw.colour.Swatch
import de.creaflect.actiondraw.colour.View
import de.creaflect.actiondraw.colour.Wheel
import de.creaflect.actiondraw.colour.lightness
import de.creaflect.actiondraw.colour.wheelAngle
import de.creaflect.actiondraw.colour.wheelPoint
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The wheel: every hue round it, saturation out from the centre, at the key colour's brightness —
 * on the painter's wheel or on light's — with the chosen palette's colours on it as markers, the
 * base the largest, and the other palettes' faint — all of it as the room's view shows colours.
 * A press moves the base there (in a custom palette, the colour chosen); a press on a marker takes
 * that marker, and dragging it moves the harmony with it (see [ColourRoomState.drag]).
 */
@Composable
internal fun ColourWheel(state: ColourRoomState, size: Dp, modifier: Modifier = Modifier) {
    val px = with(LocalDensity.current) { size.roundToPx() }
    // The disc is drawn again only when what it shows changes: the wheel, the view, or the
    // brightness in steps of half a percent — a slide redraws it, a drag of a marker does not.
    val brightness = (state.palette.key.v * 200f).roundToInt() / 200f
    val disc = remember(state.wheel, brightness, px, state.view) { wheelImage(state.wheel, brightness, px, state.view) }
    Canvas(
        modifier
            .size(size)
            .testTag("colour-wheel")
            .pointerInput(state) { dragOnTheWheel(state) },
    ) {
        drawImage(disc)
        val radius = this.size.minDimension / 2f
        val centre = Offset(this.size.width / 2f, this.size.height / 2f)
        state.palettes.forEachIndexed { i, palette ->
            if (i != state.active) {
                palette.swatches(state.wheel).forEach { sw ->
                    val at = markerAt(state.wheel, sw.colour, centre, radius)
                    drawCircle(Color(state.shown(sw.colour.toRgb()).argb), 4.dp.toPx(), at)
                    drawCircle(Color.White.copy(alpha = 0.55f), 4.dp.toPx(), at, style = Stroke(1.2.dp.toPx()))
                }
            }
        }
        state.mask?.let { mask(it, centre, radius) }
        val swatches = state.swatches
        swatches.forEach { sw -> drawLine(Color.White.copy(alpha = 0.45f), centre, markerAt(state.wheel, sw.colour, centre, radius), 1.dp.toPx()) }
        swatches.forEach { sw ->
            val at = markerAt(state.wheel, sw.colour, centre, radius)
            marker(sw, state.shown(sw.colour.toRgb()), at)
            // A colour the mask leaves out: ringed, so the palette can be brought inside it.
            if (state.mask?.shows(sw.colour, state.wheel) == false) {
                drawCircle(OUTSIDE, (if (sw.base) 15.dp else 12.dp).toPx(), at, style = Stroke(2.dp.toPx()))
            }
        }
    }
}

private val OUTSIDE = Color(0xFFF08A7E)

/** The gamut mask: what lies outside it dimmed, its outline, and its two handles — its middle, and its first corner. */
private fun DrawScope.mask(mask: GamutMask, centre: Offset, radius: Float) {
    val corners = mask.corners().map { (x, y) -> centre + Offset(x * radius, y * radius) }
    val shape = Path().apply {
        moveTo(corners.first().x, corners.first().y)
        corners.drop(1).forEach { lineTo(it.x, it.y) }
        close()
    }
    val outside = Path().apply {
        fillType = PathFillType.EvenOdd
        addOval(Rect(centre, radius))
        addPath(shape)
    }
    drawPath(outside, Color.Black.copy(alpha = 0.55f))
    drawPath(shape, Color.White.copy(alpha = 0.9f), style = Stroke(2.dp.toPx()))
    val middle = centre + Offset(mask.x * radius, mask.y * radius)
    drawRect(Color.White, topLeft = middle - Offset(5.dp.toPx(), 5.dp.toPx()), size = Size(10.dp.toPx(), 10.dp.toPx()))
    drawRect(Color.Black.copy(alpha = 0.6f), topLeft = middle - Offset(5.dp.toPx(), 5.dp.toPx()), size = Size(10.dp.toPx(), 10.dp.toPx()), style = Stroke(1.dp.toPx()))
    drawCircle(Color.White, 6.dp.toPx(), corners.first())
    drawCircle(Color.Black.copy(alpha = 0.6f), 6.dp.toPx(), corners.first(), style = Stroke(1.dp.toPx()))
}

/** Where the mask's handles are on a wheel of [radius] round [centre]: its middle and its first corner. */
internal fun maskHandles(mask: GamutMask, centre: Offset, radius: Float): Pair<Offset, Offset> {
    val (fx, fy) = mask.corners().first()
    return (centre + Offset(mask.x * radius, mask.y * radius)) to (centre + Offset(fx * radius, fy * radius))
}

private fun DrawScope.marker(sw: Swatch, rgb: Rgb, at: Offset) {
    val r = (if (sw.base) 11.dp else 8.dp).toPx()
    drawCircle(Color(rgb.argb), r, at)
    drawCircle(if (rgb.lightness() > 62) Color(0xFF1E1A16) else Color.White, r, at, style = Stroke((if (sw.base) 3.dp else 2.dp).toPx()))
    drawCircle(Color.Black.copy(alpha = 0.45f), r + 1.5.dp.toPx(), at, style = Stroke(1.dp.toPx()))
}

/** Where [colour] sits on a wheel of [radius] round [centre]. */
internal fun markerAt(wheel: Wheel, colour: Hsv, centre: Offset, radius: Float): Offset {
    val (x, y) = wheelPoint(wheel.angleOf(colour.h), colour.s)
    return centre + Offset(x * radius, y * radius)
}

/** How near a press must be to a marker to take it rather than move the base. */
private val GRAB = 14.dp

private suspend fun PointerInputScope.dragOnTheWheel(state: ColourRoomState) = awaitEachGesture {
    val down = awaitFirstDown()
    val radius = size.width / 2f
    val centre = Offset(size.width / 2f, size.height / 2f)

    fun polar(p: Offset): Pair<Float, Float> {
        val x = (p.x - centre.x) / radius
        val y = (p.y - centre.y) / radius
        return wheelAngle(x, y) to hypot(x, y).coerceAtMost(1f)
    }

    val grab = GRAB.toPx()
    // The mask's handles first: they are there to be taken.
    state.mask?.let { mask ->
        val (middle, corner) = maskHandles(mask, centre, radius)
        val onCorner = (corner - down.position).getDistance() <= grab
        val onMiddle = (middle - down.position).getDistance() <= grab
        if (onCorner || onMiddle) {
            down.consume()
            var last = down.position
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                if (change.positionChanged()) {
                    val p = change.position
                    if (onCorner) {
                        state.maskCornerTo((p.x - centre.x) / radius, (p.y - centre.y) / radius)
                    } else {
                        state.moveMask((p.x - last.x) / radius, (p.y - last.y) / radius)
                    }
                    last = p
                    change.consume()
                }
            }
            state.settle()
            return@awaitEachGesture
        }
    }
    val swatches = state.swatches
    val near = swatches.indices
        .map { it to (markerAt(state.wheel, swatches[it].colour, centre, radius) - down.position).getDistance() }
        .filter { it.second <= grab }
        .minByOrNull { it.second }
        ?.first
    val index = near ?: swatches.indexOfFirst { it.base }.coerceAtLeast(0)
    fun moveTo(p: Offset) {
        val (angle, saturation) = polar(p)
        state.drag(index, angle, saturation)
    }
    if (near == null) {
        moveTo(down.position)
    } else if (state.palette.rule == Rule.CUSTOM) {
        state.chooseColour(index)
    }
    down.consume()
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
        if (!change.pressed) break
        if (change.positionChanged()) {
            moveTo(change.position)
            change.consume()
        }
    }
    state.settle()
}

/**
 * The disc of [wheel] at [brightness], [px] pixels across, as [view] shows it: each pixel its hue
 * round the wheel and its saturation out from the centre, the rim smoothed over a pixel. Drawn on the CPU, once per
 * change — a few hundred thousand pixels, a few milliseconds.
 */
internal fun wheelImage(wheel: Wheel, brightness: Float, px: Int, view: View = View.NORMAL): ImageBitmap {
    val n = px.coerceAtLeast(8)
    val bytes = ByteArray(n * n * 4)
    val r = n / 2f
    var i = 0
    for (y in 0 until n) {
        for (x in 0 until n) {
            val dx = (x + 0.5f - r) / r
            val dy = (y + 0.5f - r) / r
            val d = sqrt(dx * dx + dy * dy)
            val alpha = ((1f - d) * r + 0.5f).coerceIn(0f, 1f)
            if (alpha > 0f) {
                val rgb = view.of(Hsv(wheel.hueAt(wheelAngle(dx, dy)), d.coerceAtMost(1f), brightness).toRgb())
                // Premultiplied BGRA, as Skia's N32 is on this machine.
                bytes[i] = (rgb.b * alpha * 255f + 0.5f).toInt().toByte()
                bytes[i + 1] = (rgb.g * alpha * 255f + 0.5f).toInt().toByte()
                bytes[i + 2] = (rgb.r * alpha * 255f + 0.5f).toInt().toByte()
                bytes[i + 3] = (alpha * 255f + 0.5f).toInt().toByte()
            }
            i += 4
        }
    }
    return Image.makeRaster(ImageInfo.makeN32Premul(n, n), bytes, n * 4).toComposeImageBitmap()
}

package de.creaflect.actiondraw.colour

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * A picture made small enough to look at colour by colour — [width] × [height] opaque ARGB
 * pixels, its longer side at most [GRID_SIDE] — and the same picture as an [image] to show.
 */
class PixelGrid(val width: Int, val height: Int, val pixels: IntArray, val image: Image) {
    /** The colour at ([x], [y]), each 0..1 across the picture: the average of the pixels round it. */
    fun sample(x: Float, y: Float): Rgb {
        val cx = (x * width).toInt().coerceIn(0, width - 1)
        val cy = (y * height).toInt().coerceIn(0, height - 1)
        var r = 0
        var g = 0
        var b = 0
        var n = 0
        for (dy in -1..1) for (dx in -1..1) {
            val px = cx + dx
            val py = cy + dy
            if (px !in 0 until width || py !in 0 until height) continue
            val c = pixels[py * width + px]
            r += (c shr 16) and 0xFF
            g += (c shr 8) and 0xFF
            b += c and 0xFF
            n++
        }
        return Rgb(r / (255f * n), g / (255f * n), b / (255f * n))
    }

    companion object {
        /** [image] made small and read pixel by pixel. */
        fun of(image: Image): PixelGrid {
            val scale = GRID_SIDE.toFloat() / max(image.width, image.height)
            val w = (image.width * scale.coerceAtMost(1f)).roundToInt().coerceAtLeast(1)
            val h = (image.height * scale.coerceAtMost(1f)).roundToInt().coerceAtLeast(1)
            val surface = Surface.makeRasterN32Premul(w, h)
            surface.canvas.clear(0xFFFFFFFF.toInt())
            surface.canvas.drawImageRect(image, Rect.makeWH(image.width.toFloat(), image.height.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()), SamplingMode.LINEAR, null, true)
            val bitmap = Bitmap()
            bitmap.allocN32Pixels(w, h)
            surface.readPixels(bitmap, 0, 0)
            val pixels = IntArray(w * h) { i -> bitmap.getColor(i % w, i / w) or (0xFF shl 24) }
            val small = surface.makeImageSnapshot()
            bitmap.close()
            surface.close()
            return PixelGrid(w, h, pixels, small)
        }
    }
}

/** How long the longer side of a picture's grid is, in pixels. */
const val GRID_SIDE = 200

/**
 * Where a picture's colours are, as Adobe Color finds a photo's: its pixels grouped by colour in
 * OKLab (k-means, [CLUSTERS] groups, from a seed so the same picture gives the same palette), the
 * [count] − 1 largest groups — its dominant colours — and the most colourful of the rest, its
 * accent. For each, a place 0..1 across the picture where the colour sampled — the pixels round it
 * averaged, as a marker samples — comes nearest the group's middle, and of those places the one
 * nearest the middle of the group's pixels: inside a patch of it, not on its edge or in a corner,
 * where every pixel of a flat patch would match as well as any other.
 */
fun colourSpots(grid: PixelGrid, count: Int = 5, seed: Int = 1): List<Pair<Float, Float>> {
    val step = max(1, (grid.width * grid.height) / SAMPLES)
    val indices = (0 until grid.width * grid.height step step).toList()
    val labs = indices.map { Rgb.ofArgb(grid.pixels[it]).toOklab() }
    val k = minOf(CLUSTERS, labs.size)
    val random = Random(seed)
    // k-means++: each next middle drawn far from those already chosen.
    val centres = mutableListOf(labs[random.nextInt(labs.size)])
    while (centres.size < k) {
        val d = labs.map { p -> centres.minOf { distance(p, it) } }
        var pick = random.nextDouble() * d.sum()
        var chosen = d.lastIndex
        for (i in d.indices) {
            pick -= d[i]
            if (pick <= 0) {
                chosen = i
                break
            }
        }
        centres += labs[chosen]
    }
    var groups = IntArray(labs.size)
    repeat(ITERATIONS) {
        groups = IntArray(labs.size) { i -> centres.indices.minBy { distance(labs[i], centres[it]) } }
        for (c in centres.indices) {
            val members = labs.indices.filter { groups[it] == c }
            if (members.isNotEmpty()) {
                centres[c] = Oklab(
                    members.map { labs[it].l }.average().toFloat(),
                    members.map { labs[it].a }.average().toFloat(),
                    members.map { labs[it].b }.average().toFloat(),
                )
            }
        }
    }
    val bySize = centres.indices.sortedByDescending { c -> groups.count { it == c } }.filter { c -> groups.any { it == c } }
    val dominant = bySize.take((count - 1).coerceAtLeast(1))
    val accent = bySize.drop(dominant.size).maxByOrNull { centres[it].chroma }
    fun placeOf(sample: Int): Pair<Float, Float> {
        val at = indices[sample]
        return ((at % grid.width) + 0.5f) / grid.width to ((at / grid.width) + 0.5f) / grid.height
    }
    return (dominant + listOfNotNull(accent)).take(count).map { c ->
        val members = labs.indices.filter { groups[it] == c }
        val fit = members.associateWith { i -> placeOf(i).let { (x, y) -> distance(grid.sample(x, y).toOklab(), centres[c]) } }
        val best = fit.values.min()
        val mx = members.map { placeOf(it).first }.average().toFloat()
        val my = members.map { placeOf(it).second }.average().toFloat()
        placeOf(members.filter { fit.getValue(it) <= best + MATCH }.minBy { i -> placeOf(i).let { (x, y) -> (x - mx) * (x - mx) + (y - my) * (y - my) } })
    }
}

private fun distance(a: Oklab, b: Oklab): Double {
    val dl = (a.l - b.l).toDouble()
    val da = (a.a - b.a).toDouble()
    val db = (a.b - b.b).toDouble()
    return dl * dl + da * da + db * db
}

private const val SAMPLES = 4000
private const val CLUSTERS = 6
private const val ITERATIONS = 10

/** How much worse than the best match a place may sample and still count as matching (squared OKLab). */
private const val MATCH = 1e-4

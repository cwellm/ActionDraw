package de.creaflect.actiondraw.colour

import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * A colour in OKLab (Björn Ottosson, *A perceptual color space for image processing*): [l] how light
 * it looks, 0 black to 1 white, and [a] and [b] where it lies between green and red, blue and
 * yellow. Equal steps in it look equal — which HSB's are not: at one saturation and brightness,
 * yellow and cyan look far lighter than blue. [chroma] and [hue] are the same as OKLCH.
 */
data class Oklab(val l: Float, val a: Float, val b: Float) {
    val chroma: Float get() = hypot(a, b)

    /** Degrees, 0 until 360, on OKLCH's own wheel (red about 20, yellow 90, green 140, blue 220). */
    val hue: Float get() = normalised(Math.toDegrees(atan2(b.toDouble(), a.toDouble())).toFloat())

    /** The colour in sRGB, or null when it lies outside it. */
    fun toRgbOrNull(): Rgb? {
        val (r, g, bl) = linearRgb()
        val e = 1e-4f
        if (r < -e || g < -e || bl < -e || r > 1 + e || g > 1 + e || bl > 1 + e) return null
        return Rgb(encode(r), encode(g), encode(bl))
    }

    private fun linearRgb(): Triple<Float, Float, Float> {
        val lr = l + 0.3963377774f * a + 0.2158037573f * b
        val mr = l - 0.1055613458f * a - 0.0638541728f * b
        val sr = l - 0.0894841775f * a - 1.2914855480f * b
        val ll = lr * lr * lr
        val mm = mr * mr * mr
        val ss = sr * sr * sr
        return Triple(
            4.0767416621f * ll - 3.3077115913f * mm + 0.2309699292f * ss,
            -1.2684380046f * ll + 2.6097574011f * mm - 0.3413193965f * ss,
            -0.0041960863f * ll - 0.7034186147f * mm + 1.7076147010f * ss,
        )
    }

    companion object {
        /** OKLCH: lightness, chroma and hue in degrees, as OKLab. */
        fun lch(l: Float, c: Float, h: Float): Oklab {
            val rad = Math.toRadians(h.toDouble())
            return Oklab(l, (c * cos(rad)).toFloat(), (c * sin(rad)).toFloat())
        }
    }
}

fun Rgb.toOklab(): Oklab {
    val r = decode(this.r)
    val g = decode(this.g)
    val b = decode(this.b)
    val l = cbrt(0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b)
    val m = cbrt(0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b)
    val s = cbrt(0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b)
    return Oklab(
        0.2104542553f * l + 0.7936177850f * m - 0.0040720468f * s,
        1.9779984951f * l - 2.4285922050f * m + 0.4505937099f * s,
        0.0259040371f * l + 0.7827717662f * m - 0.8086757660f * s,
    )
}

/**
 * The colour of lightness [l] and hue [h] (OKLCH) as close to chroma [c] as sRGB allows: where [c]
 * falls outside it, the chroma is lowered — the hue and the lightness kept — until it fits.
 */
fun fitted(l: Float, c: Float, h: Float): Rgb {
    val lightness = l.coerceIn(0f, 1f)
    Oklab.lch(lightness, c, h).toRgbOrNull()?.let { return it }
    var lo = 0f
    var hi = c
    repeat(24) {
        val mid = (lo + hi) / 2f
        if (Oklab.lch(lightness, mid, h).toRgbOrNull() != null) lo = mid else hi = mid
    }
    return Oklab.lch(lightness, lo, h).toRgbOrNull() ?: Rgb(lightness, lightness, lightness)
}

/** [t] of the way from [from] to [to], mixed in OKLab: a gradient keeps its hue where RGB's goes grey. */
fun mix(from: Rgb, to: Rgb, t: Float): Rgb {
    val a = from.toOklab()
    val b = to.toOklab()
    val m = Oklab(a.l + (b.l - a.l) * t, a.a + (b.a - a.a) * t, a.b + (b.b - a.b) * t)
    return m.toRgbOrNull() ?: fitted(m.l, m.chroma, m.hue)
}

private fun decode(c: Float): Float = if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)

private fun encode(c: Float): Float {
    val x = c.coerceIn(0f, 1f)
    return if (x <= 0.0031308f) x * 12.92f else 1.055f * x.pow(1f / 2.4f) - 0.055f
}

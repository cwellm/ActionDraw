package de.creaflect.actiondraw.colour

import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A colour as a screen shows it: red, green and blue, each 0..1, in sRGB. The room works in [Hsv]
 * and shows, copies and checks colours as this.
 */
data class Rgb(val r: Float, val g: Float, val b: Float) {
    /** The channels as 0..255, rounded. */
    val red: Int get() = channel(r)
    val green: Int get() = channel(g)
    val blue: Int get() = channel(b)

    /** Opaque ARGB. */
    val argb: Int get() = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue

    /** `#RRGGBB`, upper case — what is copied. */
    val hex: String get() = "#%02X%02X%02X".format(red, green, blue)

    /** `58 110 166`: the channels as a person reads them off. */
    val channels: String get() = "$red $green $blue"

    /** `rgb(58, 110, 166)`, as CSS writes it. */
    val css: String get() = "rgb($red, $green, $blue)"

    /** The same colour as hue, saturation and brightness; a grey's hue is 0. */
    fun toHsv(): Hsv {
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        val h = when {
            delta == 0f -> 0f
            max == r -> 60f * (((g - b) / delta) % 6f)
            max == g -> 60f * ((b - r) / delta + 2f)
            else -> 60f * ((r - g) / delta + 4f)
        }
        return Hsv(normalised(h), if (max == 0f) 0f else delta / max, max)
    }

    companion object {
        fun ofArgb(argb: Int) = Rgb(((argb shr 16) and 0xFF) / 255f, ((argb shr 8) and 0xFF) / 255f, (argb and 0xFF) / 255f)

        /**
         * A hex colour as people write it — `#3A6EA6` or `3a6ea6`, the hash and the spaces around
         * it optional — and the short `#36A` where [short] allows it. Null for anything else.
         */
        fun parseHex(text: String, short: Boolean = true): Rgb? {
            val t = text.trim().removePrefix("#")
            val digits = when {
                t.length == 6 -> t
                short && t.length == 3 -> t.map { "$it$it" }.joinToString("")
                else -> return null
            }
            if (!digits.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
            return ofArgb(digits.toInt(16))
        }
    }
}

/**
 * Hue in degrees on light's wheel (0 red, 120 green, 240 blue), saturation and brightness 0..1 —
 * HSB, as Adobe and most pickers name it. The room keeps every colour this way, so a colour stays
 * the same colour whichever wheel shows it.
 */
data class Hsv(val h: Float, val s: Float, val v: Float) {
    fun toRgb(): Rgb {
        val hh = normalised(h) / 60f
        val c = v * s
        val x = c * (1f - abs(hh % 2f - 1f))
        val m = v - c
        val (r, g, b) = when (hh.toInt()) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Rgb(r + m, g + m, b + m)
    }

    val hex: String get() = toRgb().hex
}

/**
 * A colour wheel: where each hue sits on it. On light's wheel (RGB, HSB) the angle is the hue
 * itself, and red's complement is cyan. On the painter's (red, yellow, blue) the three primaries
 * of the paintbox are a third of the way round from each other, so the complements are a
 * painter's: red and green, yellow and violet, blue and orange — the wheel Adobe Color and the
 * harmony charts use. Angles run clockwise from red at the top.
 */
enum class Wheel(val label: String, val short: String) {
    PAINTER("Painter's wheel", "red · yellow · blue"),
    LIGHT("Light's wheel", "RGB · HSB"),
    ;

    /** The hue, in light's degrees, at [angle] on this wheel. */
    fun hueAt(angle: Float): Float = when (this) {
        LIGHT -> normalised(angle)
        PAINTER -> along(normalised(angle), PAINTER_ANGLES, LIGHT_HUES)
    }

    /** Where [hue] (light's degrees) sits on this wheel. */
    fun angleOf(hue: Float): Float = when (this) {
        LIGHT -> normalised(hue)
        PAINTER -> along(normalised(hue), LIGHT_HUES, PAINTER_ANGLES)
    }
}

// The painter's wheel's landmarks — red, orange, yellow, green, blue, violet, red again — and the
// hues they are on light's wheel. Between two landmarks the wheel runs evenly.
private val PAINTER_ANGLES = floatArrayOf(0f, 60f, 120f, 180f, 240f, 300f, 360f)
private val LIGHT_HUES = floatArrayOf(0f, 30f, 60f, 120f, 240f, 280f, 360f)

private fun along(x: Float, from: FloatArray, to: FloatArray): Float {
    for (i in 0 until from.size - 1) {
        if (x <= from[i + 1]) {
            val t = (x - from[i]) / (from[i + 1] - from[i])
            return normalised(to[i] + t * (to[i + 1] - to[i]))
        }
    }
    return normalised(x)
}

/** Degrees brought into 0 until 360. */
fun normalised(degrees: Float): Float {
    val d = degrees % 360f
    return if (d < 0f) d + 360f else if (d >= 360f) 0f else d
}

// ---- Where a colour sits on a drawn wheel ----

/**
 * Where a colour [angle] degrees round a wheel and [saturation] out from its centre sits on a wheel
 * of radius 1 centred on (0, 0): x to the right, y down, red at the top, clockwise.
 */
fun wheelPoint(angle: Float, saturation: Float): Pair<Float, Float> {
    val a = Math.toRadians(angle.toDouble())
    return (sin(a) * saturation).toFloat() to (-cos(a) * saturation).toFloat()
}

/** The angle round the wheel of the point ([x], [y]) on that wheel — the inverse of [wheelPoint]. */
fun wheelAngle(x: Float, y: Float): Float = normalised(Math.toDegrees(atan2(x.toDouble(), (-y).toDouble())).toFloat())

// ---- Contrast and value ----

/** WCAG 2's relative luminance: the channels made linear and weighed as the eye weighs them. */
fun Rgb.luminance(): Double = 0.2126 * linear(r) + 0.7152 * linear(g) + 0.0722 * linear(b)

private fun linear(c: Float): Double {
    val x = c.toDouble()
    return if (x <= 0.04045) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4)
}

private fun encoded(linear: Double): Float {
    val c = if (linear <= 0.0031308) linear * 12.92 else 1.055 * linear.pow(1 / 2.4) - 0.055
    return c.toFloat().coerceIn(0f, 1f)
}

/** WCAG 2's contrast ratio of two colours: 1 for the same colour, 21 for black on white. */
fun contrastRatio(a: Rgb, b: Rgb): Double {
    val la = a.luminance()
    val lb = b.luminance()
    return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
}

/**
 * A ratio as WCAG would have it read: cut, never rounded, to two places — 4.499 does not pass 4.5,
 * so it must not read 4.50 either.
 */
fun ratioText(ratio: Double): String = String.format(Locale.ROOT, "%.2f : 1", floor(ratio * 100) / 100)

/** CIE L*: how light a colour looks, 0 black to 100 white — the value a drawing is built on. */
fun Rgb.lightness(): Double {
    val y = luminance()
    return if (y > 216.0 / 24389.0) 116.0 * cbrt(y) - 16.0 else y * 24389.0 / 27.0
}

/** The grey of the same lightness: the colour as its value alone. */
fun Rgb.grey(): Rgb = greyOf(lightness())

/** The grey of CIE lightness [l], 0 black to 100 white. */
fun greyOf(l: Double): Rgb {
    val y = if (l > 8.0) ((l + 16.0) / 116.0).pow(3) else l * 27.0 / 24389.0
    val c = encoded(y)
    return Rgb(c, c, c)
}

/** Greys from black to white in [steps] even steps of lightness — the checker's own text colours. */
fun greys(steps: Int = 11): List<Rgb> = (0 until steps).map { greyOf(100.0 * it / (steps - 1)) }

/** What WCAG 2 asks of the contrast between text — or a shape — and what it stands on. */
enum class ContrastLevel(val label: String, val short: String, val needs: Double) {
    AA_NORMAL("AA · normal text", "AA normal", 4.5),
    AA_LARGE("AA · large text", "AA large", 3.0),
    AAA_NORMAL("AAA · normal text", "AAA normal", 7.0),
    AAA_LARGE("AAA · large text", "AAA large", 4.5),
    GRAPHICS("Shapes and controls", "Shapes, controls", 3.0),
    ;

    fun passes(ratio: Double): Boolean = ratio >= needs
}

private fun channel(c: Float) = (c.coerceIn(0f, 1f) * 255f).roundToInt()

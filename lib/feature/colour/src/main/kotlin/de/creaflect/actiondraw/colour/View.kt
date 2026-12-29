package de.creaflect.actiondraw.colour

import kotlin.math.pow

/**
 * How the room shows its colours: as they are, as their values alone (as a viewer without any
 * colour vision sees them), or as one of the three kinds of dichromacy would. The simulations are
 * libDaltonLens's (public domain), as DaltonLens's review recommends them: Viénot 1999 for
 * protanopia and deuteranopia, Brettel 1997 for tritanopia — the only valid choice for it — all
 * computed in linear RGB, since leaving out the sRGB decode makes every colour too dark.
 * Only what is shown changes; a hex copied is always the colour itself.
 */
enum class View(val label: String) {
    NORMAL("As it is"),
    VALUES("Values"),
    PROTANOPIA("Protanopia"),
    DEUTERANOPIA("Deuteranopia"),
    TRITANOPIA("Tritanopia"),
    ;

    /** [rgb] as this view shows it. */
    fun of(rgb: Rgb): Rgb = when (this) {
        NORMAL -> rgb
        VALUES -> rgb.grey()
        PROTANOPIA -> simulated(rgb, VIENOT_PROTAN)
        DEUTERANOPIA -> simulated(rgb, VIENOT_DEUTAN)
        TRITANOPIA -> {
            val lin = linearOf(rgb)
            val n = BRETTEL_TRITAN_NORMAL
            val side = lin[0] * n[0] + lin[1] * n[1] + lin[2] * n[2]
            applied(lin, if (side >= 0f) BRETTEL_TRITAN_1 else BRETTEL_TRITAN_2)
        }
    }

    /** Whether this view stands for a way of seeing, so its colours are not the colours themselves. */
    val simulates: Boolean get() = this != NORMAL
}

// libDaltonLens: dl_vienot_protan_rgbCvd_from_rgb, dl_vienot_deutan_rgbCvd_from_rgb, and
// brettel_tritan_params — each a 3x3 matrix in linear RGB, row by row.
private val VIENOT_PROTAN = floatArrayOf(
    0.11238f, 0.88762f, 0.00000f,
    0.11238f, 0.88762f, -0.00000f,
    0.00401f, -0.00401f, 1.00000f,
)
private val VIENOT_DEUTAN = floatArrayOf(
    0.29275f, 0.70725f, 0.00000f,
    0.29275f, 0.70725f, -0.00000f,
    -0.02234f, 0.02234f, 1.00000f,
)
private val BRETTEL_TRITAN_1 = floatArrayOf(
    1.01277f, 0.13548f, -0.14826f,
    -0.01243f, 0.86812f, 0.14431f,
    0.07589f, 0.80500f, 0.11911f,
)
private val BRETTEL_TRITAN_2 = floatArrayOf(
    0.93678f, 0.18979f, -0.12657f,
    0.06154f, 0.81526f, 0.12320f,
    -0.37562f, 1.12767f, 0.24796f,
)
private val BRETTEL_TRITAN_NORMAL = floatArrayOf(0.03901f, -0.02788f, -0.01113f)

private fun simulated(rgb: Rgb, m: FloatArray): Rgb = applied(linearOf(rgb), m)

private fun linearOf(rgb: Rgb) = floatArrayOf(linear(rgb.r), linear(rgb.g), linear(rgb.b))

private fun applied(lin: FloatArray, m: FloatArray): Rgb = Rgb(
    encoded(m[0] * lin[0] + m[1] * lin[1] + m[2] * lin[2]),
    encoded(m[3] * lin[0] + m[4] * lin[1] + m[5] * lin[2]),
    encoded(m[6] * lin[0] + m[7] * lin[1] + m[8] * lin[2]),
)

private fun linear(c: Float): Float = if (c < 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)

private fun encoded(v: Float): Float = when {
    v <= 0f -> 0f
    v >= 1f -> 1f
    v < 0.0031308f -> v * 12.92f
    else -> 1.055f * v.pow(1f / 2.4f) - 0.055f
}

package de.creaflect.actiondraw.colour

import kotlin.math.pow

/**
 * How the room shows its colours: as they are, as their values alone (as a viewer without any
 * colour vision sees them), as one of the three kinds of dichromacy would, or as the milder,
 * anomalous kinds would at a severity. The dichromacies are libDaltonLens's (public domain), as
 * DaltonLens's review recommends them: Viénot 1999 for protanopia and deuteranopia, Brettel 1997
 * for tritanopia — the only valid choice for it; the anomalous kinds are Machado, Oliveira and
 * Fernandes 2009, as colour-science gives their matrices (BSD-3), between the severities given
 * mixed evenly. All of it in linear RGB, since leaving out the sRGB decode makes every colour too
 * dark. Only what is shown changes; a hex copied is always the colour itself.
 */
enum class View(val label: String) {
    NORMAL("As it is"),
    VALUES("Values"),
    PROTANOPIA("Protanopia"),
    DEUTERANOPIA("Deuteranopia"),
    TRITANOPIA("Tritanopia"),
    PROTANOMALY("Protanomaly"),
    DEUTERANOMALY("Deuteranomaly"),
    TRITANOMALY("Tritanomaly"),
    ;

    /** Whether this view has a severity: the anomalous kinds. */
    val graded: Boolean get() = this == PROTANOMALY || this == DEUTERANOMALY || this == TRITANOMALY

    /** [rgb] as this view shows it; [severity] (0..1) for the anomalous kinds. */
    fun of(rgb: Rgb, severity: Float = DEFAULT_SEVERITY): Rgb = when (this) {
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
        PROTANOMALY -> simulated(rgb, machado(MACHADO_PROTAN, severity))
        DEUTERANOMALY -> simulated(rgb, machado(MACHADO_DEUTAN, severity))
        TRITANOMALY -> simulated(rgb, machado(MACHADO_TRITAN, severity))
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

/** The severity the anomalous views start at: moderate. */
const val DEFAULT_SEVERITY = 0.6f

private val IDENTITY = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

/** [table]'s matrix at [severity]: the given ones at 0.2, 0.4 … 1.0, the identity at 0, evenly between. */
private fun machado(table: List<FloatArray>, severity: Float): FloatArray {
    val s = severity.coerceIn(0f, 1f) * 5f
    val i = s.toInt().coerceAtMost(4)
    val t = s - i
    val lo = if (i == 0) IDENTITY else table[i - 1]
    val hi = table[i]
    return FloatArray(9) { lo[it] + (hi[it] - lo[it]) * t }
}

// Machado, Oliveira & Fernandes 2009, from colour-science's CVD_MATRICES_MACHADO2010, at severities
// 0.2, 0.4, 0.6, 0.8 and 1.0, row by row.
private val MACHADO_PROTAN = listOf(
    floatArrayOf(0.734766f, 0.334872f, -0.069637f, 0.051840f, 0.919198f, 0.028963f, -0.004928f, -0.004209f, 1.009137f),
    floatArrayOf(0.539009f, 0.579343f, -0.118352f, 0.082546f, 0.866121f, 0.051332f, -0.007136f, -0.011959f, 1.019095f),
    floatArrayOf(0.385450f, 0.769005f, -0.154455f, 0.100526f, 0.829802f, 0.069673f, -0.007442f, -0.022190f, 1.029632f),
    floatArrayOf(0.259411f, 0.923008f, -0.182420f, 0.110296f, 0.804340f, 0.085364f, -0.006276f, -0.034346f, 1.040622f),
    floatArrayOf(0.152286f, 1.052583f, -0.204868f, 0.114503f, 0.786281f, 0.099216f, -0.003882f, -0.048116f, 1.051998f),
)
private val MACHADO_DEUTAN = listOf(
    floatArrayOf(0.760729f, 0.319078f, -0.079807f, 0.090568f, 0.889315f, 0.020117f, -0.006027f, 0.013325f, 0.992702f),
    floatArrayOf(0.605511f, 0.528560f, -0.134071f, 0.155318f, 0.812366f, 0.032316f, -0.009376f, 0.023176f, 0.986200f),
    floatArrayOf(0.498864f, 0.674741f, -0.173604f, 0.205199f, 0.754872f, 0.039929f, -0.011131f, 0.030969f, 0.980162f),
    floatArrayOf(0.422823f, 0.781057f, -0.203881f, 0.245752f, 0.709602f, 0.044646f, -0.011843f, 0.037423f, 0.974421f),
    floatArrayOf(0.367322f, 0.860646f, -0.227968f, 0.280085f, 0.672501f, 0.047413f, -0.011820f, 0.042940f, 0.968881f),
)
private val MACHADO_TRITAN = listOf(
    floatArrayOf(0.895720f, 0.133330f, -0.029050f, 0.029997f, 0.945400f, 0.024603f, 0.013027f, 0.104707f, 0.882266f),
    floatArrayOf(0.948035f, 0.089490f, -0.037526f, 0.014364f, 0.946792f, 0.038844f, 0.010853f, 0.193991f, 0.795156f),
    floatArrayOf(1.104996f, -0.046633f, -0.058363f, -0.032137f, 0.971635f, 0.060503f, 0.001336f, 0.317922f, 0.680742f),
    floatArrayOf(1.257728f, -0.139648f, -0.118081f, -0.078003f, 0.975409f, 0.102594f, -0.003316f, 0.501214f, 0.502102f),
    floatArrayOf(1.255528f, -0.076749f, -0.178779f, -0.078411f, 0.930809f, 0.147602f, 0.004733f, 0.691367f, 0.303900f),
)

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

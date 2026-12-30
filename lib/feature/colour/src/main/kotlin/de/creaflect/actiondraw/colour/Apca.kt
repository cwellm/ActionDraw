package de.creaflect.actiondraw.colour

import kotlin.math.abs
import kotlin.math.pow

/**
 * APCA, the contrast proposed for WCAG 3 (algorithm 0.0.98G-4g; *APCA in a Nutshell*, Myndex's
 * apca-w3), written from its published constants: a lightness contrast Lc, signed by polarity —
 * positive for dark text on a light ground, negative for light on dark — where twice the number is
 * twice the contrast seen. It is a draft, not a standard; the room shows it beside WCAG 2's ratio
 * as a second opinion, not as a verdict. Checked against the published examples: black on white
 * Lc 106.04, white on black −107.88, #888 on white 63.06, black on #AAA 58.15, #123 on #DEF 91.67.
 */
fun apcaContrast(text: Rgb, background: Rgb): Double {
    var t = screenLuminance(text)
    var b = screenLuminance(background)
    t = if (t > BLACK_THRESHOLD) t else t + (BLACK_THRESHOLD - t).pow(BLACK_CLAMP)
    b = if (b > BLACK_THRESHOLD) b else b + (BLACK_THRESHOLD - b).pow(BLACK_CLAMP)
    if (abs(b - t) < DELTA_Y_MIN) return 0.0
    return if (b > t) {
        val s = (b.pow(NORM_BG) - t.pow(NORM_TXT)) * SCALE_BOW
        if (s < LO_CLIP) 0.0 else (s - LO_BOW_OFFSET) * 100
    } else {
        val s = (b.pow(REV_BG) - t.pow(REV_TXT)) * SCALE_WOB
        if (s > -LO_CLIP) 0.0 else (s + LO_WOB_OFFSET) * 100
    }
}

/** What APCA's simple mode asks of Lc, by what the text is for (*APCA in a Nutshell*). */
enum class ApcaUse(val label: String, val needs: Double) {
    FLUENT("body text, preferred", 90.0),
    BODY("body text", 75.0),
    CONTENT("other content text", 60.0),
    LARGE("headlines, large text", 45.0),
    SPOT("placeholder text, icons", 30.0),
    NON_TEXT("must be seen at all", 15.0),
    ;

    /** Whether [lc] — either polarity — is enough for this use. */
    fun passes(lc: Double): Boolean = abs(lc) >= needs
}

/** The most demanding use [lc] is enough for, or null when it is below the least. */
fun apcaUseOf(lc: Double): ApcaUse? = ApcaUse.entries.firstOrNull { it.passes(lc) }

/** APCA's screen luminance: a plain 2.4 power on each channel, no linear toe. */
private fun screenLuminance(c: Rgb): Double =
    0.2126729 * c.r.toDouble().pow(2.4) + 0.7151522 * c.g.toDouble().pow(2.4) + 0.0721750 * c.b.toDouble().pow(2.4)

private const val NORM_BG = 0.56
private const val NORM_TXT = 0.57
private const val REV_TXT = 0.62
private const val REV_BG = 0.65
private const val BLACK_THRESHOLD = 0.022
private const val BLACK_CLAMP = 1.414
private const val LO_CLIP = 0.1
private const val DELTA_Y_MIN = 0.0005
private const val SCALE_BOW = 1.14
private const val LO_BOW_OFFSET = 0.027
private const val SCALE_WOB = 1.14
private const val LO_WOB_OFFSET = 0.027

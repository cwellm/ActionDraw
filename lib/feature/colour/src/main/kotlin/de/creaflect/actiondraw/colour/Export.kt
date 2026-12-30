package de.creaflect.actiondraw.colour

import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

/** The files a palette can be saved as, as the tools that read them name them. */
enum class PaletteFormat(val label: String, val extension: String) {
    GPL("GIMP or Krita palette", "gpl"),
    ASE("Adobe swatch exchange", "ase"),
    ACO("Photoshop swatches", "aco"),
    CSS("CSS variables", "css"),
    PNG("Swatch sheet (PNG)", "png"),
}

/** A palette as it goes out: its name and its colours, in order. */
data class NamedPalette(val name: String, val colours: List<Rgb>)

/** [palettes] in [format], as the bytes of a file. */
fun encode(format: PaletteFormat, palettes: List<NamedPalette>): ByteArray = when (format) {
    PaletteFormat.GPL -> gpl(palettes)
    PaletteFormat.ASE -> ase(palettes)
    PaletteFormat.ACO -> aco(palettes)
    PaletteFormat.CSS -> css(palettes)
    PaletteFormat.PNG -> swatchSheet(palettes)
}

/** GIMP's palette, which Krita and Inkscape read too: a header, then a line `R G B<tab>name` per colour. */
fun gpl(palettes: List<NamedPalette>): ByteArray = buildString {
    append("GIMP Palette\n")
    append("Name: ").append(palettes.joinToString(" + ") { it.name }).append('\n')
    append("Columns: ").append(palettes.maxOfOrNull { it.colours.size } ?: 0).append('\n')
    append("#\n")
    for (p in palettes) {
        append("# ").append(p.name).append('\n')
        for (c in p.colours) append("%3d %3d %3d\t%s".format(c.red, c.green, c.blue, c.hex)).append('\n')
    }
}.toByteArray(Charsets.UTF_8)

/**
 * Adobe's swatch exchange (ASE, version 1.0), big-endian: `ASEF`, the version, the number of blocks,
 * then per palette a group start, a colour entry per colour (its name in UTF-16, `RGB `, three
 * floats, a normal colour) and a group end.
 */
fun ase(palettes: List<NamedPalette>): ByteArray {
    val out = ByteArrayOutputStream()
    DataOutputStream(out).use { data ->
        data.writeBytes("ASEF")
        data.writeShort(1)
        data.writeShort(0)
        data.writeInt(palettes.sumOf { it.colours.size + 2 })
        for (p in palettes) {
            val name = utf16Name(p.name)
            data.writeShort(0xC001)
            data.writeInt(2 + name.size)
            data.writeShort(p.name.length + 1)
            data.write(name)
            for (c in p.colours) {
                val label = utf16Name(c.hex)
                data.writeShort(0x0001)
                data.writeInt(2 + label.size + 4 + 12 + 2)
                data.writeShort(c.hex.length + 1)
                data.write(label)
                data.writeBytes("RGB ")
                data.writeFloat(c.red / 255f)
                data.writeFloat(c.green / 255f)
                data.writeFloat(c.blue / 255f)
                data.writeShort(2)
            }
            data.writeShort(0xC002)
            data.writeInt(0)
        }
    }
    return out.toByteArray()
}

/**
 * Photoshop's swatches (ACO): a version 1 section of RGB colours at 16 bits a channel, then the same
 * as version 2, each colour followed by its name in UTF-16 — older Photoshops read the first,
 * newer ones the second.
 */
fun aco(palettes: List<NamedPalette>): ByteArray {
    val colours = palettes.flatMap { p -> p.colours.map { "${p.name} ${it.hex}" to it } }
    val out = ByteArrayOutputStream()
    DataOutputStream(out).use { data ->
        for (version in 1..2) {
            data.writeShort(version)
            data.writeShort(colours.size)
            for ((name, c) in colours) {
                data.writeShort(0)
                data.writeShort(c.red * 257)
                data.writeShort(c.green * 257)
                data.writeShort(c.blue * 257)
                data.writeShort(0)
                if (version == 2) {
                    data.writeInt(name.length + 1)
                    data.write(utf16Name(name))
                }
            }
        }
    }
    return out.toByteArray()
}

/** CSS custom properties, one per colour, named after the palette: `--palette-a-1: #3A6EA6;`. */
fun css(palettes: List<NamedPalette>): ByteArray = buildString {
    append("/* Colours from ActionDraw */\n:root {\n")
    for (p in palettes) {
        val key = p.name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "palette" }
        p.colours.forEachIndexed { i, c -> append("  --").append(key).append('-').append(i + 1).append(": ").append(c.hex).append(";\n") }
    }
    append("}\n")
}.toByteArray(Charsets.UTF_8)

/** A name as ASE and ACO keep it: UTF-16, big-endian, ended by a zero. */
private fun utf16Name(text: String): ByteArray = (text + "\u0000").toByteArray(Charsets.UTF_16BE)

/**
 * The palettes as a picture to pin or send: a row per palette, its name over it, each colour a
 * square with its hex and RGB written under it, on white.
 */
fun swatchSheet(palettes: List<NamedPalette>): ByteArray {
    val columns = palettes.maxOfOrNull { it.colours.size }?.coerceAtLeast(1) ?: 1
    val width = SHEET_PAD * 2 + columns * SHEET_CELL + (columns - 1) * SHEET_GAP
    val rowHeight = SHEET_TITLE + SHEET_CELL + SHEET_LABELS + SHEET_GAP
    val height = SHEET_PAD * 2 + palettes.size.coerceAtLeast(1) * rowHeight
    val surface = Surface.makeRasterN32Premul(width, height)
    val canvas = surface.canvas
    val typeface = FontMgr.default.matchFamilyStyle(null, FontStyle.NORMAL)
    val titleFont = Font(typeface, 22f)
    val labelFont = Font(typeface, 15f)
    val ink = Paint().apply { color = 0xFF27221D.toInt() }
    val quiet = Paint().apply { color = 0xFF6A6054.toInt() }
    val frame = Paint().apply {
        color = 0x33000000
        mode = org.jetbrains.skia.PaintMode.STROKE
        strokeWidth = 1f
    }
    canvas.clear(0xFFFFFFFF.toInt())
    palettes.forEachIndexed { row, p ->
        val top = SHEET_PAD + row * rowHeight
        canvas.drawString(p.name, SHEET_PAD.toFloat(), top + 24f, titleFont, ink)
        p.colours.forEachIndexed { i, c ->
            val x = (SHEET_PAD + i * (SHEET_CELL + SHEET_GAP)).toFloat()
            val y = (top + SHEET_TITLE).toFloat()
            val cell = Rect.makeXYWH(x, y, SHEET_CELL.toFloat(), SHEET_CELL.toFloat())
            canvas.drawRect(cell, Paint().apply { color = c.argb })
            canvas.drawRect(cell, frame)
            canvas.drawString(c.hex, x, y + SHEET_CELL + 20f, labelFont, ink)
            canvas.drawString(c.channels, x, y + SHEET_CELL + 40f, labelFont, quiet)
        }
    }
    val image = surface.makeImageSnapshot()
    return image.encodeToData(EncodedImageFormat.PNG)!!.bytes.also {
        image.close()
        surface.close()
    }
}

private const val SHEET_PAD = 32
private const val SHEET_CELL = 120
private const val SHEET_GAP = 16
private const val SHEET_TITLE = 36
private const val SHEET_LABELS = 50

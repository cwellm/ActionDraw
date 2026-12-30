package de.creaflect.actiondraw.colour

import org.jetbrains.skia.Image
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The palette files, read back as the programs that open them would read them. */
class ExportTest {
    private val palettes = listOf(
        NamedPalette("Palette A", listOf(Rgb.parseHex("#3A6EA6")!!, Rgb.parseHex("#FF0000")!!)),
        NamedPalette("Palette B", listOf(Rgb.parseHex("#FFFFFF")!!)),
    )

    @Test
    fun gplIsGimpsPalette() {
        val lines = gpl(palettes).toString(Charsets.UTF_8).lines()
        assertEquals("GIMP Palette", lines[0])
        assertEquals("Name: Palette A + Palette B", lines[1])
        assertEquals("Columns: 2", lines[2])
        val colours = lines.filter { it.isNotBlank() && !it.startsWith("#") && it.first().let { c -> c == ' ' || c.isDigit() } }
        assertEquals(listOf(" 58 110 166\t#3A6EA6", "255   0   0\t#FF0000", "255 255 255\t#FFFFFF"), colours)
    }

    @Test
    fun aseIsAdobesSwatchExchange() {
        val data = DataInputStream(ByteArrayInputStream(ase(palettes)))
        assertEquals("ASEF", String(ByteArray(4).also(data::readFully)))
        assertEquals(1, data.readShort().toInt())
        assertEquals(0, data.readShort().toInt())
        assertEquals(3 + 4, data.readInt(), "a group start and end per palette, an entry per colour")
        val seen = mutableListOf<String>()
        repeat(7) {
            val type = data.readShort().toInt() and 0xFFFF
            val length = data.readInt()
            val block = ByteArray(length).also(data::readFully)
            when (type) {
                0xC001 -> seen += "group " + nameOf(block)
                0x0001 -> {
                    val name = nameOf(block)
                    val rest = DataInputStream(ByteArrayInputStream(block, 2 + (name.length + 1) * 2, block.size))
                    assertEquals("RGB ", String(ByteArray(4).also(rest::readFully)))
                    val r = rest.readFloat()
                    val g = rest.readFloat()
                    val b = rest.readFloat()
                    assertEquals(2, rest.readShort().toInt(), "a normal colour")
                    seen += "%s %.3f %.3f %.3f".format(java.util.Locale.ROOT, name, r, g, b)
                }
                0xC002 -> seen += "end"
            }
        }
        assertEquals(
            listOf("group Palette A", "#3A6EA6 0.227 0.431 0.651", "#FF0000 1.000 0.000 0.000", "end", "group Palette B", "#FFFFFF 1.000 1.000 1.000", "end"),
            seen,
        )
        assertEquals(-1, data.read(), "and nothing after")
    }

    private fun nameOf(block: ByteArray): String {
        val chars = ((block[0].toInt() and 0xFF) shl 8) or (block[1].toInt() and 0xFF)
        return String(block, 2, (chars - 1) * 2, Charsets.UTF_16BE)
    }

    @Test
    fun acoIsPhotoshopsSwatchesInBothVersions() {
        val data = DataInputStream(ByteArrayInputStream(aco(palettes)))
        for (version in 1..2) {
            assertEquals(version, data.readShort().toInt())
            assertEquals(3, data.readShort().toInt())
            val first = IntArray(5) { data.readShort().toInt() and 0xFFFF }
            assertEquals(listOf(0, 58 * 257, 110 * 257, 166 * 257, 0), first.toList(), "RGB at 16 bits a channel")
            if (version == 2) {
                val length = data.readInt()
                assertEquals("Palette A #3A6EA6", String(ByteArray(length * 2).also(data::readFully), Charsets.UTF_16BE).dropLast(1))
            }
            repeat(2) {
                repeat(5) { data.readShort() }
                if (version == 2) data.readFully(ByteArray(data.readInt() * 2))
            }
        }
        assertEquals(-1, data.read())
    }

    @Test
    fun cssHasAVariablePerColour() {
        val text = css(palettes).toString(Charsets.UTF_8)
        assertTrue(text.contains("--palette-a-1: #3A6EA6;"), text)
        assertTrue(text.contains("--palette-a-2: #FF0000;"), text)
        assertTrue(text.contains("--palette-b-1: #FFFFFF;"), text)
    }

    @Test
    fun theSwatchSheetIsAPictureOfTheColours() {
        val image = Image.makeFromEncoded(swatchSheet(palettes))
        assertEquals(32 * 2 + 2 * 120 + 16, image.width, "as wide as the longest palette")
        assertEquals(32 * 2 + 2 * (36 + 120 + 50 + 16), image.height, "a row per palette")
        val bitmap = org.jetbrains.skia.Bitmap()
        bitmap.allocN32Pixels(image.width, image.height)
        image.readPixels(bitmap)
        // The middle of the first colour's square is that colour.
        assertEquals(0xFF3A6EA6.toInt(), bitmap.getColor(32 + 60, 32 + 36 + 60))
        assertEquals(0xFFFFFFFF.toInt(), bitmap.getColor(4, 4), "on white")
    }
}

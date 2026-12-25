package de.robinrehbein.punkt.ui.theme

import java.awt.Color
import java.awt.Font
import java.awt.font.FontRenderContext
import java.awt.image.BufferedImage
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Hält fest, wofür es die eigenen Ziffern gibt: Keine sieht aus wie eine andere oder wie ein Buchstabe. */
class ScoreDigitsTest {

    private val root = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }
    private val fontDir = "ui/src/commonMain/composeResources/font"
    private val digits = load("$fontDir/score_digits.ttf")
    private val bytesized = load("$fontDir/bytesized_regular.ttf")

    private fun load(path: String): Font =
        Font.createFont(Font.TRUETYPE_FONT, File(root, path)).deriveFont(SIZE)

    /** Das Zeichen im Schriftraster: gefüllte Zellen als (Spalte, Reihe). */
    private fun cells(font: Font, char: Char): Set<Pair<Int, Int>> {
        val image = BufferedImage(COLS * CELL, ROWS * CELL, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        g.font = font
        g.color = Color.WHITE
        // Zwei Zellen Rand links, Grundlinie unter der achten Reihe.
        g.drawString(char.toString(), 2 * CELL, 8 * CELL)
        g.dispose()
        return buildSet {
            for (c in 0 until COLS) for (r in 0 until ROWS) {
                val rgb = image.getRGB(c * CELL + CELL / 2, r * CELL + CELL / 2)
                if (rgb and 0xFF > 127) add(c to r)
            }
        }
    }

    /** Von außen nicht erreichbare leere Flächen. */
    private fun holes(filled: Set<Pair<Int, Int>>): Int {
        val open = (0 until COLS).flatMap { c -> (0 until ROWS).map { c to it } }
            .filterNot { it in filled }.toMutableSet()
        var areas = 0
        while (open.isNotEmpty()) {
            areas++
            val queue = ArrayDeque(listOf(open.first().also { open.remove(it) }))
            while (queue.isNotEmpty()) {
                val (c, r) = queue.removeFirst()
                listOf(c + 1 to r, c - 1 to r, c to r + 1, c to r - 1)
                    .filter { open.remove(it) }
                    .forEach { queue.addLast(it) }
            }
        }
        return areas - 1
    }

    @Test
    fun dieAchtHatZweiLoecher() {
        assertEquals(1, holes(cells(bytesized, '8')), "Bytesized hat dazugelernt — braucht es die Datei noch?")
        assertEquals(2, holes(cells(digits, '8')))
        assertEquals(1, holes(cells(digits, '0')))
        assertEquals(1, holes(cells(digits, '6')))
        assertEquals(1, holes(cells(digits, '9')))
    }

    @Test
    fun jedeZifferIstEindeutig() {
        val shapes = ('0'..'9').associateWith { cells(digits, it) }
        shapes.forEach { (char, shape) -> assertTrue(shape.isNotEmpty(), "$char ist leer") }
        assertEquals(10, shapes.values.toSet().size)
        assertTrue(cells(bytesized, 'd') != shapes['8'] && cells(bytesized, 'b') != shapes['6'])
    }

    @Test
    fun laufweiteUndZeileWieBytesized() {
        // Die Anzeigen rechnen ihre Größen mit den Maßen von Bytesized.
        val context = FontRenderContext(null, false, true)
        for (char in '0'..'9') {
            assertEquals(
                bytesized.getStringBounds(char.toString(), context).width,
                digits.getStringBounds(char.toString(), context).width,
                "Laufweite von $char"
            )
        }
        val old = bytesized.getLineMetrics("0", context)
        val new = digits.getLineMetrics("0", context)
        assertEquals(old.ascent, new.ascent)
        assertEquals(old.descent, new.descent)
    }

    @Test
    fun telefonUndUhrTeilenDieselbenZiffern() {
        assertContentEquals(
            File(root, "$fontDir/score_digits.ttf").readBytes(),
            File(root, "wear/src/main/res/font/score_digits.ttf").readBytes()
        )
    }

    private companion object {
        /** 16 Einheiten je Geviert, zwei je Schriftpixel: acht Zellen je Geviert. */
        const val CELL = 10
        const val SIZE = 8f * CELL
        const val COLS = 8
        const val ROWS = 11
    }
}

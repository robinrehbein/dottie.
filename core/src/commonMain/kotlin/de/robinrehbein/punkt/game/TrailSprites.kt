package de.robinrehbein.punkt.game

/** Womit ein Feld einer Spur-Figur gefüllt wird. */
internal enum class TrailInk { OUTLINE, BODY, SHADE, LIGHT }

/**
 * Eine kleine Pixelfigur der Spuren, abgelegt als waagerechte Läufe.
 * `o` Kontur, `c` Körper, `s` Schatten, `w` Licht, `.` leer.
 *
 * Kein Feld wird doppelt gemalt — sonst wären halb durchsichtige Figuren
 * an den Überlappungen dunkler.
 */
internal class TrailSprite(vararg lines: String) {
    val rows: Int = lines.size
    val cols: Int = lines.maxOf { it.length }

    /** Je Lauf vier Werte: Spalte, Zeile, Länge, [TrailInk.ordinal]. */
    val runs: IntArray

    init {
        val out = ArrayList<Int>()
        lines.forEachIndexed { row, line ->
            var col = 0
            while (col < line.length) {
                val ch = line[col]
                var end = col + 1
                while (end < line.length && line[end] == ch) end++
                val ink = when (ch) {
                    'o' -> TrailInk.OUTLINE
                    'c' -> TrailInk.BODY
                    's' -> TrailInk.SHADE
                    'w' -> TrailInk.LIGHT
                    '.' -> null
                    else -> error("Unbekannte Tinte '$ch'")
                }
                if (ink != null) {
                    out += col
                    out += row
                    out += end - col
                    out += ink.ordinal
                }
                col = end
            }
        }
        runs = out.toIntArray()
    }
}

/** Alle Figuren der Spuren, je Motiv von klein nach groß. */
internal object TrailSprites {

    val STAR = arrayOf(
        TrailSprite(
            ".o.",
            "owo",
            ".o."
        ),
        TrailSprite(
            "..o..",
            ".oco.",
            "ocwco",
            ".oco.",
            "..o.."
        ),
        TrailSprite(
            "...o...",
            "..owo..",
            "oowccoo",
            "occccso",
            ".occso.",
            "ocsocso",
            ".oo.oo."
        ),
        TrailSprite(
            "....o....",
            "...owo...",
            "...occo..",
            "ooowccooo",
            "ocwccccso",
            ".occccso.",
            ".occcsso.",
            "occsoccso",
            "ooo...ooo"
        )
    )

    val HEART = arrayOf(
        TrailSprite(
            "oo.oo",
            "ocoso",
            "occso",
            ".oso.",
            "..o.."
        ),
        TrailSprite(
            ".oo.oo.",
            "owcocso",
            "occccso",
            ".occso.",
            "..oso..",
            "...o..."
        ),
        TrailSprite(
            ".ooo.ooo.",
            "occcoccso",
            "owwccccso",
            "owcccccso",
            ".occccso.",
            "..occso..",
            "...oso...",
            "....o...."
        )
    )

    /** Je Größe zwei Bilder: Die Spitze züngelt nach links und rechts. */
    val FLAME = arrayOf(
        TrailSprite(
            "..o..",
            ".oco.",
            ".ocso",
            "ocwco",
            ".ooo."
        ),
        TrailSprite(
            "..o..",
            ".oco.",
            "osco.",
            "ocwco",
            ".ooo."
        ),
        TrailSprite(
            "..o....",
            "..oo.o.",
            ".occoo.",
            ".occcso",
            "occwcso",
            "ocwwwco",
            "ocwwwco",
            ".ooooo."
        ),
        TrailSprite(
            "....o..",
            ".o.oo..",
            ".oocco.",
            "osccco.",
            "oscwcco",
            "ocwwwco",
            "ocwwwco",
            ".ooooo."
        ),
        TrailSprite(
            "...o.....",
            "...oo..o.",
            "..oco.oo.",
            ".occcoco.",
            ".occcccso",
            "occcwccso",
            "occwwwcso",
            "ocwwwwwco",
            "ocwwwwwco",
            ".ooooooo."
        ),
        TrailSprite(
            ".....o...",
            ".o..oo...",
            ".oo.oco..",
            ".ococcco.",
            "osccccco.",
            "osccwccco",
            "oscwwwcco",
            "ocwwwwwco",
            "ocwwwwwco",
            ".ooooooo."
        )
    )

    val ICE = arrayOf(
        TrailSprite(
            ".o.",
            "owo",
            "oso",
            ".o."
        ),
        TrailSprite(
            "..o..",
            ".owo.",
            "owcso",
            "owcso",
            "owcso",
            ".oso.",
            "..o.."
        ),
        // Eine Druse: großer Kristall, zwei kleine an seinem Fuß
        TrailSprite(
            "....o....",
            "...owo...",
            "..owcso..",
            "..owcso.o",
            "o.owcsoso",
            "owowcsoso",
            "owowcsoso",
            "ocowcsoso",
            ".oocssoo.",
            "...ooo..."
        )
    )

    val PLANET = TrailSprite(
        "...ooooo...",
        "..occccso..",
        ".occcccsso.",
        "ooccccwwwwo",
        "owwwwwwssoo",
        "ooccccssso.",
        ".occccssso.",
        "..osssso...",
        "...oooo...."
    )
    val MOON = TrailSprite(
        ".ooo.",
        "owcco",
        "occso",
        "ocsso",
        ".ooo."
    )

    /** Dottie als Schatten: seine Kugel (13×13) mit zwei glimmenden Augen. */
    val SHADOW = TrailSprite(
        "....ooooo....",
        "..oocccccoo..",
        ".occcccccsso.",
        ".occcccccsso.",
        "occcccccsssso",
        "occwwccwwssso",
        "occwwccwwssso",
        "occcccccsssso",
        "occccccssssso",
        ".occccssssso.",
        ".occcsssssso.",
        "..oosssssoo..",
        "....ooooo...."
    )
}

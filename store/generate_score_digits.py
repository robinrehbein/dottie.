#!/usr/bin/env python3
"""Baut die Ziffern der großen Punktzahlen (score_digits.ttf).

Bytesized zeichnet Ziffern nur 3x4 Pixel groß. Darin ist für die zwei Löcher
der 8 kein Platz: 68 liest sich als „bd“. Für die Zahl, um die es im Spiel
geht, reicht das nicht — die großen Punktzahlen bekommen darum eigene Ziffern
mit 3x5 Pixeln. In Textzeilen bleiben die von Bytesized, weil sie dort gleich
hoch wie die Buchstaben sind.

Grundlage ist Bytesized (SIL OFL 1.1, die Lizenz steht weiter in der
Namenstabelle); Raster, Laufweite und Zeilenmaße bleiben gleich, damit
Größen und Umbruch der Anzeigen weiter stimmen.

Aufruf: python3 store/generate_score_digits.py   (braucht fonttools)
"""
import os

from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.subset import Options, Subsetter
from fontTools.ttLib import TTFont

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SOURCE = os.path.join(REPO, "ui/src/commonMain/composeResources/font/bytesized_regular.ttf")
TARGETS = [
    os.path.join(REPO, "ui/src/commonMain/composeResources/font/score_digits.ttf"),
    # Kopie, weil :wear nicht von :ui abhängt (siehe WearType.kt).
    os.path.join(REPO, "wear/src/main/res/font/score_digits.ttf"),
]

DIGITS = {
    "zero": "### #.# #.# #.# ###",
    "one": "##. .#. .#. .#. ###",
    "two": "### ..# ### #.. ###",
    "three": "### ..# .## ..# ###",
    "four": "#.# #.# ### ..# ..#",
    "five": "### #.. ### ..# ###",
    "six": "### #.. ### #.# ###",
    "seven": "### ..# ..# .#. .#.",
    "eight": "### #.# ### #.# ###",
    "nine": "### #.# ### ..# ###",
}

# Ein Schriftpixel sind zwei Einheiten; die unterste Reihe beginnt wie bei
# Bytesized eine Reihe unter der Grundlinie.
PIXEL = 2
BOTTOM = -2


def glyph(rows):
    pen = TTGlyphPen(None)
    for index, row in enumerate(rows):
        top = BOTTOM + PIXEL * (len(rows) - index)
        x = 0
        while x < len(row):
            if row[x] != "#":
                x += 1
                continue
            end = x
            while end < len(row) and row[end] == "#":
                end += 1
            pen.moveTo((PIXEL * x, top - PIXEL))
            pen.lineTo((PIXEL * x, top))
            pen.lineTo((PIXEL * end, top))
            pen.lineTo((PIXEL * end, top - PIXEL))
            pen.closePath()
            x = end
    return pen.glyph()


def main():
    font = TTFont(SOURCE, recalcTimestamp=False)
    options = Options()
    options.name_IDs = ["*"]
    options.drop_tables += ["GSUB"]
    subsetter = Subsetter(options)
    subsetter.populate(text="0123456789")
    subsetter.subset(font)
    for name, rows in DIGITS.items():
        font["glyf"][name] = glyph(rows.split())
    names = {1: "Dottie Score Digits", 3: "1.000;NONE;DottieScoreDigits-Regular",
             4: "Dottie Score Digits Regular", 6: "DottieScoreDigits-Regular"}
    for record in font["name"].names:
        if record.nameID in names:
            record.string = names[record.nameID]
    for target in TARGETS:
        font.save(target)
        print(os.path.relpath(target, REPO))


if __name__ == "__main__":
    main()

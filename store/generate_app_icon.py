#!/usr/bin/env python3
"""Zeichnet das App-Icon von DOTTIE. und schreibt es überall hin:

- play_store_512.png (Play Store)
- ios/.../AppIcon1024.png
- app|wear/src/main/res/mipmap-*/ic_launcher*.png (15 Dateien je Modul)

Motiv: Dottie mit Regenbogenspur auf der Bahn, grüne Zone voraus, Tageshimmel.
Alles liegt auf einem 64x64-Pixelraster. Das adaptive Icon nutzt 96x96, davon
sind die inneren 64x64 (72 von 108 dp) sichtbar; Himmel und Wolken laufen
außen weiter, damit beim Verschieben des Launchers kein Rand auftaucht.
"""

import math
import os

from PIL import Image

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

N = 64
PAD = 16
CX, CY, R = 31.5, 35.5, 20.5
DOTTIE_DEG, DOTTIE_R = -60, 11.6

OUTLINE = (0x53, 0x39, 0x46)
GLOW = (255, 243, 184)
SKY = [(0, (78, 176, 214)), (16, (78, 192, 202)), (34, (112, 208, 210)), (48, (156, 226, 218))]
CLOUD = (232, 250, 250)
SAND = ((240, 232, 180), (212, 202, 128), (174, 164, 96))
GREEN_BIG = ((200, 246, 140), (158, 232, 90), (88, 160, 34))
GREEN_SMALL = ((168, 226, 112), (120, 196, 52), (74, 142, 28))
RAINBOW = ((255, 78, 92), (255, 154, 60), (255, 224, 76), (78, 180, 255), (176, 108, 255))

# Linke obere Ecken; gleichmäßig auf der Bahn, keine zwei berühren sich.
BEADS = ((28, 53), (21, 52), (15, 48), (11, 42), (9, 35), (9, 28))
# (Winkel, Kantenlänge), von außen nach innen gezeichnet: der große liegt oben.
ZONE = ((-8, 6), (71, 6), (9, 8), (53, 8), (31, 10))
TRAIL_SPAN, TRAIL_HALF = 104, 7.5

DENSITIES = [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]


def rect(im, x, y, w, h, c):
    im.paste(c + (255,), (x, y, x + w, y + h))


def on_track(deg):
    a = math.radians(deg)
    return CX + R * math.cos(a), CY + R * math.sin(a)


def draw_back():
    """Himmel und Wolken auf 96x96; der sichtbare Teil beginnt bei PAD."""
    size = N + 2 * PAD
    im = Image.new("RGBA", (size, size), SKY[0][1] + (255,))
    for y, c in SKY[1:]:
        rect(im, 0, PAD + y, size, size, c)
    for x, y, w in ((0, 57, 13), (0, 60, 20), (3, 54, 6), (49, 59, 15), (54, 56, 10)):
        left = 0 if x == 0 else PAD + x
        right = size if x + w == N else PAD + x + w
        rect(im, left, PAD + y, right - left, size, CLOUD)
    return im


def draw_block(im, x, y, s, shades):
    light, mid, dark = shades
    rect(im, x, y, s, s, OUTLINE)
    rect(im, x + 1, y + 1, s - 2, s - 2, mid)
    rect(im, x + 1, y + 1, s - 2, 1, light)
    rect(im, x + 1, y + 1, 1, s - 2, light)
    rect(im, x + 1, y + s - 2, s - 2, 1, dark)
    rect(im, x + s - 2, y + 1, 1, s - 2, dark)
    if s >= 9:
        rect(im, x + 2, y + 2, 2, 1, (236, 255, 205))


def draw_zone(im):
    blocks = []
    for deg, s in ZONE:
        x, y = on_track(deg)
        blocks.append((math.floor(x - s / 2 + 0.5), math.floor(y - s / 2 + 0.5), s))
    for x, y, s in blocks:
        if s >= 8:
            rect(im, x - 1, y - 1, s + 2, s + 2, GLOW)
    for x, y, s in blocks:
        draw_block(im, x, y, s, GREEN_BIG if s >= 8 else GREEN_SMALL)


def draw_rainbow(im):
    px = {}
    for y in range(N):
        for x in range(N):
            behind = (DOTTIE_DEG - math.degrees(math.atan2(y - CY, x - CX))) % 360
            depth = R + TRAIL_HALF - math.hypot(x - CX, y - CY)
            stripe = int(depth // (2 * TRAIL_HALF / 5))
            # Innere Streifen enden früher, so läuft die Spur spitz aus.
            if depth >= 0 and stripe < 5 and behind < TRAIL_SPAN * (1 - 0.12 * stripe):
                px[x, y] = RAINBOW[stripe]
    for x, y in px:
        for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            if (x + i, y + j) not in px:
                rect(im, x + i, y + j, 1, 1, OUTLINE)
    for (x, y), c in px.items():
        rect(im, x, y, 1, 1, c)


def draw_dottie(im):
    cx, cy = (round(v) for v in on_track(DOTTIE_DEG))
    r = DOTTIE_R
    for y in range(-12, 13):
        for x in range(-12, 13):
            d = math.hypot(x, y)
            if d > r + 0.1:
                continue
            s = (x * 0.75 + y) / r
            if d > r - 1.35:
                c = OUTLINE
            elif s < -0.72:
                c = (255, 232, 140)
            elif s < -0.25:
                c = (255, 222, 98)
            elif s < 0.42:
                c = (255, 214, 66)
            elif s < 0.86:
                c = (246, 168, 34)
            else:
                c = (200, 136, 62)
            rect(im, cx + x, cy + y, 1, 1, c)
    rect(im, cx - 6, cy - 7, 3, 3, GLOW)
    rect(im, cx - 6, cy - 7, 2, 2, (255, 255, 255))
    rect(im, cx + 1, cy - 6, 8, 8, (255, 255, 255))
    rect(im, cx + 1, cy + 1, 8, 1, (214, 222, 226))
    rect(im, cx + 5, cy - 4, 4, 4, OUTLINE)


def draw_fore():
    """Nur das Motiv, durchsichtiger Grund, 64x64."""
    im = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    for x, y in BEADS:
        draw_block(im, x, y, 5, SAND)
    draw_zone(im)
    draw_rainbow(im)
    draw_dottie(im)
    return im


def scaled(im, px):
    """Erst ganzzahlig hoch, dann sauber herunter: Pixel bleiben gleich groß."""
    up = im.width * math.ceil(4 * px / im.width)
    return im.resize((up, up), Image.NEAREST).resize((px, px), Image.BOX)


def save(im, *path):
    out = os.path.join(REPO, *path)
    im.save(out, optimize=True)
    print("->", os.path.relpath(out, REPO))


def main():
    back = draw_back()
    fore = Image.new("RGBA", back.size, (0, 0, 0, 0))
    fore.paste(draw_fore(), (PAD, PAD))
    icon = Image.alpha_composite(back, fore).crop((PAD, PAD, PAD + N, PAD + N))

    save(icon.convert("RGB").resize((512, 512), Image.NEAREST), "play_store_512.png")
    save(
        icon.convert("RGB").resize((1024, 1024), Image.NEAREST),
        "ios", "Dottie", "Resources", "Assets.xcassets", "AppIcon.appiconset", "AppIcon1024.png",
    )
    for module in ("app", "wear"):
        for density, px in DENSITIES:
            res = (module, "src", "main", "res", f"mipmap-{density}")
            save(scaled(icon, px), *res, "ic_launcher.png")
            adaptive = px * 108 // 48
            save(scaled(back, adaptive).convert("RGB"), *res, "ic_launcher_adaptive_back.png")
            save(scaled(fore, adaptive), *res, "ic_launcher_adaptive_fore.png")


if __name__ == "__main__":
    main()

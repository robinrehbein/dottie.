#!/usr/bin/env python3
"""Baut die Play-Store-Assets aus echten Bildschirmen des Spiels.

Die Rohbilder rendert `StoreShots` (ui/src/jvmTest) aus dem echten
GameScreen, von einem Bot gespielt — nichts daran ist nachgezeichnet.
Dieses Skript legt nur die Werbe-Zeile darüber und setzt das Bild als
Karte auf den Himmel des Motivs:

    SHOTS_DIR=$PWD/build/store-shots ./gradlew :ui:jvmTest \\
        --tests '*StoreShots*' --rerun
    SHOTS_DIR=$PWD/build/store-shots ./gradlew :wear:testDebugUnitTest \\
        --tests '*WearStoreShots*' --rerun
    python3 store/compose_store_assets.py build/store-shots/store

Ergebnis:
  store/screenshots/{de,en,es,pt,fr}/0N-*.png   1080x1920, je 7 Motive
  store/screenshots/wear/<sprache>/wear-0N-*.png 454x454, je 5 Motive

Die Feature-Grafiken baut store/generate_brand_assets.py.

Die Werbe-Zeilen stehen in Silkscreen Bold (SIL OFL, store/fonts/): Der
Bytesized-Font des Spiels rendert M wie N und W wie V, und auf einem
Store-Bild muss die Zeile beim ersten Blick sitzen. Im Spiel selbst
ändert sich nichts.

Was Play verlangt, halten die Bilder ein: 9:16 (Uhr 1:1),
PNG ohne Alphakanal, kein Geräterahmen.
"""

import json
import os
import sys

from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(HERE)
CAPTION_FONT = os.path.join(HERE, "fonts", "Silkscreen-Bold.ttf")

W, H = 1080, 1920
OUTLINE = (0x52, 0x3A, 0x4B)  # Konturfarbe des Spiels
SHADOW = (0x2A, 0x1E, 0x2A)
WHITE = (0xFF, 0xFF, 0xFF)
YELLOW = (0xFF, 0xD9, 0x3C)

# Motiv -> (Zeile 1, Zeile 2) je Sprache. {skins}, {scenes}, {sounds},
# {twists} kommen aus counts.json, also aus dem Code.
CAPTIONS = {
    "de": {
        "01-gameplay": ("EIN TAP.", "PERFEKT ODER VORBEI."),
        "02-bomben": ("NIE AUF BOMBEN TIPPEN!", "{twists} TWISTS HALTEN DICH WACH"),
        "03-nebel": ("DER PUNKT VERSCHWINDET.", "TRIFF BLIND FÜR BONUS"),
        "04-knapp": ("SO KNAPP.", "NOCH EINMAL!"),
        "05-daily": ("JEDEN TAG EIN NEUER LAUF", "GLEICH FÜR ALLE. WER IST BESSER?"),
        "06-tempo": ("SCHNELLER. LANGSAMER.", "BIS IN DEN WELTRAUM"),
        "07-sammlung": ("{skins} VÖGEL ZUM SAMMELN", "{scenes} WELTEN · {sounds} KLANGWELTEN"),
    },
    "en": {
        "01-gameplay": ("ONE TAP.", "PERFECT OR OVER."),
        "02-bomben": ("NEVER TAP A BOMB!", "{twists} TWISTS KEEP YOU SHARP"),
        "03-nebel": ("THE DOT DISAPPEARS.", "HIT IT BLIND FOR A BONUS"),
        "04-knapp": ("SO CLOSE.", "ONE MORE TRY!"),
        "05-daily": ("A NEW RUN EVERY DAY", "SAME FOR EVERYONE. WHO WINS?"),
        "06-tempo": ("FASTER. SLOWER.", "ALL THE WAY TO SPACE"),
        "07-sammlung": ("{skins} BIRDS TO COLLECT", "{scenes} WORLDS · {sounds} SOUND SETS"),
    },
    "es": {
        "01-gameplay": ("UN TOQUE.", "PERFECTO O SE ACABÓ."),
        "02-bomben": ("¡NUNCA TOQUES BOMBAS!", "{twists} GIROS TE MANTIENEN ALERTA"),
        "03-nebel": ("EL PUNTO DESAPARECE.", "ACIERTA A CIEGAS POR BONUS"),
        "04-knapp": ("TAN CERCA.", "¡OTRA VEZ!"),
        "05-daily": ("UN RETO CADA DÍA", "IGUAL PARA TODOS. ¿QUIÉN GANA?"),
        "06-tempo": ("MÁS RÁPIDO. MÁS LENTO.", "HASTA EL ESPACIO"),
        "07-sammlung": ("{skins} PÁJAROS POR REUNIR", "{scenes} MUNDOS · {sounds} SONIDOS"),
    },
    "pt": {
        "01-gameplay": ("UM TOQUE.", "PERFEITO OU ACABOU."),
        "02-bomben": ("NUNCA TOQUE EM BOMBAS!", "{twists} MODOS TESTAM SEU REFLEXO"),
        "03-nebel": ("O PONTO DESAPARECE.", "ACERTE ÀS CEGAS POR BÔNUS"),
        "04-knapp": ("TÃO PERTO.", "MAIS UMA VEZ!"),
        "05-daily": ("UM NOVO DESAFIO POR DIA", "IGUAL PARA TODOS. QUEM VENCE?"),
        "06-tempo": ("MAIS RÁPIDO. MAIS LENTO.", "ATÉ O ESPAÇO"),
        "07-sammlung": ("{skins} PÁSSAROS PARA COLETAR", "{scenes} MUNDOS · {sounds} SONS"),
    },
    "fr": {
        "01-gameplay": ("UN APPUI.", "PARFAIT OU PERDU."),
        "02-bomben": ("NE TOUCHE JAMAIS AUX BOMBES !", "{twists} MODES TE GARDENT VIF"),
        "03-nebel": ("LE POINT DISPARAÎT.", "TOUCHE À L'AVEUGLE POUR BONUS"),
        "04-knapp": ("SI PRÈS.", "ENCORE UNE !"),
        "05-daily": ("UN NOUVEAU DÉFI CHAQUE JOUR", "MÊME PISTE POUR TOUS. QUI GAGNE ?"),
        "06-tempo": ("PLUS VITE. PLUS LENT.", "JUSQU'À L'ESPACE"),
        "07-sammlung": ("{skins} OISEAUX À COLLECTER", "{scenes} MONDES · {sounds} SONS"),
    },
}

def font(path, size):
    return ImageFont.truetype(path, size)


def sky_colour(img):
    """Die häufigste Farbe im oberen Streifen: der Himmel ohne Sterne."""
    strip = img.crop((0, 0, img.width, img.height // 12)).convert("RGB")
    colours = strip.getcolors(strip.width * strip.height)
    return max(colours)[1]


def fitted(draw, text, path, size, max_width):
    f = font(path, size)
    while draw.textlength(text, font=f) > max_width and size > 20:
        size -= 2
        f = font(path, size)
    return f


def shadow_text(draw, xy, text, f, fill, depth):
    x, y = xy
    draw.text((x + depth, y + depth), text, font=f, fill=SHADOW)
    draw.text((x, y), text, font=f, fill=fill)


def centred(draw, y, text, f, fill, depth, width=W):
    tw = draw.textlength(text, font=f)
    shadow_text(draw, ((width - tw) / 2, y), text, f, fill, depth)


def screenshot(raw_path, lines, out_path):
    raw = Image.open(raw_path).convert("RGB")
    sky = sky_colour(raw)
    out = Image.new("RGB", (W, H), sky)
    d = ImageDraw.Draw(out)

    top, sub = lines
    f1 = fitted(d, top, CAPTION_FONT, 76, W - 90)
    f2 = fitted(d, sub, CAPTION_FONT, 46, W - 90)
    centred(d, 92, top, f1, WHITE, 7)
    centred(d, 206, sub, f2, YELLOW, 5)

    # Das echte Bild als Karte: Pixelkontur und harter Schatten, unten
    # angeschnitten — nur Sand und Straße fallen weg, die Bodenkante
    # (88 % Höhe) bleibt im Bild.
    card_w = 760
    card_h = round(raw.height * card_w / raw.width)
    card = raw.resize((card_w, card_h), Image.NEAREST)
    x = (W - card_w) // 2
    y = 330
    border = 10
    d.rectangle((x - border + 18, y - border + 18, x + card_w + border + 18, H), fill=SHADOW)
    d.rectangle((x - border, y - border, x + card_w + border, H), fill=OUTLINE)
    out.paste(card, (x, y))

    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    out.save(out_path, optimize=True)
    print("->", os.path.relpath(out_path, REPO))


def wear_screenshots(raw_root):
    """Die Uhr-Bilder aus WearStoreShots: unverändert, Play will sie ohne Werbe-Zeile."""
    source = os.path.join(raw_root, "wear")
    if not os.path.isdir(source):
        print("Keine Uhr-Bilder in", source, "- store/screenshots/wear bleibt, wie es ist")
        return
    for lang in sorted(os.listdir(source)):
        target = os.path.join(HERE, "screenshots", "wear", lang)
        os.makedirs(target, exist_ok=True)
        for name in sorted(os.listdir(os.path.join(source, lang))):
            out_path = os.path.join(target, name)
            Image.open(os.path.join(source, lang, name)).convert("RGB").save(out_path, optimize=True)
            print("->", os.path.relpath(out_path, REPO))


def main():
    if len(sys.argv) != 2:
        sys.exit("Aufruf: compose_store_assets.py <SHOTS_DIR>/store")
    raw_root = sys.argv[1]
    with open(os.path.join(raw_root, "counts.json")) as fh:
        counts = json.load(fh)

    for lang, motifs in CAPTIONS.items():
        target = os.path.join(HERE, "screenshots", lang)
        # Alte Motive räumen: Play zeigt, was im Ordner liegt.
        if os.path.isdir(target):
            for name in os.listdir(target):
                if name.endswith(".png"):
                    os.remove(os.path.join(target, name))
        for name, (top, sub) in motifs.items():
            screenshot(
                os.path.join(raw_root, lang, name + ".png"),
                (top.format(**counts), sub.format(**counts)),
                os.path.join(target, name + ".png"),
            )

    wear_screenshots(raw_root)


if __name__ == "__main__":
    main()

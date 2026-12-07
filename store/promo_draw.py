#!/usr/bin/env python3
"""Drawing primitives for the DOTTIE. promo video generator (`generate_promo_video.py`).

Uses the same palette, `skin_paint`, `twist_paint`, and `strings.xml` resources
as the game itself, without requiring `generate_screenshots.py` or `pixel_dot.py`.
"""

import math
import os
import sys
import xml.etree.ElementTree as ET

from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import skin_paint as sp  # noqa: E402
import twist_paint as tp  # noqa: E402

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

W, H = 1080, 1920
CELL = 8
GROUND_TOP = int(H * 0.88)

SKY_STAGES = [sp.rgb(c) for c in sp.SKY_STAGES]
CLOUD = (0xE9, 0xFC, 0xFD)
SAND = (0xDE, 0xD8, 0x95)
SAND_SHADE = (0xD3, 0xC8, 0x7E)
GRASS_LIGHT = (0x9D, 0xE8, 0x5A)
GRASS_DARK = (0x74, 0xBF, 0x2E)
BUSH = (0x71, 0xC8, 0x37)
BUSH_SHADE = (0x5A, 0xA8, 0x2C)
TRUNK = (0x9C, 0x6B, 0x3C)
TRUNK_SHADE = (0x7A, 0x4E, 0x2A)
GLOW_CORE = (0xE4, 0xFF, 0xC4)
GLOW_ZONE = (0xB8, 0xF2, 0x7A)
ACCENT = (0xFF, 0x8A, 0x3C)
RECORD_RED = (0xE5, 0x39, 0x35)
GOLD = (0xFF, 0xD8, 0x47)
RECORD_YELLOW = (0xFF, 0xE9, 0x5E)

OUTLINE = (0x54, 0x38, 0x47)
WHITE = (0xFF, 0xFF, 0xFF)

FONT_PATH = os.path.join(REPO, "app/src/main/res/font/bytesized_regular.ttf")

TRACK_CX, TRACK_CY = W / 2, H * 0.47
TRACK_R = W * 0.36
DOT_R = H * 0.026 * 1.6
READY_ZONE = 1.8
READY_HALF = 0.4
CAPTION_BAND = (0, 60, W, 350)
SCORE_Y = 760

_MID = (sp.GRID - 1) / 2.0
_RR = sp.GRID / 2.0 - 0.25


def _load_strings(path):
    out = {}
    for node in ET.parse(path).getroot():
        if node.tag == "string" and node.text:
            out[node.get("name")] = node.text.replace("\\'", "'")
    return out


STRINGS = {
    "en": _load_strings(os.path.join(REPO, "ui/src/commonMain/composeResources/values/strings.xml")),
    "de": _load_strings(os.path.join(REPO, "ui/src/commonMain/composeResources/values-de/strings.xml")),
    "es": _load_strings(os.path.join(REPO, "ui/src/commonMain/composeResources/values-es/strings.xml")),
    "pt": _load_strings(os.path.join(REPO, "ui/src/commonMain/composeResources/values-pt/strings.xml")),
    "fr": _load_strings(os.path.join(REPO, "ui/src/commonMain/composeResources/values-fr/strings.xml")),
}

_FONTS = {}
_MEASURE = ImageDraw.Draw(Image.new("RGB", (1, 1)))


def font(size):
    if size not in _FONTS:
        _FONTS[size] = ImageFont.truetype(FONT_PATH, size)
    return _FONTS[size]


def text_width(s, size):
    return _MEASURE.textlength(s, font=font(size))


def fit(s, size, max_width):
    out = size
    while out > 10 and text_width(s, out) > max_width:
        out -= 2
    return out


def wrap_pi(v):
    while v <= -math.pi:
        v += 2 * math.pi
    while v > math.pi:
        v -= 2 * math.pi
    return v


def dot_tile(radius, skin, state=sp.DEFAULT_STATE, facing_left=False, eye=True):
    size = max(1, int(round(radius * 2)))
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    u = size / sp.GRID

    for row in range(sp.GRID):
        for col in range(sp.GRID):
            dx = col - _MID
            dy = row - _MID
            dist = (dx * dx + dy * dy) ** 0.5
            if dist > _RR:
                continue
            color = OUTLINE if dist > _RR - 1.1 else sp.rgb(sp.cell(skin, col, row, state))
            d.rectangle([col * u, row * u, (col + 1) * u, (row + 1) * u], fill=color)

    def rect(col, row, cols, rows, color):
        d.rectangle([col * u, row * u, (col + cols) * u, (row + rows) * u], fill=color)

    if facing_left:
        rect(sp.GRID - 4.5, 2.5, 2, 2, sp.rgb(sp.shine(skin, state)))
        if eye:
            if sp.needs_eye_outline(skin):
                rect(5.5, 3, 0.5, 4, OUTLINE)
                rect(2, 2.5, 3.5, 0.5, OUTLINE)
                rect(2, 7, 3.5, 0.5, OUTLINE)
            rect(2, 3, 3.5, 4, WHITE)
            rect(2, 4, 1.5, 2, OUTLINE)
    else:
        rect(2.5, 2.5, 2, 2, sp.rgb(sp.shine(skin, state)))
        if eye:
            if sp.needs_eye_outline(skin):
                rect(7, 3, 0.5, 4, OUTLINE)
                rect(7.5, 2.5, 3.5, 0.5, OUTLINE)
                rect(7.5, 7, 3.5, 0.5, OUTLINE)
            rect(7.5, 3, 3.5, 4, WHITE)
            rect(9.5, 4, 1.5, 2, OUTLINE)

    return img


def paste_dot(img, cx, cy, radius, skin, state=sp.DEFAULT_STATE,
              facing_left=False, alpha=1.0, eye=True):
    tile = dot_tile(radius, skin, state, facing_left, eye)
    if alpha < 1.0:
        band = tile.getchannel("A").point(lambda v: int(v * alpha))
        tile.putalpha(band)
    img.paste(tile, (int(round(cx - radius)), int(round(cy - radius))), tile)


class Scene:
    def __init__(self, sky):
        self.img = Image.new("RGB", (W, H), sky)
        self.d = ImageDraw.Draw(self.img)

    def text_center(self, y, s, size, color, shadow=True, margin=40):
        size = fit(s, size, W - 2 * margin)
        x = (W - text_width(s, size)) / 2
        self.text_at(x, y, s, size, color, shadow)

    def text_at(self, x, y, s, size, color, shadow=True, target=None):
        d = ImageDraw.Draw(target) if target is not None else self.d
        f = font(size)
        if shadow:
            off = max(3, size // 18)
            d.text((x + off, y + off), s, font=f,
                   fill=OUTLINE if target is None else OUTLINE + (255,))
        d.text((x, y), s, font=f, fill=color)

    def stars(self, n=30, avoid=()):
        blocked = (CAPTION_BAND,) + tuple(avoid)
        for k in range(n):
            x = ((k * k * 263 + k * 71) % 431) / 431 * W
            y = ((k * k * 149 + k * 37) % 353) / 353 * (H * 0.5)
            if any(x0 <= x <= x1 and y0 <= y <= y1 for x0, y0, x1, y1 in blocked):
                continue
            s = 5 if k % 3 else 8
            self.d.rectangle([x, y, x + s, y + s], fill=WHITE if k % 4 else RECORD_YELLOW)

    def cloud(self, x, y, u):
        d = self.d
        d.rectangle([x, y + u * 2, x + u * 14, y + u * 5], fill=CLOUD)
        d.rectangle([x + u * 2, y, x + u * 9, y + u * 2], fill=CLOUD)
        d.rectangle([x + u * 4, y - u * 1.5, x + u * 8, y], fill=CLOUD)

    def ground(self):
        d = self.d
        d.rectangle([0, GROUND_TOP, W, H], fill=SAND)
        d.rectangle([0, GROUND_TOP + CELL * 8, W, GROUND_TOP + CELL * 10], fill=SAND_SHADE)
        d.rectangle([0, GROUND_TOP, W, GROUND_TOP + CELL * 5], fill=GRASS_DARK)
        x = 0
        while x < W:
            d.rectangle([x, GROUND_TOP, x + CELL * 5, GROUND_TOP + CELL * 4], fill=GRASS_LIGHT)
            x += CELL * 10
        d.rectangle([0, GROUND_TOP - CELL, W, GROUND_TOP], fill=OUTLINE)

    def _outlined(self, x0, y0, x1, y1, color):
        self.d.rectangle([x0 - CELL, y0 - CELL, x1 + CELL, y1 + CELL], fill=OUTLINE)
        self.d.rectangle([x0, y0, x1, y1], fill=color)

    def tree(self, cx, ground_y, s):
        trunk_w, trunk_h = s * 0.30, s * 0.60
        self._outlined(cx - trunk_w / 2, ground_y - trunk_h, cx + trunk_w / 2, ground_y, TRUNK)
        self.d.rectangle([cx, ground_y - trunk_h, cx + trunk_w / 2, ground_y], fill=TRUNK_SHADE)
        layers = [(s * 1.6, s * 0.45, BUSH_SHADE),
                  (s * 1.2, s * 0.40, BUSH),
                  (s * 0.7, s * 0.35, GRASS_LIGHT)]
        top = ground_y - trunk_h
        for lw, lh, color in layers:
            top -= lh
            self._outlined(cx - lw / 2, top, cx + lw / 2, top + lh, color)

    def bush(self, cx, ground_y, s):
        layers = [(s * 2.1, s * 0.55, BUSH_SHADE),
                  (s * 2.7, s * 0.70, BUSH),
                  (s * 1.5, s * 0.55, GRASS_LIGHT)]
        top = ground_y
        for lw, lh, color in layers:
            top -= lh
            self._outlined(cx - lw / 2, top, cx + lw / 2, top + lh, color)
        u = CELL * 1.5
        self.d.rectangle([cx - s, ground_y - s * 1.05,
                          cx - s + u * 2, ground_y - s * 1.05 + u], fill=GRASS_LIGHT)

    def flower(self, cx, ground_y, s, petal):
        stem_h = s * 1.15
        by = ground_y - stem_h
        self._outlined(cx - CELL * 0.75, by, cx + CELL * 0.75, ground_y, BUSH_SHADE)
        leaf_y = ground_y - stem_h * 0.45
        self._outlined(cx - s * 0.6, leaf_y, cx, leaf_y + CELL * 1.5, BUSH)
        self._outlined(cx, leaf_y + CELL * 4, cx + s * 0.55, leaf_y + CELL * 5.5, BUSH)
        u = s * 0.38
        blocks = [(cx - u / 2, by - u * 1.5, petal),
                  (cx - u * 1.5, by - u / 2, petal),
                  (cx + u / 2, by - u / 2, petal),
                  (cx - u / 2, by + u / 2, petal),
                  (cx - u / 2, by - u / 2, GOLD)]
        for bx, byy, color in blocks:
            self._outlined(bx, byy, bx + u, byy + u, color)

    def scenery(self):
        gy = GROUND_TOP + CELL * 2
        self.tree(90, gy, H * 0.075)
        self.flower(370, gy, H * 0.032, RECORD_RED)
        self.tree(650, gy, H * 0.058)
        self.bush(930, gy, H * 0.026)

    def track(self, cx, cy, radius, zone_center, zone_half, mines=None, glow=False):
        segments = 60
        mine_slots = []
        for k in range(segments):
            a = k / segments * 2 * math.pi
            px = cx + math.cos(a) * radius
            py = cy + math.sin(a) * radius
            rel = abs(wrap_pi(a - zone_center))
            in_zone = rel <= zone_half
            in_core = rel <= zone_half * 0.35
            if mines is not None and not in_zone:
                if abs(wrap_pi(a - mines[0])) <= mines[1]:
                    mine_slots.append((wrap_pi(a - mines[0]), px, py))
                    continue
            outer = CELL * 5 if in_zone else CELL * 3
            inner = CELL * 3.4 if in_zone else CELL * 1.8
            edge = OUTLINE
            if in_core:
                color = GLOW_CORE if glow else GRASS_LIGHT
            elif in_zone:
                color = GLOW_ZONE if glow else GRASS_DARK
            else:
                color = SAND_SHADE
            if glow and in_zone:
                edge = WHITE
            self.d.rectangle([px - outer / 2, py - outer / 2, px + outer / 2, py + outer / 2], fill=edge)
            self.d.rectangle([px - inner / 2, py - inner / 2, px + inner / 2, py + inner / 2], fill=color)
        if mine_slots:
            mine_slots.sort()
            mask = tp.red_mask(len(mine_slots), mines[2])
            px_size = max(2, int(CELL * 6 / 7))
            for red, (_, px, py) in zip(mask, mine_slots):
                tp.draw_mine(self.d, px, py, px_size, red=red)

    def fog(self, cx, cy, radius, start, end, u):
        bottom, low, mid, top, inner = tp.fog_layers()
        steps = max(2, int(abs(end - start) * radius / (u * 2.5)))
        puffs = []
        for i in range(steps + 1):
            a = start + (end - start) * i / steps
            r = (7 + 2 * ((i * 7) % 3)) * u
            if i in (0, steps):
                r -= 2 * u
            puffs.append((cx + math.cos(a) * radius, cy + math.sin(a) * radius, r))

        def blob(dx, dy, shrink, color):
            for x0, y0, r in puffs:
                rr = r - shrink * u
                if rr <= 0:
                    continue
                n = int(rr / u)
                for gy in range(-n, n + 1):
                    for gx in range(-n, n + 1):
                        if (gx * gx + gy * gy) * u * u <= rr * rr:
                            x = round((x0 + dx) / u) * u + gx * u
                            y = round((y0 + dy) / u) * u + gy * u
                            self.d.rectangle([x, y, x + u - 1, y + u - 1], fill=color)

        blob(0, 0, -1, OUTLINE)
        blob(0, u, 0, bottom)
        blob(0, 0, 1, low)
        blob(0, -u, 2, mid)
        blob(0, -2 * u, 3.5, top)
        blob(0, -u, 4.5, inner)

    def dot(self, cx, cy, r, skin="KLASSIK", state=None, facing_left=False,
            alpha=1.0, eye=True, target=None):
        paste_dot(target if target is not None else self.img, cx, cy, r, skin,
                  state or sp.DEFAULT_STATE, facing_left, alpha, eye)

    def dot_on_track(self, angle, r, skin="KLASSIK", state=None):
        self.dot(TRACK_CX + math.cos(angle) * TRACK_R,
                 TRACK_CY + math.sin(angle) * TRACK_R, r, skin, state,
                 facing_left=math.sin(angle) > 0)

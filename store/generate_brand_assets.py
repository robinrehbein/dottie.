#!/usr/bin/env python3
"""Generates high-craft procedural 16-bit pixel-art store assets for DOTTIE.:

- play_store_512.png (512x512 RGB PNG icon, native 64x64 pixel grid x 8)
- store/feature-graphic.png (1024x500 RGB PNG, DE, native 256x125 pixel grid x 4)
- store/feature-graphic-{en,es,pt,fr}.png (1024x500 RGB PNG)

Everything is drawn directly on integer pixel grids using DOTTIE.'s authentic
palette (#4E3947 plum outlines, stepped azure sky, emerald hills/trees, golden
pixel bird, and glowing green target arc) with zero downscale artifacts or
opaque overlapping crops.
"""

import math
import os
import shutil

from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(HERE)

CAPTION_FONT = os.path.join(HERE, "fonts", "Silkscreen-Bold.ttf")
LOGO_FONT = os.path.join(
    REPO, "ui", "src", "commonMain", "composeResources", "font", "bytesized_regular.ttf"
)

# Authentic DOTTIE. 16-bit palette (matching store/screenshots/en/01-gameplay.png)
OUTLINE = (0x4E, 0x39, 0x47)
SHADOW = (0x2A, 0x1E, 0x2A)
WHITE = (0xFF, 0xFF, 0xFF)
YELLOW = (0xFF, 0xD9, 0x3C)

SKY_BANDS = [
    (0x37, 0x6A, 0xBC),  # upper sky
    (0x3D, 0x72, 0xC4),  # mid sky (matching 01-gameplay.png)
    (0x47, 0x7D, 0xCF),  # lower sky
    (0x55, 0x8D, 0xDC),  # horizon glow
]

SUN_CORE = (0xFF, 0xF3, 0xA1)
SUN_BODY = (0xFF, 0xE0, 0x4B)
SUN_EDGE = (0xF5, 0xB7, 0x27)

CLOUD_LIGHT = (0xE8, 0xF8, 0xFF)
CLOUD_SHADE = (0xBE, 0xE6, 0xFA)

HILL_FAR = (0x63, 0xA7, 0xA6)
HILL_NEAR = (0x82, 0xC5, 0xB4)
HILL_BUSH = (0x4E, 0x8D, 0x8B)

LEAF_LIGHT = (0x8E, 0xE5, 0x4C)
LEAF_MID = (0x5E, 0xC2, 0x2B)
LEAF_SHADE = (0x44, 0x9A, 0x1D)
TRUNK_LIGHT = (0x9C, 0x6B, 0x3C)
TRUNK_SHADE = (0x7A, 0x4E, 0x2A)

GRASS_LIGHT = (0x8E, 0xE5, 0x4C)
GRASS_MID = (0x62, 0xBA, 0x28)
GRASS_EDGE = (0x44, 0x9A, 0x1D)
SAND_LIGHT = (0xE4, 0xD5, 0x94)
SAND_MID = (0xD6, 0xC3, 0x7B)
SAND_SPECK = (0xC3, 0xAD, 0x64)

BEAD_LIGHT = (0xF4, 0xE6, 0xB8)
BEAD_MID = (0xD7, 0xC3, 0x89)
BEAD_SHADE = (0xAE, 0x9A, 0x65)

ZONE_GLOW = (0xB8, 0xF2, 0x7A)
ZONE_LIGHT = (0xC9, 0xFF, 0x92)
ZONE_MID = (0x6D, 0xE0, 0x36)
ZONE_SHADE = (0x3D, 0x9E, 0x1C)

BIRD_SPECULAR = (0xFF, 0xF3, 0xA8)
BIRD_LIGHT = (0xFF, 0xE0, 0x42)
BIRD_MID = (0xF5, 0xA6, 0x23)
BIRD_SHADE = (0xE5, 0x8D, 0x18)

FEATURE_CAPTIONS = {
    "de": ("EIN TAP ENTSCHEIDET.", "PERFEKT ODER VORBEI."),
    "en": ("ONE TAP DECIDES.", "PERFECT OR OVER."),
    "es": ("UN TOQUE DECIDE.", "PERFECTO O SE ACABÓ."),
    "pt": ("UM TOQUE DECIDE.", "PERFEITO OU ACABOU."),
    "fr": ("UN APPUI DÉCIDE.", "PARFAIT OU PERDU."),
}


DENSITIES = [
    ("mdpi", 48, 108),
    ("hdpi", 72, 162),
    ("xhdpi", 96, 216),
    ("xxhdpi", 144, 324),
    ("xxxhdpi", 192, 432),
]


class PixelGrid:
    """Strict 1:1 integer pixel canvas that upscales cleanly with Image.NEAREST."""

    def __init__(self, w: int, h: int, bg=(0, 0, 0), mode: str = "RGB"):
        self.w = w
        self.h = h
        self.mode = mode
        if mode == "RGBA" and len(bg) == 3:
            bg = (*bg, 255)
        self.img = Image.new(mode, (w, h), bg)
        self.px = self.img.load()

    def _col(self, color):
        if self.mode == "RGBA" and len(color) == 3:
            return (*color, 255)
        return color

    def dot(self, x: int, y: int, color):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.px[x, y] = self._col(color)

    def rect(self, x: int, y: int, w: int, h: int, color):
        x0 = max(0, x)
        y0 = max(0, y)
        x1 = min(self.w, x + w)
        y1 = min(self.h, y + h)
        c = self._col(color)
        for yy in range(y0, y1):
            for xx in range(x0, x1):
                self.px[xx, yy] = c

    def upscale(self, factor: int) -> Image.Image:
        return self.img.resize((self.w * factor, self.h * factor), Image.NEAREST).convert(self.mode)


def draw_sky(g: PixelGrid, horizon_y: int):
    # Pure crisp 01-gameplay.png azure sky with a subtle lighter horizon band behind the hills
    g.rect(0, 0, g.w, g.h, (0x3B, 0x71, 0xC4))
    glow_h = max(3, horizon_y // 6)
    g.rect(0, horizon_y - glow_h, g.w, glow_h + 1, (0x4A, 0x82, 0xD2))


def draw_sun(g: PixelGrid, cx: int, cy: int, r: int = 4, rays: bool = True):
    for dy in range(-r, r + 1):
        for dx in range(-r, r + 1):
            d2 = dx * dx + dy * dy
            if d2 <= r * r + 1:
                if d2 <= (r - 2) * (r - 2):
                    c = SUN_CORE
                elif dx + dy <= 1:
                    c = SUN_BODY
                else:
                    c = SUN_EDGE
                g.dot(cx + dx, cy + dy, c)
    if rays:
        ray_off = r + 2
        diag_off = round((r + 2) * 0.72)
        for dx, dy in [
            (0, -ray_off),
            (0, ray_off),
            (-ray_off, 0),
            (ray_off, 0),
            (-diag_off, -diag_off),
            (diag_off, -diag_off),
            (-diag_off, diag_off),
            (diag_off, diag_off),
        ]:
            g.dot(cx + dx, cy + dy, SUN_BODY)


def draw_cloud(g: PixelGrid, x: int, y: int, width: int, height: int):
    """Draw a fluffy multi-puff 16-bit pixel cloud with stepped corners and no detached line."""
    # Center tall dome
    cw = max(6, round(width * 0.44))
    cx0 = x + round(width * 0.24)
    g.rect(cx0 + 1, y, max(2, cw - 2), 1, WHITE)
    g.rect(cx0, y + 1, cw, max(2, height - 2), CLOUD_LIGHT)
    g.rect(cx0 + 1, y + 1, max(2, cw - 2), 1, WHITE)

    # Left smaller puff
    lw = max(4, round(width * 0.34))
    ly = y + max(2, round(height * 0.34))
    lh = height - (ly - y)
    g.rect(x + 1, ly, max(2, lw - 1), lh - 1, CLOUD_LIGHT)
    g.rect(x + 2, ly, max(2, lw - 3), 1, WHITE)

    # Right medium puff
    rw = max(4, round(width * 0.36))
    rx0 = x + width - rw
    ry = y + max(2, round(height * 0.40))
    rh = height - (ry - y)
    g.rect(rx0, ry, max(2, rw - 1), rh - 1, CLOUD_LIGHT)
    g.rect(rx0 + 1, ry, max(2, rw - 3), 1, WHITE)

    # Connected base with stepped outer edges (rounded bottom corners)
    base_y = y + max(2, round(height * 0.56))
    base_h = max(2, (y + height) - base_y)
    g.rect(x, base_y, width, max(1, base_h - 1), CLOUD_LIGHT)
    g.rect(x + 1, y + height - 1, max(2, width - 2), 1, CLOUD_SHADE)
    if height >= 7:
        g.rect(x + 1, y + height - 2, max(2, width - 2), 1, CLOUD_SHADE)
        # Re-apply a crisp bright belly ridge above shade on the inner body
        g.rect(x + 2, y + height - 3, max(2, width - 4), 1, CLOUD_LIGHT)


def draw_hills(g: PixelGrid, ground_y: int, far_profile, near_profile):
    """Draw stepped pixel hills from lists of (x_end, height_above_ground)."""
    def fill_profile(profile, color, edge_color=None):
        prev_x = 0
        for x_end, h in profile:
            top_y = ground_y - h
            g.rect(prev_x, top_y, x_end - prev_x, h, color)
            if edge_color is not None and h > 3:
                g.rect(prev_x, ground_y - min(h // 3, 4), x_end - prev_x, 2, edge_color)
            prev_x = x_end

    fill_profile(far_profile, HILL_FAR, HILL_BUSH)
    fill_profile(near_profile, HILL_NEAR, None)


def draw_ground(g: PixelGrid, ground_y: int, grass_h: int, tile_w: int):
    # Top outline
    g.rect(0, ground_y, g.w, 1, OUTLINE)
    # Alternating beveled pixel grass blocks
    ty = ground_y + 1
    th = max(2, grass_h - 1)
    x = 0
    idx = 0
    while x < g.w:
        w = min(tile_w, g.w - x)
        col = GRASS_LIGHT if idx % 2 == 0 else GRASS_MID
        g.rect(x, ty, w, th, col)
        g.rect(x, ty, w, 1, LEAF_LIGHT if idx % 2 == 0 else GRASS_LIGHT)
        g.rect(x, ty + th - 1, w, 1, GRASS_EDGE)
        x += tile_w
        idx += 1
    # Sand below grass
    sand_y = ground_y + grass_h
    sand_h = g.h - sand_y
    if sand_h > 0:
        g.rect(0, sand_y, g.w, sand_h, SAND_LIGHT)
        g.rect(0, sand_y, g.w, 1, GRASS_EDGE)
        g.rect(0, sand_y + 1, g.w, 1, SAND_MID)
        if sand_h > 4:
            g.rect(0, sand_y + 3, g.w, sand_h - 3, SAND_MID)
        # Pixel pebbles
        for sx in range(3, g.w - 2, tile_w + 3):
            if sand_y + 2 < g.h:
                g.dot(sx, sand_y + 2, SAND_SPECK)
            if sand_y + 4 < g.h:
                g.dot(sx + 4, sand_y + 4, SAND_SPECK)


def draw_canopy_tier(g: PixelGrid, x: int, y: int, w: int, h: int):
    """Draw a single complete beveled pixel foliage box with plum outline."""
    g.rect(x, y, w, h, OUTLINE)
    g.rect(x + 1, y + 1, max(1, w - 2), max(1, h - 2), LEAF_MID)
    g.rect(x + 1, y + 1, max(1, w - 2), 1, LEAF_LIGHT)
    if h >= 4:
        g.rect(x + 1, y + h - 2, max(1, w - 2), 1, LEAF_SHADE)
    # Leaf speckles
    if w >= 8 and h >= 5:
        g.dot(x + 3, y + 2, LEAF_LIGHT)
        g.dot(x + w - 4, y + 3, LEAF_LIGHT)


def draw_tree(g: PixelGrid, cx: int, ground_y: int, scale: int = 1):
    """Complete un-chopped 3-tier pixel tree grounded at ground_y."""
    trunk_w = 5 * scale
    trunk_h = 8 * scale
    tx = cx - trunk_w // 2
    ty = ground_y - trunk_h
    g.rect(tx, ty, trunk_w, trunk_h + 1, OUTLINE)
    g.rect(tx + 1, ty + 1, trunk_w - 2, trunk_h, TRUNK_LIGHT)
    g.rect(tx + trunk_w - 2, ty + 1, 1, trunk_h, TRUNK_SHADE)

    # Bottom tier
    w1, h1 = 22 * scale, 7 * scale
    y1 = ty - h1 + 1
    draw_canopy_tier(g, cx - w1 // 2, y1, w1, h1)
    # Middle tier
    w2, h2 = 16 * scale, 6 * scale
    y2 = y1 - h2 + 1
    draw_canopy_tier(g, cx - w2 // 2, y2, w2, h2)
    # Top tier
    w3, h3 = 10 * scale, 5 * scale
    y3 = y2 - h3 + 1
    draw_canopy_tier(g, cx - w3 // 2, y3, w3, h3)


def draw_bush(g: PixelGrid, cx: int, ground_y: int):
    draw_canopy_tier(g, cx - 10, ground_y - 5, 20, 6)
    draw_canopy_tier(g, cx - 6, ground_y - 9, 12, 5)


def draw_bead(g: PixelGrid, cx: int, cy: int, radius: int = 1, active: bool = False):
    """Draw a beveled pixel bead (3x3 for radius=1, 4x4 for radius=2)."""
    if radius <= 1:
        # 3x3 pixel bead with subtle corner shading
        for dy in (-1, 0, 1):
            for dx in (-1, 0, 1):
                if abs(dx) == 1 and abs(dy) == 1:
                    c = OUTLINE
                elif dx == -1 or dy == -1:
                    c = ZONE_LIGHT if active else BEAD_LIGHT
                elif dx == 0 and dy == 0:
                    c = ZONE_MID if active else BEAD_MID
                else:
                    c = ZONE_SHADE if active else BEAD_SHADE
                g.dot(cx + dx, cy + dy, c)
    else:
        # 4x4 outline box with 2x2 lit center
        x0, y0 = cx - 2, cy - 2
        g.rect(x0, y0, 4, 4, OUTLINE)
        g.dot(x0 + 1, y0 + 1, ZONE_LIGHT if active else BEAD_LIGHT)
        g.dot(x0 + 2, y0 + 1, ZONE_MID if active else BEAD_MID)
        g.dot(x0 + 1, y0 + 2, ZONE_MID if active else BEAD_MID)
        g.dot(x0 + 2, y0 + 2, ZONE_SHADE if active else BEAD_SHADE)


def wrap_deg(deg: float) -> float:
    return (deg + 180.0) % 360.0 - 180.0


def draw_zone_block(g: PixelGrid, cx: int, cy: int, outer: int, core: bool, mirrored: bool = False):
    """Draw a tapered beveled green zone block matching WorldRenderer.kt (drawZoneBlock)."""
    half = outer // 2
    x0, y0 = cx - half, cy - half
    inner = outer - 2
    ix, iy = x0 + 1, y0 + 1

    # Plum outline
    g.rect(x0, y0, outer, outer, OUTLINE)

    if core:
        base, hi, lo, speck = LEAF_LIGHT, ZONE_LIGHT, LEAF_MID, SUN_CORE
    else:
        base, hi, lo, speck = LEAF_MID, LEAF_LIGHT, ZONE_SHADE, LEAF_LIGHT

    g.rect(ix, iy, inner, inner, base)
    # Bevel highlights (top + left bright, bottom + right dark)
    g.rect(ix, iy, inner, 1, hi)
    g.rect(ix, iy, 1, inner, hi)
    g.rect(ix, iy + inner - 1, inner, 1, lo)
    g.rect(ix + inner - 1, iy, 1, inner, lo)

    # Subtle meadow leaf tuft detail inside larger blocks
    if inner >= 4:
        sx = ix + (1 if mirrored else inner - 2)
        sy = iy + 1
        g.dot(sx, sy, speck)


def draw_orbit_ring(
    g: PixelGrid,
    cx: float,
    cy: float,
    r: float,
    num_beads: int,
    zone_center_deg: float,
    zone_half_deg: float,
    perfect_half_deg: float,
    bead_radius: int = 1,
):
    """Draw beaded ring + exact WorldRenderer.kt tapered green zone + golden core halo."""
    taper = zone_half_deg + 180.0 / num_beads
    beads = []
    zone_slots = []

    for k in range(num_beads):
        deg = (360.0 * k) / num_beads
        rad = math.radians(deg)
        px = round(cx + math.cos(rad) * r)
        py = round(cy + math.sin(rad) * r)
        rel = abs(wrap_deg(deg - zone_center_deg))
        if rel <= zone_half_deg:
            d = min(1.0, rel / taper)
            scale = 0.6 + 0.4 * math.cos(d * math.pi / 2.0)
            core = rel <= perfect_half_deg
            if core:
                outer = 7
            elif scale >= 0.85:
                outer = 6
            else:
                outer = 5
            zone_slots.append((scale, k % 2 == 1, px, py, outer, core))
        else:
            beads.append((px, py))

    # 1. Golden-yellow halo behind the Perfect core (masked by neighboring blocks)
    for _, _, px, py, outer, core in zone_slots:
        if not core:
            continue
        half = outer // 2
        g.rect(px - half - 1, py - half - 1, outer + 2, outer + 2, BIRD_SPECULAR)

    # 2. Non-zone beige ring beads
    for bx, by in beads:
        draw_bead(g, bx, by, radius=bead_radius, active=False)

    # 3. Tapered green zone blocks sorted smallest-first so Perfect core sits on top
    zone_slots.sort(key=lambda s: s[0])
    for _, mirrored, px, py, outer, core in zone_slots:
        draw_zone_block(g, px, py, outer=outer, core=core, mirrored=mirrored)


def draw_dottie(g: PixelGrid, cx: int, cy: int, radius: int):
    """Draw the authentic DOTTIE. pixel dot matching SkinPaint.kt / promo_draw.py (no beak/wing/tail)."""
    rr = radius - 0.15
    for dy in range(-radius - 1, radius + 2):
        for dx in range(-radius - 1, radius + 2):
            dist = math.hypot(dx, dy)
            if dist > rr:
                continue
            if dist > rr - 1.25:
                c = OUTLINE
            else:
                # Two-tone diagonal shading matching classic DOTTIE. skin
                diag = dx + dy
                if diag <= radius * 0.15:
                    c = BIRD_LIGHT
                else:
                    c = BIRD_MID if diag <= radius * 0.65 else BIRD_SHADE
            g.dot(cx + dx, cy + dy, c)

    # Crisp square top-left specular shine (matching dot_tile)
    shine_sz = max(2, round(radius * 0.34))
    sx = cx - round(radius * 0.56)
    sy = cy - round(radius * 0.56)
    g.rect(sx, sy, shine_sz, shine_sz, BIRD_SPECULAR)

    # Expressive right-facing pixel eye (white sclera + dark plum pupil)
    eye_w = max(2, round(radius * 0.46))
    eye_h = max(3, round(radius * 0.56))
    ex = cx + max(1, round(radius * 0.16))
    ey = cy - max(2, round(radius * 0.36))
    g.rect(ex, ey, eye_w, eye_h, WHITE)

    pup_w = max(1, round(eye_w * 0.48))
    pup_h = max(2, round(eye_h * 0.52))
    px = ex + eye_w - pup_w
    py = ey + max(1, (eye_h - pup_h) // 2)
    g.rect(px, py, pup_w, pup_h, OUTLINE)


def build_icon_grid() -> PixelGrid:
    """Build the 64x64 pixel-art icon grid (Dottie + sky + sun + cloud + meadow)."""
    g = PixelGrid(64, 64)
    horizon_y = 51
    draw_sky(g, horizon_y)

    # Crisp sun top-right + redesigned fluffy pixel cloud top-left
    draw_sun(g, cx=53, cy=11, r=3, rays=True)
    draw_cloud(g, x=6, y=8, width=18, height=7)

    # Layered hills along the horizon
    far_hills = [(12, 6), (22, 8), (34, 6), (48, 9), (64, 7)]
    near_hills = [(16, 4), (30, 5), (44, 4), (64, 5)]
    draw_hills(g, horizon_y, far_hills, near_hills)

    # Edge-to-edge grass & warm sand bottom
    draw_ground(g, ground_y=horizon_y, grass_h=6, tile_w=8)

    # Hero Dottie dot centered cleanly inside the adaptive safe circle (no orbit ring)
    draw_dottie(g, cx=32, cy=30, radius=14)
    return g


def generate_icon(out_paths, ios_path: str):
    """Render 512x512 RGB Play icon and 1024x1024 RGB iOS AppIcon."""
    g = build_icon_grid()

    img_512 = g.upscale(8)
    assert img_512.size == (512, 512) and img_512.mode == "RGB"
    for path in out_paths:
        os.makedirs(os.path.dirname(path), exist_ok=True)
        img_512.save(path, optimize=True)
        print("->", os.path.relpath(path, REPO) if path.startswith(REPO) else path)

    img_1024 = g.upscale(16)
    assert img_1024.size == (1024, 1024) and img_1024.mode == "RGB"
    os.makedirs(os.path.dirname(ios_path), exist_ok=True)
    img_1024.save(ios_path, optimize=True)
    print("->", os.path.relpath(ios_path, REPO))

    return g


def generate_android_and_wear_icons(legacy_grid: PixelGrid):
    """Generate adaptive back/fore and legacy mipmap PNGs for :app and :wear."""
    # Adaptive 96x96 grid: inner 16..80 is the 72dp safe viewport matching build_icon_grid()
    back = PixelGrid(96, 96, mode="RGBA")
    horizon_y = 67  # 16 + 51
    draw_sky(back, horizon_y)
    draw_sun(back, cx=69, cy=27, r=3, rays=True)  # 16 + 53, 16 + 11
    draw_cloud(back, x=22, y=24, width=18, height=7)  # 16 + 6, 16 + 8
    far_hills = [(16, 7), (28, 6), (38, 8), (50, 6), (64, 9), (80, 7), (96, 6)]
    near_hills = [(20, 4), (32, 4), (46, 5), (60, 4), (80, 5), (96, 4)]
    draw_hills(back, horizon_y, far_hills, near_hills)
    draw_ground(back, ground_y=horizon_y, grass_h=6, tile_w=8)

    fore = PixelGrid(96, 96, bg=(0, 0, 0, 0), mode="RGBA")
    draw_dottie(fore, cx=48, cy=46, radius=14)  # 16 + 32, 16 + 30

    legacy_rgba = legacy_grid.img.convert("RGBA")

    for module in ("app", "wear"):
        res_dir = os.path.join(REPO, module, "src", "main", "res")
        for density, legacy_px, adapt_px in DENSITIES:
            out_dir = os.path.join(res_dir, f"mipmap-{density}")
            os.makedirs(out_dir, exist_ok=True)

            legacy_img = legacy_rgba.resize((legacy_px, legacy_px), Image.NEAREST)
            legacy_img.save(os.path.join(out_dir, "ic_launcher.png"), optimize=True)

            back_img = back.img.resize((adapt_px, adapt_px), Image.NEAREST)
            back_img.save(os.path.join(out_dir, "ic_launcher_adaptive_back.png"), optimize=True)

            fore_img = fore.img.resize((adapt_px, adapt_px), Image.NEAREST)
            fore_img.save(os.path.join(out_dir, "ic_launcher_adaptive_fore.png"), optimize=True)
        print(f"-> {module}/src/main/res/mipmap-{{mdpi..xxxhdpi}}/ic_launcher*.png (15 files)")


def draw_outlined_text(draw: ImageDraw.ImageDraw, x: int, y: int, text: str, font_obj, fill, shadow_depth: int, outline_px: int = 0):
    if shadow_depth > 0:
        draw.text((x + shadow_depth, y + shadow_depth), text, font=font_obj, fill=SHADOW)
    if outline_px > 0:
        for dy in range(-outline_px, outline_px + 1):
            for dx in range(-outline_px, outline_px + 1):
                if dx == 0 and dy == 0:
                    continue
                draw.text((x + dx, y + dy), text, font=font_obj, fill=OUTLINE)
    draw.text((x, y), text, font=font_obj, fill=fill)


def fitted_font(draw: ImageDraw.ImageDraw, text: str, font_path: str, size: int, max_width: int):
    f = ImageFont.truetype(font_path, size)
    while draw.textlength(text, font=f) > max_width and size > 18:
        size -= 2
        f = ImageFont.truetype(font_path, size)
    return f


def generate_feature_graphic(lang: str, out_path: str):
    """1024x500 RGB feature graphic on a 256x125 pixel grid (scale=4)."""
    g = PixelGrid(256, 125)
    horizon_y = 104
    draw_sky(g, horizon_y)

    # Sun + redesigned fluffy clouds clear of text and orbit ring
    draw_sun(g, cx=240, cy=15, r=5, rays=True)
    draw_cloud(g, x=116, y=12, width=28, height=9)
    draw_cloud(g, x=14, y=80, width=20, height=7)

    # Gentle layered hills (kept low on the left so text sits cleanly over blue sky!)
    far_hills = [
        (36, 9),
        (68, 12),
        (106, 9),
        (148, 13),
        (192, 16),
        (228, 13),
        (256, 15),
    ]
    near_hills = [
        (48, 5),
        (96, 7),
        (138, 6),
        (184, 9),
        (232, 8),
        (256, 10),
    ]
    draw_hills(g, horizon_y, far_hills, near_hills)

    # Complete un-chopped pixel trees and bushes resting cleanly on horizon_y!
    draw_bush(g, cx=98, ground_y=horizon_y)
    draw_tree(g, cx=138, ground_y=horizon_y, scale=1)
    draw_bush(g, cx=234, ground_y=horizon_y)

    # Edge-to-edge grass & warm sand
    draw_ground(g, ground_y=horizon_y, grass_h=11, tile_w=12)

    # Hero beaded orbit ring on the right half (WorldRenderer.kt tapered green zone)
    ring_cx, ring_cy, ring_r = 192, 56, 37
    draw_orbit_ring(
        g,
        cx=ring_cx,
        cy=ring_cy,
        r=ring_r,
        num_beads=44,
        zone_center_deg=24.55,
        zone_half_deg=18.0,
        perfect_half_deg=5.0,
        bead_radius=1,
    )

    # Motion sparkles behind Dottie along orbit
    bird_deg = 88.0
    for trail_deg in (110, 120, 130):
        rad = math.radians(trail_deg)
        tx = round(ring_cx + math.cos(rad) * ring_r)
        ty = round(ring_cy + math.sin(rad) * ring_r)
        g.dot(tx, ty, SUN_CORE)

    # Hero Dottie dot sitting right on the bottom arc approaching the green target zone!
    bird_rad = math.radians(bird_deg)
    bx = round(ring_cx + math.cos(bird_rad) * ring_r)
    by = round(ring_cy + math.sin(bird_rad) * ring_r)
    draw_dottie(g, cx=bx, cy=by, radius=10)

    img = g.upscale(4)
    d = ImageDraw.Draw(img)

    # Left typography zone (clean open blue sky, well clear of ring and hills)
    logo_font = ImageFont.truetype(LOGO_FONT, 120)
    logo_x, logo_y = 56, 62
    word_w = round(d.textlength("DOTTIE", font=logo_font))
    draw_outlined_text(d, logo_x, logo_y, "DOTTIE", logo_font, WHITE, shadow_depth=8, outline_px=4)
    draw_outlined_text(d, logo_x + word_w - 8, logo_y, ".", logo_font, YELLOW, shadow_depth=8, outline_px=4)

    top_line, sub_line = FEATURE_CAPTIONS[lang]
    f1 = fitted_font(d, top_line, CAPTION_FONT, 38, 495)
    f2 = fitted_font(d, sub_line, CAPTION_FONT, 38, 495)
    draw_outlined_text(d, 60, 214, top_line, f1, WHITE, shadow_depth=5, outline_px=2)
    draw_outlined_text(d, 60, 270, sub_line, f2, YELLOW, shadow_depth=5, outline_px=2)

    assert img.size == (1024, 500) and img.mode == "RGB"
    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    img.save(out_path, optimize=True)
    print("->", os.path.relpath(out_path, REPO))


def main():
    scratch_icon = "/Users/robinrehbein/.gemini/antigravity/brain/c36a448b-444d-49d7-9e40-2c1857b72956/scratch/icon-512.png"
    preview_icon = "/Users/robinrehbein/.gemini/antigravity/brain/c36a448b-444d-49d7-9e40-2c1857b72956/preview_icon_512.png"
    ios_icon = os.path.join(
        REPO, "ios", "Dottie", "Resources", "Assets.xcassets", "AppIcon.appiconset", "AppIcon1024.png"
    )
    legacy_grid = generate_icon(
        [os.path.join(REPO, "play_store_512.png"), scratch_icon, preview_icon],
        ios_path=ios_icon,
    )
    generate_android_and_wear_icons(legacy_grid)

    for lang in ("de", "en", "es", "pt", "fr"):
        filename = "feature-graphic.png" if lang == "de" else f"feature-graphic-{lang}.png"
        out_path = os.path.join(HERE, filename)
        generate_feature_graphic(lang, out_path)

    shutil.copyfile(
        os.path.join(HERE, "feature-graphic.png"),
        "/Users/robinrehbein/.gemini/antigravity/brain/c36a448b-444d-49d7-9e40-2c1857b72956/preview_feature_de.png",
    )
    shutil.copyfile(
        os.path.join(HERE, "feature-graphic-en.png"),
        "/Users/robinrehbein/.gemini/antigravity/brain/c36a448b-444d-49d7-9e40-2c1857b72956/preview_feature_en.png",
    )


if __name__ == "__main__":
    main()

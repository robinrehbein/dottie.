#!/usr/bin/env python3
"""Reproducible vertical (1080x1920, 30 fps, 17.5 s) promo video generator
for DOTTIE. — Google Play, TikTok, Instagram Reels & YouTube Shorts.

Generates:
  1. Synthesized NES-style chiptune WAV soundtrack (`wave` + `math` only).
  2. 6-beat gameplay story using real `skin_paint`, `pixel_dot`, `twist_paint`,
     and `strings.xml` resources:
       0.0 -  2.5 s : Start-Tap (glowing green zone + coaching hand)
       2.5 -  6.0 s : Perfect Streak (+2, +3, +4, +5)
       6.0 - 10.5 s : Bombs & Fog Twists (running red mine lights + BLIND! +1)
      10.5 - 13.0 s : Near-Miss ("0.02s TOO EARLY / BOOM!")
      13.0 - 15.5 s : 49-Skin Live Showcase (animated skins orbiting)
      15.5 - 17.5 s : CTA Endcard ("DOTTIE." + Google Play & Wear OS)
  3. Keyframe PNGs + 3x2 Storyboard + lightweight preview GIF per language.
  4. Full 1080x1920 30 fps MP4 via `ffmpeg` when installed (otherwise prints
     exact `ffmpeg` command and platform export guide).

Usage:
    python3 store/generate_promo_video.py --lang en
    python3 store/generate_promo_video.py --lang all
"""

import argparse
import math
import os
import shutil
import struct
import subprocess
import sys
import wave

from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import generate_screenshots as gs  # noqa: E402
import skin_paint as sp  # noqa: E402
import twist_paint as tp  # noqa: E402
from pixel_dot import OUTLINE, WHITE  # noqa: E402

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
W, H = gs.W, gs.H
FPS = 30
DURATION = 17.5
TOTAL_FRAMES = int(round(DURATION * FPS))
SAMPLE_RATE = 44100

LANGS = ("en", "de", "es", "pt", "fr")

# Captions intentionally avoid capital "M" because Bytesized renders "M" like "N".
PROMO_COPY = {
    "en": {
        "hook1": "ONE TAP DECIDES.",
        "hook2": "TAP IN THE GREEN.",
        "perfect": "PERFECT!",
        "twist1": "TWISTS AT EVERY STAGE",
        "twist2": "FOG + BOMBS!",
        "near_time": "0.02s",
        "near_label": "SO CLOSE!",
        "skins_head": "49 SKINS",
        "skins_sub": "ONE DOT, EVERY LOOK",
        "cta_line1": "ONE TAP. PURE TIMING.",
        "cta_line2": "GOOGLE PLAY · WEAR OS",
    },
    "de": {
        "hook1": "EIN TAP ENTSCHEIDET.",
        "hook2": "TIPPE INS GRÜNE.",
        "perfect": "PERFEKT!",
        "twist1": "NEUE TWISTS AB STUFE 5",
        "twist2": "NEBEL + BOMBEN!",
        "near_time": "0,02s",
        "near_label": "KNAPP!",
        "skins_head": "49 SKINS",
        "skins_sub": "EIN PUNKT, VIELE KLEIDER",
        "cta_line1": "EIN TAP. PURES TIMING.",
        "cta_line2": "GOOGLE PLAY · WEAR OS",
    },
    "es": {
        "hook1": "UN TOQUE DECIDE.",
        "hook2": "TOCA EN LO VERDE.",
        "perfect": "¡PERFECTO!",
        "twist1": "GIROS EN CADA NIVEL",
        "twist2": "¡NIEBLA + BOMBAS!",
        "near_time": "0,02s",
        "near_label": "¡POR POCO!",
        "skins_head": "49 SKINS",
        "skins_sub": "UN PUNTO, CADA ESTILO",
        "cta_line1": "UN TOQUE. PURO TIMING.",
        "cta_line2": "GOOGLE PLAY · WEAR OS",
    },
    "pt": {
        "hook1": "TOQUE NO VERDE.",
        "hook2": "O PRIMEIRO VALE.",
        "perfect": "PERFEITO!",
        "twist1": "DESAFIOS A CADA FASE",
        "twist2": "NEBLINA + BOMBAS!",
        "near_time": "0,02s",
        "near_label": "QUASE LÁ!",
        "skins_head": "49 SKINS",
        "skins_sub": "PONTO ÚNICO, VÁRIAS CORES",
        "cta_line1": "UM TOQUE. PURO TIMING.",
        "cta_line2": "GOOGLE PLAY · WEAR OS",
    },
    "fr": {
        "hook1": "UN APPUI DÉCIDE.",
        "hook2": "TOUCHE LE VERT.",
        "perfect": "PARFAIT !",
        "twist1": "DÉFIS À CHAQUE PALIER",
        "twist2": "BRUME + BOMBES !",
        "near_time": "0,02s",
        "near_label": "SI PRÈS !",
        "skins_head": "49 SKINS",
        "skins_sub": "UN POINT, CHAQUE STYLE",
        "cta_line1": "UN APPUI. PUR TIMING.",
        "cta_line2": "GOOGLE PLAY · WEAR OS",
    },
}

SHOWCASE_SKINS = [
    "KLASSIK", "REGENBOGEN", "DIAMANT", "PHOENIX",
    "GALAXIE", "BIENE", "MELONE", "POKAL",
    "NEON", "STERNCHEN", "ORDEN", "THERMO",
]


# ===== NES-Style Chiptune Audio Synthesizer =====

def _midi_hz(note):
    return 440.0 * (2.0 ** ((note - 69) / 12.0))


def _pulse(phase, duty=0.25):
    return 1.0 if (phase % 1.0) < duty else -1.0


def _triangle(phase):
    p = phase % 1.0
    return 4.0 * p - 1.0 if p < 0.5 else 3.0 - 4.0 * p


def _noise_sample(idx):
    # Deterministic LFSR-style pseudo-noise for crisp NES hi-hat/snare/boom.
    x = ((idx * 1103515245 + 12345) >> 16) & 0x7FFF
    return (x / 16384.0) - 1.0


def synthesize_audio(wav_path):
    """Generates a 17.5 s 44.1 kHz mono chiptune WAV synced to video beats."""
    n_samples = int(round(DURATION * SAMPLE_RATE))
    buf = [0.0] * n_samples

    # 140 BPM eighth notes (~0.2143 s each)
    step_sec = 60.0 / 140.0 / 2.0
    melody_notes = [
        72, 76, 79, 84, 79, 76, 74, 79,
        72, 76, 79, 84, 83, 79, 76, 74,
        77, 81, 84, 86, 84, 81, 79, 76,
        74, 79, 83, 86, 84, 83, 79, 76,
    ]
    bass_notes = [
        48, 48, 55, 48, 50, 50, 55, 50,
        48, 48, 55, 48, 55, 55, 52, 50,
        53, 53, 60, 53, 55, 55, 62, 55,
        55, 55, 59, 55, 48, 55, 60, 48,
    ]

    def add_tone(t0, dur, f0, f1, wave_fn, vol):
        i0 = max(0, int(t0 * SAMPLE_RATE))
        i1 = min(n_samples, int((t0 + dur) * SAMPLE_RATE))
        phase = 0.0
        total = max(1, i1 - i0)
        for i in range(i0, i1):
            q = (i - i0) / total
            freq = f0 + (f1 - f0) * q
            env = min(1.0, q * 18.0) * ((1.0 - q) ** 1.4)
            phase += freq / SAMPLE_RATE
            buf[i] += wave_fn(phase) * vol * env

    # Background chiptune loop (0.0 -> 17.5 s, ducked during near-miss 10.5..12.6 s)
    total_steps = int(DURATION / step_sec)
    for s in range(total_steps):
        t0 = s * step_sec
        if 10.5 <= t0 < 12.6:
            continue
        m_note = melody_notes[s % len(melody_notes)]
        b_note = bass_notes[s % len(bass_notes)]
        add_tone(t0, step_sec * 0.85, _midi_hz(m_note), _midi_hz(m_note),
                 lambda p: _pulse(p, 0.25), 0.14)
        add_tone(t0, step_sec * 0.95, _midi_hz(b_note), _midi_hz(b_note),
                 _triangle, 0.22)
        if s % 2 == 1:
            # Crisp hi-hat tick
            add_tone(t0, 0.045, 1.0, 1.0,
                     lambda p, base=s * 997: _noise_sample(int(p * 1000) + base), 0.09)

    # Synced gameplay SFX cues
    # 1. Start tap (1.15 s)
    add_tone(1.15, 0.18, 523.25, 1046.5, lambda p: _pulse(p, 0.5), 0.28)
    # 2. Perfect hits ascending (2.8, 3.6, 4.4, 5.2 s)
    for idx, t_hit in enumerate((2.8, 3.6, 4.4, 5.2)):
        base_f = 587.33 * (1.12 ** idx)
        add_tone(t_hit, 0.12, base_f, base_f * 1.5, lambda p: _pulse(p, 0.25), 0.28)
        add_tone(t_hit + 0.07, 0.16, base_f * 1.5, base_f * 2.0, lambda p: _pulse(p, 0.25), 0.25)
    # 3. Blind hit in fog (8.5 s)
    add_tone(8.5, 0.24, 659.25, 1318.5, lambda p: _pulse(p, 0.125), 0.30)
    # 4. Near-miss BOOM! (10.65 s)
    add_tone(10.65, 0.55, 220.0, 55.0, lambda p: _pulse(p, 0.5), 0.32)
    i0 = int(10.65 * SAMPLE_RATE)
    i1 = min(n_samples, int(11.35 * SAMPLE_RATE))
    for i in range(i0, i1):
        q = (i - i0) / max(1, i1 - i0)
        buf[i] += _noise_sample(i) * 0.35 * ((1.0 - q) ** 2.0)
    # 5. Skin showcase arpeggio (13.0 .. 15.2 s)
    for k in range(8):
        f = _midi_hz(72 + (k * 3) % 15)
        add_tone(13.0 + k * 0.25, 0.20, f, f * 1.02, lambda p: _pulse(p, 0.25), 0.22)
    # 6. CTA endcard chord (15.5 s)
    for note in (60, 64, 67, 72):
        add_tone(15.5, 1.8, _midi_hz(note), _midi_hz(note), lambda p: _pulse(p, 0.25), 0.13)

    os.makedirs(os.path.dirname(wav_path), exist_ok=True)
    with wave.open(wav_path, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(SAMPLE_RATE)
        frames = bytearray()
        for sample in buf:
            clamped = max(-0.95, min(0.95, sample))
            frames += struct.pack("<h", int(clamped * 32767))
        wf.writeframes(bytes(frames))


# ===== Frame Renderer (1080x1920) =====

def _draw_top_caption(scene, line1, line2, color2=gs.GOLD):
    scene.text_center(110, line1, 86, WHITE)
    scene.text_center(220, line2, 66, color2)


def render_frame(t, lang):
    """Renders a single 1080x1920 RGB PIL Image at timestamp [t] in seconds."""
    c = PROMO_COPY[lang]
    T = gs.STRINGS[lang]

    # Beat 1: 0.0 -> 2.5 s (Start-Tap)
    if t < 2.5:
        local = t / 2.5
        s = gs.Scene(gs.SKY_STAGES[0])
        s.cloud(70 + local * 30, 420, 14)
        s.cloud(760 - local * 20, 560, 10)
        s.ground()
        s.scenery()
        zone = gs.READY_ZONE
        s.track(gs.TRACK_CX, gs.TRACK_CY, gs.TRACK_R, zone, gs.READY_HALF, glow=True)
        dot_a = zone - 0.9 + local * 1.15
        s.dot_on_track(dot_a, gs.DOT_R)
        pressed = t >= 1.15
        u = max(1, int(gs.TRACK_R / 30.6))
        if pressed:
            s.text_center(gs.SCORE_Y - 120, "1", 170, WHITE)
            s.text_center(gs.SCORE_Y + 55, "+1", 72, gs.GRASS_LIGHT)
        else:
            tp.draw_hand(s.d, gs.TRACK_CX, gs.TRACK_CY - u, u, OUTLINE, gs.SKY_STAGES[0], pressed=False)
            s.text_center(gs.TRACK_CY + gs.TRACK_R + 90, T["ready_hint"], 42, WHITE)
        if 1.15 <= t < 1.55:
            tp.draw_hand(s.d, gs.TRACK_CX, gs.TRACK_CY + 140, u, OUTLINE, gs.SKY_STAGES[0], pressed=True)
        _draw_top_caption(s, c["hook1"], c["hook2"])
        return s.img

    # Beat 2: 2.5 -> 6.0 s (Perfect Streak)
    if t < 6.0:
        local = t - 2.5
        stage = min(2, 1 + int(local / 1.7))
        s = gs.Scene(gs.SKY_STAGES[stage])
        s.cloud(100 + local * 18, 430, 12)
        s.ground()
        s.scenery()
        step_idx = min(3, int(local / 0.88))
        scores = (4, 7, 11, 16)
        bonuses = ("+2", "+3", "+4", "+5")
        zone = -0.8 + step_idx * 1.4
        s.track(gs.TRACK_CX, gs.TRACK_CY, gs.TRACK_R, zone, 0.36)
        sub = (local % 0.88) / 0.88
        dot_a = zone - 0.6 + sub * 1.2
        s.dot_on_track(dot_a, gs.DOT_R, "GOLD", sp.SkinState(elapsed=t, score=scores[step_idx]))
        s.text_center(gs.SCORE_Y, str(scores[step_idx]), 190, WHITE)
        pop_y = gs.SCORE_Y + 195 - int(sub * 36)
        s.text_center(pop_y, f"{c['perfect']} {bonuses[step_idx]}", 64, gs.GOLD)
        _draw_top_caption(s, c["hook1"], f"{c['perfect']} {bonuses[step_idx]}")
        return s.img

    # Beat 3: 6.0 -> 10.5 s (Fog + Bombs Twist)
    if t < 10.5:
        local = t - 6.0
        s = gs.Scene(gs.SKY_STAGES[4])
        s.stars(24)
        s.ground()
        s.scenery()
        zone = 2.4
        half = 0.35
        mine_step = int(local * 6)
        s.track(gs.TRACK_CX, gs.TRACK_CY, gs.TRACK_R, zone, half, mines=(-0.8, 0.4, mine_step))
        u = max(2, round(2 * gs.DOT_R / 13))
        speed = 2.4 + 18 * 0.07
        fog_start = zone - half - 0.12 * speed
        fog_end = zone - half * 0.5
        dot_a = fog_start - 1.1 + (local / 4.5) * 1.75
        if not (fog_start <= dot_a <= fog_end):
            s.dot_on_track(dot_a, gs.DOT_R, "PRISMA", sp.SkinState(elapsed=t, score=22))
        s.fog(gs.TRACK_CX, gs.TRACK_CY, gs.TRACK_R, fog_start, fog_end, u)
        s.text_center(gs.SCORE_Y, "23" if t >= 8.5 else "22", 190, WHITE)
        if t >= 8.5:
            s.text_center(gs.SCORE_Y + 195, T["fog_blind_plus"].replace("%1$d", "1"), 60, gs.GRASS_LIGHT)
        else:
            s.text_center(gs.SCORE_Y + 195, T["death_bomb_lesson"], 56, gs.ACCENT)
        _draw_top_caption(s, c["twist1"], c["twist2"], gs.RECORD_YELLOW)
        return s.img

    # Beat 4: 10.5 -> 13.0 s (Near-Miss: 0.02s / BOOM!)
    if t < 13.0:
        local = t - 10.5
        flash = local < 0.16
        bg = gs.RECORD_RED if flash else gs.SKY_STAGES[6]
        s = gs.Scene(bg)
        if not flash:
            s.stars(32)
        s.ground()
        s.scenery()
        zone = -0.9
        s.track(gs.TRACK_CX, gs.TRACK_CY, gs.TRACK_R, zone, 0.32, mines=(2.2, 0.4, int(local * 8)))
        s.dot_on_track(zone - 0.40, gs.DOT_R, "KLASSIK")
        s.text_center(gs.SCORE_Y - 10, c["near_time"], 160, gs.RECORD_YELLOW)
        s.text_center(gs.SCORE_Y + 165, T["death_trap"], 96, gs.RECORD_RED if not flash else WHITE)
        s.text_center(1390, T["tap_retry"], 54, WHITE)
        _draw_top_caption(s, c["near_label"], T["death_early"], gs.RECORD_YELLOW)
        return s.img

    # Beat 5: 13.0 -> 15.5 s (49-Skin Live Showcase)
    if t < 15.5:
        local = t - 13.0
        s = gs.Scene(gs.SKY_STAGES[5])
        s.stars(36)
        s.ground()
        s.scenery()
        _draw_top_caption(s, c["skins_head"], c["skins_sub"])
        st = sp.SkinState(elapsed=t * 1.4, score=30, perfect_streak=4, hour=22, month=10)
        for idx, skin in enumerate(SHOWCASE_SKINS):
            angle = idx / len(SHOWCASE_SKINS) * 2 * math.pi + local * 0.9
            rx = gs.TRACK_CX + math.cos(angle) * 340
            ry = 980 + math.sin(angle) * 340
            s.dot(rx, ry, 58, skin, st, facing_left=math.sin(angle) > 0)
        s.dot(gs.TRACK_CX, 980, 105, "REGENBOGEN", st)
        return s.img

    # Beat 6: 15.5 -> 17.5 s (CTA Endcard)
    local = t - 15.5
    s = gs.Scene(gs.SKY_STAGES[6])
    s.stars(42)
    s.ground()
    s.scenery()
    s.text_center(360, "DOTTIE.", 210, WHITE)
    bounce = abs(math.sin(local * 5.0)) * 36
    s.dot(gs.TRACK_CX, 820 - bounce, 140, "KLASSIK")
    s.text_center(1060, c["cta_line1"], 68, gs.GOLD)
    s.text_center(1170, c["cta_line2"], 54, WHITE)
    return s.img


def build_promo_for_lang(lang, out_dir, wav_path, make_gif=True, dump_frames=False):
    kf_dir = os.path.join(out_dir, "keyframes", lang)
    os.makedirs(kf_dir, exist_ok=True)

    # 1. Six representative keyframes + 3x2 storyboard contact sheet
    key_moments = [
        ("01-start", 1.35),
        ("02-perfect", 4.10),
        ("03-twist", 8.70),
        ("04-nearmiss", 11.20),
        ("05-skins", 14.00),
        ("06-endcard", 16.30),
    ]
    thumbs = []
    for name, ts in key_moments:
        img = render_frame(ts, lang).convert("RGB")
        kf_path = os.path.join(kf_dir, f"{name}.png")
        img.save(kf_path)
        thumbs.append(img.resize((360, 640), Image.Resampling.NEAREST))

    board = Image.new("RGB", (360 * 3, 640 * 2), OUTLINE)
    for idx, th in enumerate(thumbs):
        board.paste(th, ((idx % 3) * 360, (idx // 3) * 640))
    sb_path = os.path.join(out_dir, f"storyboard-{lang}.png")
    board.save(sb_path)
    print(f"[{lang}] storyboard: {os.path.relpath(sb_path, REPO)} ({board.size})")

    # 2. Lightweight animated preview GIF (270x480 @ 10 fps)
    if make_gif:
        gif_frames = []
        gif_fps = 10
        for f in range(int(round(DURATION * gif_fps))):
            im = render_frame(f / gif_fps, lang).resize(
                (270, 480), Image.Resampling.NEAREST
            )
            gif_frames.append(im.convert("P", palette=Image.Palette.ADAPTIVE, colors=64))
        gif_path = os.path.join(out_dir, f"dottie-promo-{lang}.gif")
        gif_frames[0].save(
            gif_path,
            save_all=True,
            append_images=gif_frames[1:],
            duration=int(1000 / gif_fps),
            loop=0,
            optimize=True,
        )
        print(f"[{lang}] preview gif: {os.path.relpath(gif_path, REPO)} "
              f"({os.path.getsize(gif_path) // 1024} KB)")

    # 3. Optional raw PNG sequence or direct ffmpeg MP4 encode
    ffmpeg = shutil.which("ffmpeg")
    mp4_path = os.path.join(out_dir, f"dottie-promo-{lang}.mp4")
    if ffmpeg:
        cmd = [
            ffmpeg, "-y",
            "-f", "rawvideo", "-pix_fmt", "rgb24",
            "-s", f"{W}x{H}", "-r", str(FPS),
            "-i", "-",
            "-i", wav_path,
            "-c:v", "libx264", "-pix_fmt", "yuv420p", "-preset", "medium", "-crf", "18",
            "-c:a", "aac", "-b:a", "192k",
            "-shortest", "-movflags", "+faststart",
            mp4_path,
        ]
        proc = subprocess.Popen(cmd, stdin=subprocess.PIPE)
        for idx in range(TOTAL_FRAMES):
            frame = render_frame(idx / FPS, lang).convert("RGB")
            proc.stdin.write(frame.tobytes())
        proc.stdin.close()
        ret = proc.wait()
        if ret != 0:
            raise SystemExit(f"ffmpeg failed with exit code {ret}")
        print(f"[{lang}] rendered MP4: {os.path.relpath(mp4_path, REPO)}")
    else:
        if dump_frames:
            frames_dir = os.path.join(out_dir, "frames", lang)
            os.makedirs(frames_dir, exist_ok=True)
            for idx in range(TOTAL_FRAMES):
                render_frame(idx / FPS, lang).convert("RGB").save(
                    os.path.join(frames_dir, f"frame_{idx:04d}.png")
                )
        print(f"[{lang}] ffmpeg not found — skipped MP4. To render 1080x1920 30fps MP4:")
        print(f"  python3 store/generate_promo_video.py --lang {lang}  # with ffmpeg on PATH")
        print(f"  # Or pipe / assemble PNG frames:")
        print(f"  ffmpeg -y -framerate {FPS} -i store/promo/frames/{lang}/frame_%04d.png "
              f"-i {os.path.relpath(wav_path, REPO)} -c:v libx264 -pix_fmt yuv420p "
              f"-crf 18 -c:a aac -b:a 192k -shortest -movflags +faststart "
              f"{os.path.relpath(mp4_path, REPO)}")


def write_promo_readme(out_dir):
    readme = """# DOTTIE. Promo Video Pipeline (`1080x1920`, `30 fps`, `17.5 s`)

Generated by `python3 store/generate_promo_video.py`.

## Contents
- `dottie-promo-audio.wav` — 44.1 kHz synthesized NES-style chiptune track + beat-synced SFX
- `keyframes/<lang>/01..06.png` — 1080×1920 9:16 keyframes for all 5 store languages (`en`, `de`, `es`, `pt`, `fr`)
- `storyboard-<lang>.png` — 3×2 contact sheets
- `dottie-promo-<lang>.gif` — lightweight preview animations (270×480 @ 10 fps)

## Rendering Full 1080×1920 MP4 (requires `ffmpeg`)
Install `ffmpeg` (e.g. `brew install ffmpeg`), then run:

```bash
python3 store/generate_promo_video.py --lang all
```

Or export PNG frames and encode manually:

```bash
python3 store/generate_promo_video.py --lang en --render-frames --no-gif
ffmpeg -y -framerate 30 -i store/promo/frames/en/frame_%04d.png \\
  -i store/promo/dottie-promo-audio.wav \\
  -c:v libx264 -pix_fmt yuv420p -crf 18 -c:a aac -b:a 192k \\
  -shortest -movflags +faststart store/promo/dottie-promo-en.mp4
```

## Channel Specs
- **Google Play Store**: Upload YouTube link (unlisted/public) of the 16:9 or 9:16 promo video (or Shorts link); no overlays/badges obstructing the UI.
- **TikTok / Instagram Reels / YouTube Shorts**: 1080×1920 (9:16), 30 fps, H.264 `yuv420p`, AAC 44.1 kHz, 17.5 s — ready to upload directly.
"""
    with open(os.path.join(out_dir, "README.md"), "w", encoding="utf-8") as f:
        f.write(readme)


def main():
    parser = argparse.ArgumentParser(description="DOTTIE. Promo Video Generator")
    parser.add_argument("--lang", default="all", choices=(*LANGS, "all"))
    parser.add_argument("--out-dir", default=os.path.join(REPO, "store/promo"))
    parser.add_argument("--no-gif", action="store_true")
    parser.add_argument("--render-frames", action="store_true")
    args = parser.parse_args()

    os.makedirs(args.out_dir, exist_ok=True)
    wav_path = os.path.join(args.out_dir, "dottie-promo-audio.wav")
    synthesize_audio(wav_path)
    print(f"Synthesized audio: {os.path.relpath(wav_path, REPO)} "
          f"({os.path.getsize(wav_path) // 1024} KB)")

    targets = LANGS if args.lang == "all" else (args.lang,)
    for lang in targets:
        build_promo_for_lang(
            lang, args.out_dir, wav_path,
            make_gif=not args.no_gif, dump_frames=args.render_frames
        )
    write_promo_readme(args.out_dir)


if __name__ == "__main__":
    main()

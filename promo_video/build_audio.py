#!/usr/bin/env python3
"""
Synthesizes a warm, refined 28-second editorial ambient soundtrack + tactile foley SFX
for the SwipePP 9:16 promo video (48kHz 16-bit stereo WAV).
Zero external dependencies — pure Python stdlib (math, wave, struct, random).
"""
import math
import os
import random
import struct
import wave

SAMPLE_RATE = 48000
DURATION = 28.0
TOTAL_SAMPLES = int(SAMPLE_RATE * DURATION)


def midi_to_hz(note: float) -> float:
    return 440.0 * (2.0 ** ((note - 69.0) / 12.0))


def smoothstep(edge0: float, edge1: float, x: float) -> float:
    if x <= edge0:
        return 0.0
    if x >= edge1:
        return 1.0
    t = (x - edge0) / (edge1 - edge0)
    return t * t * (3.0 - 2.0 * t)


def add_pad_chord(buf_l, buf_r, start_s: float, end_s: float, notes, amp: float = 0.055):
    """Warm stereo Rhodes/glass pad chord with slow attack, gentle stereo detune, and lush release."""
    i0 = max(0, int(start_s * SAMPLE_RATE))
    i1 = min(TOTAL_SAMPLES, int((end_s + 1.8) * SAMPLE_RATE))
    attack = 1.15
    release = 1.8
    dur = end_s - start_s
    freqs = [(midi_to_hz(n), midi_to_hz(n) * 1.0018, 2.0 * math.pi * (idx * 0.37)) for idx, n in enumerate(notes)]
    inv_n = 1.0 / max(1, len(notes))

    for i in range(i0, i1):
        t = (i - i0) / SAMPLE_RATE
        if t < attack:
            env = smoothstep(0.0, attack, t)
        elif t <= dur:
            env = 1.0
        else:
            env = 1.0 - smoothstep(dur, dur + release, t)
        if env <= 0.0001:
            continue
        # Subtle breathing LFO
        lfo = 0.90 + 0.10 * math.sin(2.0 * math.pi * 0.22 * t)
        val_l = 0.0
        val_r = 0.0
        for fl, fr, ph in freqs:
            wl = 2.0 * math.pi * fl * t + ph
            wr = 2.0 * math.pi * fr * t + ph + 0.4
            # Fundamental + soft 2nd harmonic + whisper 3rd harmonic (warm Rhodes character)
            val_l += 0.72 * math.sin(wl) + 0.22 * math.sin(2.0 * wl) + 0.06 * math.sin(3.0 * wl)
            val_r += 0.72 * math.sin(wr) + 0.22 * math.sin(2.0 * wr) + 0.06 * math.sin(3.0 * wr)
        gain = amp * inv_n * env * lfo
        buf_l[i] += val_l * gain
        buf_r[i] += val_r * gain


def add_bell_note(buf_l, buf_r, start_s: float, midi_note: float, amp: float = 0.085, decay: float = 2.1, pan: float = 0.0):
    """Delicate felt-piano / champagne-glass harmonic pluck."""
    i0 = max(0, int(start_s * SAMPLE_RATE))
    length_s = decay * 3.2
    i1 = min(TOTAL_SAMPLES, int((start_s + length_s) * SAMPLE_RATE))
    f = midi_to_hz(midi_note)
    gl = amp * math.cos((pan + 1.0) * math.pi * 0.25)
    gr = amp * math.sin((pan + 1.0) * math.pi * 0.25)

    for i in range(i0, i1):
        t = (i - i0) / SAMPLE_RATE
        atk = min(1.0, t / 0.012)
        env1 = math.exp(-t / decay)
        env2 = math.exp(-t / (decay * 0.35))
        env3 = math.exp(-t / (decay * 0.14))
        w = 2.0 * math.pi * f * t
        s = atk * (0.74 * math.sin(w) * env1 + 0.20 * math.sin(2.0 * w) * env2 + 0.06 * math.sin(3.0 * w) * env3)
        buf_l[i] += s * gl
        buf_r[i] += s * gr


def add_seal_stamp(buf_l, buf_r, start_s: float, amp: float = 0.16):
    """Warm wooden ink-seal thump (low pitch-dropping sine + short paper brush)."""
    i0 = max(0, int(start_s * SAMPLE_RATE))
    i1 = min(TOTAL_SAMPLES, int((start_s + 0.28) * SAMPLE_RATE))
    rng = random.Random(int(start_s * 1000))
    lp = 0.0
    for i in range(i0, i1):
        t = (i - i0) / SAMPLE_RATE
        freq = 148.0 * math.exp(-t * 16.0) + 58.0
        thump = math.sin(2.0 * math.pi * freq * t) * math.exp(-t * 20.0)
        noise = (rng.random() * 2.0 - 1.0)
        lp = lp * 0.84 + noise * 0.16
        click = lp * math.exp(-t * 48.0) * 0.35
        s = (thump + click) * amp
        buf_l[i] += s
        buf_r[i] += s


def add_paper_whoosh(buf_l, buf_r, start_s: float, duration_s: float = 0.38, amp: float = 0.085, pan_dir: float = 0.0):
    """Silky magazine-page / card swipe air whoosh using band-smoothed noise."""
    i0 = max(0, int(start_s * SAMPLE_RATE))
    i1 = min(TOTAL_SAMPLES, int((start_s + duration_s) * SAMPLE_RATE))
    rng = random.Random(int(start_s * 1000) + 7)
    lp1 = 0.0
    lp2 = 0.0
    for i in range(i0, i1):
        t = (i - i0) / SAMPLE_RATE
        u = t / duration_s
        env = math.sin(math.pi * u) ** 1.6
        n = rng.random() * 2.0 - 1.0
        # Sweeping filter coefficient mimics silky air swipe
        alpha = 0.08 + 0.16 * math.sin(math.pi * u)
        lp1 += alpha * (n - lp1)
        lp2 += (alpha * 0.55) * (lp1 - lp2)
        band = (lp1 - lp2) * 2.8
        s = band * env * amp
        pan = pan_dir * (u * 2.0 - 1.0) * 0.45
        gl = math.cos((pan + 1.0) * math.pi * 0.25)
        gr = math.sin((pan + 1.0) * math.pi * 0.25)
        buf_l[i] += s * gl
        buf_r[i] += s * gr


def add_treasure_chime(buf_l, buf_r, start_s: float):
    """Luminous champagne-gold 3-note crystalline shimmer chord."""
    add_bell_note(buf_l, buf_r, start_s + 0.00, 74, amp=0.095, decay=1.9, pan=-0.25)  # D5
    add_bell_note(buf_l, buf_r, start_s + 0.07, 78, amp=0.090, decay=2.1, pan=0.05)   # F#5
    add_bell_note(buf_l, buf_r, start_s + 0.15, 81, amp=0.085, decay=2.4, pan=0.30)   # A5
    add_bell_note(buf_l, buf_r, start_s + 0.24, 88, amp=0.060, decay=2.6, pan=-0.10)  # E6


def generate_audio(output_wav: str):
    buf_l = [0.0] * TOTAL_SAMPLES
    buf_r = [0.0] * TOTAL_SAMPLES

    # 1. Warm Editorial Harmonic Pad Progression (Dmaj9 -> Bm9 -> Gmaj9 -> A6/9 -> Dmaj9)
    # Act 1 (0.0 - 5.2s): Dmaj9 (D3, A3, C#4, E4, F#4)
    add_pad_chord(buf_l, buf_r, 0.1, 5.2, [50, 57, 61, 64, 66], amp=0.19)
    # Act 2a (5.0 - 9.2s): Bm9 (B2, F#3, A3, C#4, D4)
    add_pad_chord(buf_l, buf_r, 5.0, 9.2, [47, 54, 57, 61, 62], amp=0.19)
    # Act 2b (9.0 - 13.2s): Gmaj9 (G2, D3, F#3, A3, B3)
    add_pad_chord(buf_l, buf_r, 9.0, 13.2, [43, 50, 54, 57, 59], amp=0.20)
    # Act 3 (13.0 - 19.2s): Dmaj9 lifted voicing (D3, A3, E4, F#4, A4)
    add_pad_chord(buf_l, buf_r, 13.0, 19.2, [50, 57, 64, 66, 69], amp=0.21)
    # Act 4 (19.0 - 24.0s): A6/9 -> Gmaj9 warm editorial bridge
    add_pad_chord(buf_l, buf_r, 19.0, 23.9, [45, 52, 57, 61, 66], amp=0.20)
    # Act 5 (23.7 - 27.6s): Dmaj9 resolution
    add_pad_chord(buf_l, buf_r, 23.7, 26.8, [50, 57, 62, 66, 69, 76], amp=0.22)

    # 2. Delicate Felt-Piano Melodic Motifs synced to visual chapters
    motif = [
        # Act 1 opening notes
        (0.55, 66, 0.085, 2.2, -0.2),  # F#4
        (1.25, 69, 0.080, 2.2, 0.2),   # A4
        (2.05, 76, 0.090, 2.5, 0.0),   # E5
        (3.30, 74, 0.075, 2.2, -0.15), # D5
        # Act 2 rhythmic delicate pulse
        (5.20, 73, 0.080, 1.8, -0.25), # C#5
        (6.40, 74, 0.085, 1.7, 0.20),  # D5
        (7.70, 78, 0.080, 1.9, -0.10), # F#5
        (8.60, 76, 0.085, 1.8, 0.25),  # E5
        # Act 3 exhibition bloom
        (13.20, 74, 0.090, 2.4, -0.2), # D5
        (14.30, 78, 0.085, 2.3, 0.2),  # F#5
        (15.40, 81, 0.095, 2.6, 0.0),  # A5
        (16.80, 76, 0.075, 2.2, -0.15),# E5
        (17.90, 74, 0.075, 2.2, 0.15), # D5
        # Act 4 yearbook fan
        (19.25, 73, 0.085, 2.2, -0.25),# C#5
        (20.15, 76, 0.090, 2.4, 0.20), # E5
        (21.30, 81, 0.085, 2.5, 0.0),  # A5
        (22.60, 78, 0.075, 2.2, -0.15),# F#5
        # Act 5 brand lockup resolution
        (24.30, 74, 0.095, 3.0, -0.15),# D5
        (24.75, 78, 0.090, 3.0, 0.15), # F#5
        (25.25, 81, 0.085, 3.0, 0.0),  # A5
    ]
    for st, note, a, dec, pan in motif:
        add_bell_note(buf_l, buf_r, st, note, amp=a, decay=dec, pan=pan)

    # 3. Tactile Editorial Foley SFX synced to choreography
    # Act 1 vermilion seal stamp
    add_seal_stamp(buf_l, buf_r, 2.15, amp=0.14)
    # Act 2 Card 1 swipe-up release
    add_paper_whoosh(buf_l, buf_r, 6.35, duration_s=0.40, amp=0.09, pan_dir=-0.5)
    add_seal_stamp(buf_l, buf_r, 6.45, amp=0.11)
    # Act 2 Card 2 swipe-up release
    add_paper_whoosh(buf_l, buf_r, 8.55, duration_s=0.40, amp=0.09, pan_dir=0.5)
    add_seal_stamp(buf_l, buf_r, 8.65, amp=0.11)
    # Act 2 Card 3 swipe-down treasure chime
    add_paper_whoosh(buf_l, buf_r, 10.50, duration_s=0.42, amp=0.065, pan_dir=0.0)
    add_treasure_chime(buf_l, buf_r, 10.65)
    # Act 3 gallery gentle sweep
    add_paper_whoosh(buf_l, buf_r, 13.05, duration_s=0.55, amp=0.055, pan_dir=0.3)
    # Act 4 yearbook 3D fan flutter
    add_paper_whoosh(buf_l, buf_r, 19.30, duration_s=0.48, amp=0.075, pan_dir=-0.3)
    add_paper_whoosh(buf_l, buf_r, 19.55, duration_s=0.44, amp=0.060, pan_dir=0.3)
    # Act 5 lockup soft shimmer
    add_treasure_chime(buf_l, buf_r, 24.40)

    # Master soft-limiter & clean fade in/out
    os.makedirs(os.path.dirname(output_wav), exist_ok=True)
    with wave.open(output_wav, "wb") as wf:
        wf.setnchannels(2)
        wf.setsampwidth(2)
        wf.setframerate(SAMPLE_RATE)
        frames = bytearray(TOTAL_SAMPLES * 4)
        for i in range(TOTAL_SAMPLES):
            t = i / SAMPLE_RATE
            master = smoothstep(0.0, 0.35, t) * (1.0 - smoothstep(DURATION - 1.35, DURATION, t))
            sl = math.tanh(buf_l[i] * 1.35 * master)
            sr = math.tanh(buf_r[i] * 1.35 * master)
            il = max(-32767, min(32767, int(sl * 31000)))
            ir = max(-32767, min(32767, int(sr * 31000)))
            struct.pack_into("<hh", frames, i * 4, il, ir)
        wf.writeframes(frames)
    print(f"Synthesized soundtrack: {output_wav} ({DURATION}s, 48kHz stereo)")


if __name__ == "__main__":
    generate_audio("promo_video/work/soundtrack.wav")

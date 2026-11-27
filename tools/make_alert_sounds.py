"""Generates Fit's built-in alert sounds into app/src/main/res/raw/.

    python -I tools/make_alert_sounds.py

Everything is synthesized here, standard library only, so the sounds carry no third-party
license. Run it again after changing a sound. Keep each one under 3 seconds: the timer service
stops the sound when it dismisses the finished timer (COMPLETED_DISMISS_MS).
"""

import math
import random
import struct
import wave
from pathlib import Path

RATE = 22050  # Plenty for these tones (nothing above 8 kHz), and keeps the files small.
PEAK = 0.85  # Of full scale: loud, without clipping.
OUT = Path(__file__).resolve().parent.parent / "app" / "src" / "main" / "res" / "raw"


def struck(freq, seconds, partials):
    """A struck, decaying tone. partials: (frequency ratio, amplitude, decay per second)."""
    attack = 0.003
    samples = []
    for i in range(int(RATE * seconds)):
        t = i / RATE
        s = sum(a * math.exp(-d * t) * math.sin(2 * math.pi * freq * r * t) for r, a, d in partials)
        samples.append(s * min(1.0, t / attack))
    return samples


def held(seconds, voice, attack=0.006, release=0.012):
    """A steady tone with soft edges, so it starts and stops without a click."""
    n = int(RATE * seconds)
    samples = []
    for i in range(n):
        t = i / RATE
        edge = min(1.0, t / attack, (n - 1 - i) / RATE / release)
        samples.append(voice(t) * edge)
    return samples


def mix(length_seconds, placed):
    """Lays out (start second, samples) pairs on one track."""
    track = [0.0] * int(RATE * length_seconds)
    for start, samples in placed:
        offset = int(RATE * start)
        for i, s in enumerate(samples):
            if offset + i < len(track):
                track[offset + i] += s
    return track


def bell():
    """One clear, ringing strike."""
    return struck(880, 1.8, [(1, 1.0, 2.2), (2, 0.6, 3.0), (2.76, 0.4, 4.5), (5.4, 0.22, 7), (8.93, 0.1, 10)])


def boxing():
    """Three quick strikes, like the end of a round."""
    ding = struck(1250, 1.0, [(1, 1.0, 3.5), (1.51, 0.5, 4), (2.76, 0.35, 6), (3.9, 0.2, 9)])
    return mix(1.6, [(0, ding), (0.3, ding), (0.6, ding)])


def beep():
    """Two short electronic beeps, like a sports watch."""
    def voice(t):
        return math.sin(2 * math.pi * 1760 * t) + 0.2 * math.sin(2 * math.pi * 3520 * t)

    one = held(0.16, voice)
    return mix(0.42, [(0, one), (0.26, one)])


def whistle():
    """A coach's whistle: two close pitches beating, with a rattle and a little breath."""
    noise = random.Random(7)

    def voice(t):
        rattle = 0.75 + 0.25 * math.sin(2 * math.pi * 30 * t)
        tone = math.sin(2 * math.pi * 3100 * t) + 0.8 * math.sin(2 * math.pi * 3260 * t)
        return rattle * tone + 0.08 * noise.uniform(-1, 1)

    return held(0.75, voice, attack=0.015, release=0.04)


def chime():
    """Three rising notes, the gentlest of the set."""
    partials = [(1, 1.0, 5), (4, 0.25, 18)]
    return mix(
        1.2,
        [
            (0.0, struck(1047, 0.9, partials)),
            (0.15, struck(1319, 0.9, partials)),
            (0.3, struck(1568, 0.9, partials)),
        ],
    )


def write(name, samples):
    loudest = max(abs(s) for s in samples)
    n = len(samples)
    fade = int(RATE * 0.03)  # Ring-outs are cut by the track's length; end on silence anyway.
    frames = bytearray()
    for i, s in enumerate(samples):
        value = s / loudest * PEAK * min(1.0, (n - 1 - i) / fade)
        frames += struct.pack("<h", round(value * 32767))
    OUT.mkdir(parents=True, exist_ok=True)
    path = OUT / f"alert_{name}.wav"
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(bytes(frames))
    print(f"{path.name:20} {n / RATE:5.2f} s  {path.stat().st_size / 1024:6.1f} KB")


for sound in (bell, boxing, beep, whistle, chime):
    write(sound.__name__, sound())

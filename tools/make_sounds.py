"""Synthesizes the app's sound effects into app/src/main/res/raw/*.wav.

Every sound is made here from sine partials (bell-like tones with a short echo), so the app ships no
borrowed audio. Standard library only. Run from the repo root:  python3 tools/make_sounds.py
"""
import math
import struct
import wave
from pathlib import Path

RATE = 32000
OUT = Path(__file__).resolve().parent.parent / "app/src/main/res/raw"


def note(name: str) -> float:
    """'C6' -> Hz (A4 = 440)."""
    steps = {"C": -9, "D": -7, "E": -5, "F": -4, "G": -2, "A": 0, "B": 2}
    base, octave = name[:-1], int(name[-1])
    semis = steps[base[0]] + (1 if "#" in base else 0) + (octave - 4) * 12
    return 440.0 * 2 ** (semis / 12)


def bell(buf, start, freq, length, vol, bright=1.0):
    """A struck bell: slightly inharmonic partials, each with its own decay."""
    partials = [(1.0, 1.0, 3.2), (2.0, 0.45 * bright, 5.0), (3.01, 0.22 * bright, 7.5), (4.2, 0.10 * bright, 11.0)]
    i0 = int(start * RATE)
    n = int(length * RATE)
    for i in range(n):
        if i0 + i >= len(buf):
            break
        t = i / RATE
        attack = min(1.0, t / 0.004)              # 4 ms: no click
        s = 0.0
        for ratio, amp, decay in partials:
            s += amp * math.exp(-decay * t) * math.sin(2 * math.pi * freq * ratio * t)
        buf[i0 + i] += vol * attack * s


def blip(buf, start, f0, f1, length, vol):
    """A short sweep (UI sounds)."""
    i0 = int(start * RATE)
    n = int(length * RATE)
    phase = 0.0
    for i in range(n):
        if i0 + i >= len(buf):
            break
        k = i / n
        f = f0 + (f1 - f0) * k
        phase += 2 * math.pi * f / RATE
        env = min(1.0, i / (0.003 * RATE)) * (1 - k) ** 2
        buf[i0 + i] += vol * env * math.sin(phase)


def echo(buf, delays=((0.09, 0.28), (0.17, 0.16), (0.29, 0.08))):
    out = list(buf)
    for d, g in delays:
        k = int(d * RATE)
        for i in range(k, len(buf)):
            out[i] += g * buf[i - k]
    return out


def save(name, buf):
    peak = max(1e-9, max(abs(x) for x in buf))
    scale = 0.85 / peak
    fade = int(0.03 * RATE)                     # end on silence
    for i in range(fade):
        buf[-1 - i] *= i / fade
    OUT.mkdir(parents=True, exist_ok=True)
    with wave.open(str(OUT / f"{name}.wav"), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, x * scale)) * 32767)) for x in buf))
    print(f"{name}.wav  {len(buf) / RATE:.2f} s")


def silence(seconds):
    return [0.0] * int(seconds * RATE)


def unlock_bronze():
    b = silence(0.9)
    bell(b, 0.00, note("E5"), 0.8, 0.7)
    bell(b, 0.09, note("B5"), 0.8, 0.8)
    save("unlock_bronze", echo(b))


def unlock_silver():
    b = silence(1.1)
    for k, n in enumerate(["C6", "E6", "G6"]):
        bell(b, k * 0.08, note(n), 0.9, 0.75, bright=1.2)
    save("unlock_silver", echo(b))


def unlock_gold():
    b = silence(1.5)
    for k, n in enumerate(["G5", "B5", "D6", "G6"]):
        bell(b, k * 0.075, note(n), 1.1, 0.8, bright=1.3)
    for k, n in enumerate(["D7", "G7", "B7", "D7", "G7"]):   # sparkle
        bell(b, 0.34 + k * 0.05, note(n), 0.5, 0.18, bright=0.4)
    save("unlock_gold", echo(b))


def unlock_platinum():
    b = silence(2.0)
    for n in ["C5", "G5", "E6"]:                  # swell chord
        bell(b, 0.0, note(n), 1.8, 0.45, bright=0.8)
    for k, n in enumerate(["C6", "E6", "G6", "C7", "E7"]):
        bell(b, 0.12 + k * 0.07, note(n), 1.2, 0.6, bright=1.3)
    for k, n in enumerate(["G7", "C7", "E7", "G7", "C7", "E7"]):
        bell(b, 0.55 + k * 0.045, note(n), 0.5, 0.15, bright=0.3)
    save("unlock_platinum", echo(b))


def ui_tap():
    b = silence(0.06)
    blip(b, 0, 1800, 1300, 0.05, 0.5)
    save("ui_tap", b)


def ui_open():
    b = silence(0.2)
    blip(b, 0.00, 700, 1000, 0.07, 0.5)
    blip(b, 0.07, 1000, 1500, 0.09, 0.5)
    save("ui_open", b)


def ui_reset():
    b = silence(0.55)
    blip(b, 0.0, 1400, 220, 0.5, 0.6)
    bell(b, 0.0, note("G4"), 0.5, 0.15, bright=0.3)
    save("ui_reset", b)


if __name__ == "__main__":
    for fn in (unlock_bronze, unlock_silver, unlock_gold, unlock_platinum, ui_tap, ui_open, ui_reset):
        fn()

"""
Generates the short sounds of Greenhouse2D: a seed planted, a harvest, a bed cleared, a refusal, an order received and
an order delivered. Mono, 16 bits, 22050 Hz. Written for the project, always the same samples (a seed per sound).
Without dependency.

    python tools/make_greenhouse_sounds.py
"""
import math
import os
import random

from generate_sounds import OUT, PEAK, RATE, write_wav

# name: the notes (start in seconds, from and to in Hz, seconds, strength), then the earth moved (seconds, cutoff in Hz,
# strength), none for 0 second
SOUNDS = {
    "greenhouseplant": (((0.0, 180, 120, 0.10, 0.5),), (0.12, 1400, 1.0)),
    "greenhouseharvest": (((0.0, 420, 640, 0.09, 1.0), (0.06, 640, 900, 0.10, 0.8)), (0.06, 3000, 0.4)),
    "greenhouseclear": (((0.0, 140, 90, 0.12, 0.3),), (0.22, 2600, 1.0)),
    "greenhouserefuse": (((0.0, 210, 200, 0.09, 1.0), (0.11, 160, 150, 0.14, 1.0)), (0, 0, 0)),
    "greenhouseorder": (((0.0, 880, 880, 0.16, 0.8), (0.12, 1174, 1174, 0.30, 0.8)), (0, 0, 0)),
    "greenhousedeliver": (((0.0, 988, 988, 0.08, 0.9), (0.07, 1318, 1318, 0.09, 0.9), (0.15, 1568, 1568, 0.32, 1.0)),
                          (0, 0, 0)),
}


def sound(name):
    notes, (earth_seconds, cutoff, earth_strength) = SOUNDS[name]
    seconds = max([earth_seconds] + [start + length for start, _, _, length, _ in notes])
    count = round(seconds * RATE)
    values = [0.0] * count
    for start, tone_from, tone_to, length, strength in notes:
        first, steps = round(start * RATE), round(length * RATE)
        phase = 0.0
        for i in range(min(steps, count - first)):
            part = i / steps
            phase += 2 * math.pi * (tone_from + (tone_to - tone_from) * part) / RATE
            # A harmonic for the grain, no click at the ends
            wave = math.sin(phase) + 0.3 * math.sin(2 * phase)
            values[first + i] += strength * wave * min(1, i / (0.003 * RATE)) * (1 - part) ** 2
    generator = random.Random(name)
    smooth = 1 - math.exp(-2 * math.pi * cutoff / RATE)
    earth = 0.0
    for i in range(round(earth_seconds * RATE)):
        earth += smooth * (generator.uniform(-1, 1) - earth)
        values[i] += earth_strength * earth * min(1, i / (0.002 * RATE)) * (1 - i / (earth_seconds * RATE)) ** 2
    loudest = max(map(abs, values))
    return [value * PEAK / loudest for value in values]


def main():
    for name in SOUNDS:
        write_wav(os.path.join(OUT, name + ".wav"), sound(name))


if __name__ == "__main__":
    main()

"""
Generates the sounds of Throw2D: the loop of its wind, whose end meets its start, and three impacts of a stone on the
earth (the variants of resources/sounds/throwimpact.sound). Mono, 16 bits, 22050 Hz. Written for the project, always the
same samples (a seed per sound). Without dependency.

    python tools/make_throw_sounds.py
"""
import math
import os
import random

from generate_sounds import OUT, PEAK, RATE, band, turning, write_wav

WIND_SECONDS = 5

# name: seconds, the tone of the thump from and to (Hz), its decay (1/s), cutoff of the earth thrown (Hz), its decay
IMPACTS = {
    "throwimpact1": (0.32, 105, 48, 16, 900, 20),
    "throwimpact2": (0.30, 122, 55, 18, 1200, 24),
    "throwimpact3": (0.36, 92, 42, 14, 700, 17),
}


def normalized(values):
    middle = sum(values) / len(values)
    loudest = max(abs(value - middle) for value in values)
    return [(value - middle) * PEAK / loudest for value in values]


def wind():
    generator = random.Random("throwwind")
    count = WIND_SECONDS * RATE
    noise = [generator.uniform(-1, 1) for _ in range(count)]
    # Everything turns a whole number of times in the loop
    slow, fast = turning(count, 1, 0.1), turning(count, 4, 0.55)
    low = band(noise, lambda i: 260 + 90 * slow(i), 0.8)
    high = band(noise, lambda i: 620 + 240 * fast(i), 0.25)
    # Steadier than a gust: the strength of the wind is the volume the game gives
    return normalized([(0.75 + 0.15 * slow(i) + 0.1 * fast(i)) * (0.7 * low[i] + 0.2 * high[i]) for i in range(count)])


def impact(name):
    seconds, tone_from, tone_to, tone_decay, cutoff, earth_decay = IMPACTS[name]
    generator = random.Random(name)
    count = round(seconds * RATE)
    smooth = 1 - math.exp(-2 * math.pi * cutoff / RATE)
    earth = phase = 0.0
    values = []
    for i in range(count):
        time = i / RATE
        earth += smooth * (generator.uniform(-1, 1) - earth)
        phase += 2 * math.pi * (tone_from + (tone_to - tone_from) * i / count) / RATE
        value = 0.6 * math.sin(phase) * math.exp(-tone_decay * time) + earth * math.exp(-earth_decay * time)
        # No click: 1 ms at the start, 10 ms at the end
        values.append(value * min(1, time / 0.001, (count - 1 - i) / (0.01 * RATE)))
    loudest = max(map(abs, values))
    return [value * PEAK / loudest for value in values]


def main():
    write_wav(os.path.join(OUT, "throwwind.wav"), wind())
    for name in IMPACTS:
        write_wav(os.path.join(OUT, name + ".wav"), impact(name))


if __name__ == "__main__":
    main()

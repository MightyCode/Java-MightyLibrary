"""
Generates the short sounds of the demo (Sound2D, zone variants; the walker of its room): four footsteps, a filtered
noise over a low thump, and two hits, a noise that falls faster over a tone that slides down. Mono, 16 bits, 22050 Hz.
Written for the project, always the same samples (a seed per sound). Without dependency.

    python tools/generate_sounds.py
"""
import math
import os
import random
import struct
import wave

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "resources", "sounds")
RATE = 22050
# Of the loudest sample
PEAK = 0.8

# name: seconds, cutoff of the noise (Hz), its decay (1/s), its part, the tone from and to (Hz), its decay (1/s)
SOUNDS = {
    "footstep1": (0.14, 1500, 45, 0.7, 110, 70, 40),
    "footstep2": (0.13, 1900, 52, 0.75, 125, 80, 45),
    "footstep3": (0.15, 1200, 40, 0.65, 98, 62, 36),
    "footstep4": (0.14, 2300, 58, 0.8, 118, 74, 42),
    "hit1": (0.22, 3800, 30, 0.6, 320, 90, 20),
    "hit2": (0.24, 3000, 26, 0.55, 260, 75, 18),
}


def samples(name):
    seconds, cutoff, noise_decay, noise_part, tone_from, tone_to, tone_decay = SOUNDS[name]
    generator = random.Random(name)
    count = round(seconds * RATE)
    # Low-pass filter of the first order
    smooth = 1 - math.exp(-2 * math.pi * cutoff / RATE)
    noise = 0.0
    phase = 0.0
    values = []
    for i in range(count):
        time = i / RATE
        noise += smooth * (generator.uniform(-1, 1) - noise)
        phase += 2 * math.pi * (tone_from + (tone_to - tone_from) * i / count) / RATE
        value = noise_part * noise * math.exp(-noise_decay * time) \
            + (1 - noise_part) * math.sin(phase) * math.exp(-tone_decay * time)
        # No click: 1 ms at the start, 10 ms at the end
        value *= min(1, time / 0.001, (count - 1 - i) / (0.01 * RATE))
        values.append(value)
    loudest = max(abs(value) for value in values)
    return [value * PEAK / loudest for value in values]


def write_wav(path, values):
    with wave.open(path, "wb") as file:
        file.setnchannels(1)
        file.setsampwidth(2)
        file.setframerate(RATE)
        file.writeframes(b"".join(struct.pack("<h", round(value * 32767)) for value in values))


if __name__ == "__main__":
    for sound in SOUNDS:
        out = os.path.normpath(os.path.join(OUT, sound + ".wav"))
        write_wav(out, samples(sound))
        print(out)

"""
Generates the short sounds of the demo (Sound2D, zone variants; the walker of its room): four footsteps, a filtered
noise over a low thump, and two hits, a noise that falls faster over a tone that slides down. Mono, 16 bits, 22050 Hz.
Written for the project, always the same samples (a seed per sound). Without dependency.

Then the OGG files with loop points (the tags LOOPSTART and LOOPLENGTH, in samples), encoded by ffmpeg with libvorbis:
the short one of the tests of the library. They are in the repository: ffmpeg only makes them again.

    python tools/generate_sounds.py [--ffmpeg path/to/ffmpeg]
"""
import argparse
import math
import os
import random
import shutil
import struct
import subprocess
import sys
import tempfile
import wave

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
OUT = os.path.join(ROOT, "resources", "sounds")
TEST_OUT = os.path.join(ROOT, "mightylib", "src", "test", "resources", "sounds")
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


def write_wav(path, values, rate=RATE, channels=1):
    with wave.open(path, "wb") as file:
        file.setnchannels(channels)
        file.setsampwidth(2)
        file.setframerate(rate)
        file.writeframes(b"".join(struct.pack("<h", round(value * 32767)) for value in values))


# The OGG of the tests: a second in stereo, a tone that rises on the left and another that falls on the right, so that
# no two places of the file are alike
TEST_RATE = 44100
TEST_LOOP = (11000, 20000)


def loop_test():
    values = []
    for i in range(TEST_RATE):
        time = i / TEST_RATE
        values.append(0.5 * math.sin(2 * math.pi * (200 * time + 300 * time * time)))
        values.append(0.4 * math.sin(2 * math.pi * (900 * time - 250 * time * time)))
    return values


def ogg_command(ffmpeg, wav, ogg, loop_start, loop_length):
    """Always the same file for the same samples (bitexact: no version of the encoder, no random serial number)."""
    return [ffmpeg, "-hide_banner", "-loglevel", "error", "-y", "-i", wav, "-c:a", "libvorbis", "-q:a", "4",
            "-map_metadata", "-1", "-metadata", f"LOOPSTART={loop_start}", "-metadata", f"LOOPLENGTH={loop_length}",
            "-fflags", "+bitexact", "-flags:a", "+bitexact", ogg]


def write_ogg(ffmpeg, path, values, rate, channels, loop):
    with tempfile.TemporaryDirectory() as folder:
        wav = os.path.join(folder, "sound.wav")
        write_wav(wav, values, rate, channels)
        subprocess.run(ogg_command(ffmpeg, wav, path, *loop), check=True)


def main():
    parser = argparse.ArgumentParser(description="Generates the sounds of the demo and the OGG of the tests.")
    parser.add_argument("--ffmpeg", default=shutil.which("ffmpeg"), help="ffmpeg with libvorbis (default: of the PATH)")
    options = parser.parse_args()

    for sound in SOUNDS:
        out = os.path.normpath(os.path.join(OUT, sound + ".wav"))
        write_wav(out, samples(sound))
        print(out)

    if not options.ffmpeg:
        print("ffmpeg not found: the OGG files are not made again (install it, or give it with --ffmpeg)",
              file=sys.stderr)
        return 1
    out = os.path.normpath(os.path.join(TEST_OUT, "looped.ogg"))
    write_ogg(options.ffmpeg, out, loop_test(), TEST_RATE, 2, TEST_LOOP)
    print(out)
    return 0


if __name__ == "__main__":
    sys.exit(main())

"""
Generates the short sounds of the demo (Sound2D, zone variants; the walker of its room): four footsteps, a filtered
noise over a low thump, and two hits, a noise that falls faster over a tone that slides down; the loops of its map
(SoundMap2D): the water of a stream, a fire, the wind. Mono, 16 bits, 22050 Hz.
Written for the project, always the same samples (a seed per sound). Without dependency.

Then the OGG files with loop points (the tags LOOPSTART and LOOPLENGTH, in samples), encoded by ffmpeg with libvorbis:
the music of the zone stream, an introduction of 6 s then a loop of 24 s and an end, three layers of this music in a
file each (the zone music: sounds/cave.music), and the short one of the tests of the library. They are in the repository: ffmpeg only makes them again.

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


# The loops, in seconds: everything in them turns in this time (the filters go round the same noise twice, what moves
# makes a whole number of turns, what starts near the end goes on at the start), so that the end meets the start
LOOPS = {"stream": 3, "fire": 4, "wind": 4}


def band(noise, center, width):
    """The noise around a frequency, that may move: center is given the sample. The second lap of the filter, whose
    state then comes from the end of the loop."""
    low = 0.0
    high = 0.0
    count = len(noise)
    values = [0.0] * count
    for lap in range(2):
        for i in range(count):
            pulse = 2 * math.sin(math.pi * center(i) / RATE)
            low += pulse * high
            high += pulse * (noise[i] - low - width * high)
            if lap == 1:
                values[i] = high
    return values


def turning(count, turns, start):
    """From 0 to 1 and back, this whole number of times in the loop."""
    return lambda i: 0.5 + 0.5 * math.sin(2 * math.pi * (turns * i / count + start))


def add_around(values, first, added):
    for i, value in enumerate(added):
        values[(first + i) % len(values)] += value


def loop_samples(name):
    generator = random.Random(name)
    count = LOOPS[name] * RATE
    noise = [generator.uniform(-1, 1) for _ in range(count)]
    if name == "stream":
        slow, fast = turning(count, 2, 0.1), turning(count, 5, 0.6)
        body = band(noise, lambda i: 480 + 140 * slow(i), 0.9)
        shine = band(noise, lambda i: 1700 + 500 * fast(i), 0.7)
        values = [0.6 * low + (0.25 + 0.15 * fast(i)) * high for i, (low, high) in enumerate(zip(body, shine))]
        # The bubbles: short tones that rise
        for _ in range(60):
            length = round(generator.uniform(0.02, 0.06) * RATE)
            pitch = generator.uniform(500, 1300)
            volume = generator.uniform(0.05, 0.22)
            add_around(values, generator.randrange(count),
                       [volume * math.sin(math.pi * i / length) ** 2
                        * math.sin(2 * math.pi * pitch * (1 + 0.4 * i / length) * i / RATE) for i in range(length)])
    elif name == "fire":
        slow, fast = turning(count, 3, 0.2), turning(count, 7, 0.7)
        body = band(noise, lambda i: 170 + 60 * slow(i), 0.8)
        values = [(0.55 + 0.25 * slow(i) + 0.2 * fast(i)) * value for i, value in enumerate(body)]
        # The crackles: a burst of noise each
        for _ in range(45):
            length = round(generator.uniform(0.004, 0.02) * RATE)
            volume = generator.uniform(0.15, 1) ** 2 * 0.6
            add_around(values, generator.randrange(count),
                       [volume * generator.uniform(-1, 1) * (1 - i / length) ** 3 for i in range(length)])
    else:
        slow, fast = turning(count, 1, 0.75), turning(count, 3, 0.3)
        gust = [0.35 + 0.45 * slow(i) + 0.2 * fast(i) for i in range(count)]
        whistle = band(noise, lambda i: 280 + 420 * gust[i], 0.12)
        breath = band(noise, lambda i: 220, 1.1)
        values = [gust[i] * (0.35 * whistle[i] + 0.6 * breath[i]) for i in range(count)]
    middle = sum(values) / count
    values = [value - middle for value in values]
    loudest_value = max(map(abs, values))
    return [value * PEAK / loudest_value for value in values]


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


# The music, at 120 beats per minute: a beat is a whole number of samples. In bars of 4 beats
MUSIC_RATE = 44100
BEAT = MUSIC_RATE // 2
BAR = 4
INTRO_BARS = 3
LOOP_BARS = 12
END_BARS = 2
# The notes (MIDI numbers) of each chord, the bass first
AM, F, C, G = (45, 57, 60, 64), (41, 57, 60, 65), (48, 55, 60, 64), (43, 55, 59, 62)
MELODIES = [
    [(0, 76, 1.5), (1.5, 74, 0.5), (2, 72, 2), (4, 72, 1.5), (5.5, 74, 0.5), (6, 69, 2),
     (8, 67, 1), (9, 72, 1), (10, 76, 2), (12, 74, 2), (14, 71, 1.5)],
    [(0, 76, 0.5), (0.5, 77, 0.5), (1, 79, 1), (2, 76, 2), (4, 81, 1.5), (5.5, 79, 0.5), (6, 77, 2),
     (8, 79, 1), (9, 76, 1), (10, 72, 2), (12, 74, 2), (14, 71, 1.5)],
]


def music_notes():
    """The notes, each {start and length in beats, instrument, MIDI number, volume, side from 0 (left) to 1}."""
    notes = []

    def pad(bar, chord):
        for i, midi in enumerate(chord[1:]):
            notes.append((bar * BAR, BAR, "pad", midi, 0.10, 0.2 + 0.3 * i))

    def bass(bar, chord):
        for beat, midi in ((0, chord[0]), (1.5, chord[0]), (2, chord[0] + 7), (3, chord[0])):
            notes.append((bar * BAR + beat, 0.9, "bass", midi, 0.30, 0.5))

    def arpeggio(bar, chord):
        for i in range(8):
            midi = chord[1 + (0, 1, 2, 1)[i % 4]] + 12
            notes.append((bar * BAR + i / 2, 0.5, "pluck", midi, 0.13, 0.25 if i % 2 == 0 else 0.75))

    pad(0, AM)
    pad(1, F)
    bass(1, F)
    # The last bar of the introduction is the last one of the loop: what is still heard of its notes when the loop
    # starts is also what is heard when it starts again
    chords = [G] + [AM, F, C, G] * (LOOP_BARS // 4)
    for i, chord in enumerate(chords):
        for part in (pad, bass, arpeggio):
            part(INTRO_BARS - 1 + i, chord)
    for turn in range(1, LOOP_BARS // 4):
        for beat, midi, length in MELODIES[turn - 1]:
            notes.append(((INTRO_BARS + 4 * turn) * BAR + beat, length, "lead", midi, 0.17, 0.5))
    for beat, midi, length in MELODIES[-1]:
        if beat >= 3 * BAR:
            notes.append(((INTRO_BARS - 4) * BAR + beat, length, "lead", midi, 0.17, 0.5))

    end = INTRO_BARS + LOOP_BARS
    for i, midi in enumerate((AM[0], *AM[1:], 69)):
        notes.append((end * BAR, 1.5 * BAR, "pad", midi, 0.14, 0.1 + 0.2 * i))
    return notes


# The layers of cave.music, played together: the notes of one instrument each, without the melody
CAVE_LAYERS = {"cavepad": "pad", "cavebass": "bass", "cavearpeggio": "pluck"}

# After the length of the note, in seconds: less than a bar
RELEASE = {"pad": 0.4, "bass": 0.08, "pluck": 0.35, "lead": 0.25}
# The volume of each harmonic
HARMONICS = {"pad": (1, 0.3, 0.12), "bass": (1, 0.5, 0.2, 0.1), "pluck": (1, 0.0, 0.35, 0.0, 0.12),
             "lead": (1, 0.45, 0.25, 0.1)}


def note_samples(length, instrument, midi):
    held = length * BEAT / MUSIC_RATE
    release = RELEASE[instrument]
    pulse = 2 * math.pi * 440 * 2 ** ((midi - 69) / 12) / MUSIC_RATE
    attack = 0.25 if instrument == "pad" else 0.006
    decay = {"pad": 0, "bass": 3, "pluck": 7, "lead": 1.5}[instrument]
    harmonics = [(k + 1, volume) for k, volume in enumerate(HARMONICS[instrument]) if volume]
    values = []
    for i in range(round((held + release) * MUSIC_RATE)):
        time = i / MUSIC_RATE
        level = min(1, time / attack) * math.exp(-decay * time)
        if time > held:
            level *= 1 - (time - held) / release
        values.append(level * sum(volume * math.sin(k * pulse * i) for k, volume in harmonics))
    return values


def rendered(notes):
    """The samples of these notes in the length of the music, left then right, without any limit."""
    frames = (INTRO_BARS + LOOP_BARS + END_BARS) * BAR * BEAT
    left = [0.0] * frames
    right = [0.0] * frames
    made = {}
    for start, length, instrument, midi, volume, side in notes:
        key = (length, instrument, midi)
        if key not in made:
            made[key] = note_samples(*key)
        first = round(start * BEAT)
        # As loud in the middle as on a side
        to_left = volume * math.cos(side * math.pi / 2)
        to_right = volume * math.sin(side * math.pi / 2)
        for i, value in enumerate(made[key][:frames - first], first):
            left[i] += to_left * value
            right[i] += to_right * value
    return left, right


def loudest(sides):
    return max(max(map(abs, side)) for side in sides)


def interleaved(sides, factor):
    return [value * factor for pair in zip(*sides) for value in pair]


def music():
    sides = rendered(music_notes())
    return interleaved(sides, PEAK / loudest(sides))


def cave_layers():
    """The samples of each layer by name: one factor for all, so that the layers together are not louder than PEAK."""
    layers = {name: rendered([note for note in music_notes() if note[2] == instrument])
              for name, instrument in CAVE_LAYERS.items()}
    together = [[sum(values) for values in zip(*(sides[side] for sides in layers.values()))] for side in (0, 1)]
    factor = PEAK / loudest(together)
    return {name: interleaved(sides, factor) for name, sides in layers.items()}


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

    for sound in LOOPS:
        out = os.path.normpath(os.path.join(OUT, sound + ".wav"))
        write_wav(out, loop_samples(sound))
        print(out)

    if not options.ffmpeg:
        print("ffmpeg not found: the OGG files are not made again (install it, or give it with --ffmpeg)",
              file=sys.stderr)
        return 1
    # The same points for the layers: they are read as one
    loop = (INTRO_BARS * BAR * BEAT, LOOP_BARS * BAR * BEAT)
    for name, values in {"loopmusic": music(), **cave_layers()}.items():
        out = os.path.normpath(os.path.join(OUT, name + ".ogg"))
        write_ogg(options.ffmpeg, out, values, MUSIC_RATE, 2, loop)
        print(out)
    out = os.path.normpath(os.path.join(TEST_OUT, "looped.ogg"))
    write_ogg(options.ffmpeg, out, loop_test(), TEST_RATE, 2, TEST_LOOP)
    print(out)
    return 0


if __name__ == "__main__":
    sys.exit(main())

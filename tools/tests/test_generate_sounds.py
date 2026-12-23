"""python -m unittest discover -s tools/tests: the loops of the generated sounds."""
import os
import sys
import unittest
import unittest.mock

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import generate_sounds as sounds


class MusicTest(unittest.TestCase):
    def still_heard(self, bar):
        """The notes started before this bar and heard after its start, from it."""
        beat = bar * sounds.BAR
        heard = []
        for start, length, instrument, *rest in sounds.music_notes():
            end = start + length + sounds.RELEASE[instrument] * sounds.MUSIC_RATE / sounds.BEAT
            if start < beat < end:
                heard.append((start - beat, length, instrument, *rest))
        return sorted(heard)

    def test_the_loop_starts_with_the_same_ends_of_notes_each_time(self):
        first = self.still_heard(sounds.INTRO_BARS)
        self.assertTrue(first)
        self.assertEqual(first, self.still_heard(sounds.INTRO_BARS + sounds.LOOP_BARS))

    def test_every_note_starts_in_the_music(self):
        beats = (sounds.INTRO_BARS + sounds.LOOP_BARS + sounds.END_BARS) * sounds.BAR
        for note in sounds.music_notes():
            self.assertTrue(0 <= note[0] < beats, note)

    def test_the_layers_have_the_length_of_the_music_and_one_factor(self):
        # A bar of each instrument is enough: the notes of the whole music take a long time to render
        pad = (0, 1, "pad", 60, 0.1, 0.5)
        bass = (0, 1, "bass", 45, 0.3, 0.5)
        pluck = (1, 0.5, "pluck", 72, 0.1, 0.5)
        lead = (0, 1, "lead", 72, 5, 0.5)
        with unittest.mock.patch.multiple(sounds, music_notes=lambda: [pad, bass, pluck, lead], INTRO_BARS=0,
                                          LOOP_BARS=1, END_BARS=0):
            layers = sounds.cave_layers()
            alone = {note[2]: sounds.rendered([note])[0] for note in (pad, bass, pluck)}
        self.assertEqual(["cavepad", "cavebass", "cavearpeggio"], list(layers))
        self.assertEqual({2 * sounds.BAR * sounds.BEAT}, {len(values) for values in layers.values()})
        self.assertAlmostEqual(sounds.PEAK, max(abs(sum(values)) for values in zip(*layers.values())))
        factors = [max(map(abs, layers[name])) / max(map(abs, alone[instrument]))
                   for name, instrument in sounds.CAVE_LAYERS.items()]
        self.assertAlmostEqual(factors[0], factors[1])
        self.assertAlmostEqual(factors[0], factors[2])

    def test_the_tags_are_given_to_ffmpeg(self):
        command = sounds.ogg_command("ffmpeg", "in.wav", "out.ogg", 100, 200)
        self.assertIn("LOOPSTART=100", command)
        self.assertIn("LOOPLENGTH=200", command)
        self.assertEqual("out.ogg", command[-1])


if __name__ == "__main__":
    unittest.main()

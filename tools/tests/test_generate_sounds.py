"""python -m unittest discover -s tools/tests: the loops of the generated sounds."""
import os
import sys
import unittest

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

    def test_the_tags_are_given_to_ffmpeg(self):
        command = sounds.ogg_command("ffmpeg", "in.wav", "out.ogg", 100, 200)
        self.assertIn("LOOPSTART=100", command)
        self.assertIn("LOOPLENGTH=200", command)
        self.assertEqual("out.ogg", command[-1])


if __name__ == "__main__":
    unittest.main()

"""python -m unittest discover -s tools/tests: the sounds of Throw2D."""
import os
import struct
import sys
import unittest
import wave

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import make_throw_sounds as sounds


class ThrowSoundsTest(unittest.TestCase):
    def test_the_wind_loops_without_click(self):
        values = sounds.wind()
        self.assertEqual(sounds.WIND_SECONDS * sounds.RATE, len(values))
        steps = sorted(abs(b - a) for a, b in zip(values, values[1:]))
        self.assertLess(abs(values[0] - values[-1]), steps[int(0.99 * len(steps))])

    def test_the_files_of_the_demo_are_those_of_the_tool(self):
        made = {name: sounds.impact(name) for name in sounds.IMPACTS}
        made["throwwind"] = sounds.wind()
        for name, values in made.items():
            with wave.open(os.path.join(sounds.OUT, name + ".wav"), "rb") as file:
                self.assertEqual((1, 2, sounds.RATE), file.getparams()[:3], name)
                stored = struct.unpack("<%dh" % len(values), file.readframes(file.getnframes()))
            # A unit of rounding: the sine of another computer may differ in its last bits
            self.assertTrue(all(abs(a - b * 32767) <= 1.01 for a, b in zip(stored, values)), name)


if __name__ == "__main__":
    unittest.main()

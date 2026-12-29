"""python -m unittest discover -s tools/tests: the sounds and the image of Greenhouse2D."""
import os
import struct
import sys
import unittest
import wave
import zlib

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import generate_greenhouse_images as images
import make_greenhouse_sounds as sounds


class GreenhouseFilesTest(unittest.TestCase):
    def test_the_sounds_of_the_demo_are_those_of_the_tool(self):
        for name in sounds.SOUNDS:
            values = sounds.sound(name)
            with wave.open(os.path.join(sounds.OUT, name + ".wav"), "rb") as file:
                self.assertEqual((1, 2, sounds.RATE), file.getparams()[:3], name)
                stored = struct.unpack("<%dh" % len(values), file.readframes(file.getnframes()))
            # A unit of rounding: the sine of another computer may differ in its last bits
            self.assertTrue(all(abs(a - b * 32767) <= 1.01 for a, b in zip(stored, values)), name)
            self.assertLess(abs(values[-1]), 0.02, name + " ends without click")

    def test_the_image_of_the_demo_is_the_one_of_the_tool(self):
        rows = images.image()
        # The leaves and the ripe plant of each seed; the earth, the sprout, withered, not known and the frame
        columns = 2 * len(images.RIPE) + 5
        self.assertEqual((2 * images.TILE, columns * images.TILE), (len(rows), len(rows[0])))
        with open(images.FILE, "rb") as file:
            content = file.read()
        start = content.index(b"IDAT")
        length = struct.unpack(">I", content[start - 4:start])[0]
        stored = zlib.decompress(content[start + 4:start + 4 + length])
        self.assertEqual(stored, b"".join(b"\x00" + bytes(value for pixel in row for value in pixel) for row in rows))


if __name__ == "__main__":
    unittest.main()

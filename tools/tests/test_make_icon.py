"""Tests of tools/make_icon.py: python -m unittest discover -s tools/tests"""
import contextlib
import io
import os
import struct
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import make_icon  # noqa: E402 (after the path of tools/)
from cut_sheet import Image, decode_png, read_png, write_png  # noqa: E402


class MakeIconTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.folder = folder.name
        self.source = os.path.join(self.folder, "source.png")
        self.output = os.path.join(self.folder, "main", "package")

    def write(self, width, height):
        """An image whose every pixel has its own color."""
        image = Image(width, height, [(i << 8 | 0xFF) for i in range(width * height)])
        write_png(image, self.source)
        return image

    def test_each_pixel_is_repeated(self):
        small = self.write(32, 32)
        make_icon.make(self.source, self.output)

        large = read_png(os.path.join(self.output, "icon.png"))
        self.assertEqual((256, 256), (large.width, large.height))
        for x, y in ((0, 0), (7, 7), (8, 0), (0, 8), (255, 255), (100, 37)):
            self.assertEqual(small.get(x // 8, y // 8), large.get(x, y))

    def test_the_ico_holds_the_png(self):
        self.write(256, 256)
        png_path, ico_path = make_icon.make(self.source, self.output)
        with open(png_path, "rb") as file:
            png = file.read()
        with open(ico_path, "rb") as file:
            ico = file.read()

        self.assertEqual((0, 1, 1), struct.unpack("<HHH", ico[:6]))
        width, height, _, _, planes, bits, size, offset = struct.unpack("<BBBBHHII", ico[6:22])
        # 0: 256
        self.assertEqual((0, 0, 1, 32), (width, height, planes, bits))
        self.assertEqual(png, ico[offset:offset + size])
        self.assertEqual(len(ico), offset + size)
        self.assertEqual(256, decode_png(ico[offset:]).width)

    def refused(self, width, height):
        self.write(width, height)
        errors = io.StringIO()
        with contextlib.redirect_stderr(errors):
            self.assertEqual(2, make_icon.main([self.source, self.output]))
        self.assertFalse(os.path.exists(self.output))
        return errors.getvalue()

    def test_an_image_that_is_not_square_is_refused(self):
        self.assertIn("not square", self.refused(32, 16))

    def test_a_side_that_does_not_divide_256_is_refused(self):
        self.assertIn("48", self.refused(48, 48))
        self.assertIn("512", self.refused(512, 512))

    def test_a_file_that_is_not_an_image_is_refused(self):
        with open(self.source, "w", encoding="utf-8") as file:
            file.write("text")
        with contextlib.redirect_stderr(io.StringIO()):
            self.assertEqual(2, make_icon.main([self.source, self.output]))
        self.assertFalse(os.path.exists(self.output))


if __name__ == "__main__":
    unittest.main()

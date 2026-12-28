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
        make_icon.make([self.source], self.output)

        large = read_png(os.path.join(self.output, "icon.png"))
        self.assertEqual((256, 256), (large.width, large.height))
        for x, y in ((0, 0), (7, 7), (8, 0), (0, 8), (255, 255), (100, 37)):
            self.assertEqual(small.get(x // 8, y // 8), large.get(x, y))

    def ico_images(self):
        """The images of icon.ico, by the side its header gives."""
        with open(os.path.join(self.output, "icon.ico"), "rb") as file:
            ico = file.read()
        reserved, kind, count = struct.unpack("<HHH", ico[:6])
        self.assertEqual((0, 1), (reserved, kind))
        images, end = {}, 6 + 16 * count
        for i in range(count):
            width, height, _, _, planes, bits, size, offset = struct.unpack("<BBBBHHII", ico[6 + 16 * i:22 + 16 * i])
            self.assertEqual((width, 1, 32, end), (height, planes, bits, offset))
            images[width or 256] = decode_png(ico[offset:offset + size])
            end = offset + size
        self.assertEqual(len(ico), end)
        return images

    def test_the_ico_holds_each_size_the_image_gives(self):
        small = self.write(32, 32)
        make_icon.make([self.source], self.output)
        images = self.ico_images()
        self.assertEqual([32, 64, 128, 256], list(images))
        for size, image in images.items():
            self.assertEqual((size, size), (image.width, image.height))
            self.assertEqual(small.get(31, 5), image.get(size - 1, 5 * size // 32))

    def test_each_size_comes_from_the_largest_image_that_gives_it(self):
        self.write(32, 32)
        second = os.path.join(self.folder, "small.png")
        write_png(Image(16, 16, [0xFF0000FF] * 256), second)
        make_icon.make([second, self.source], self.output)
        images = self.ico_images()
        self.assertEqual([16, 32, 48, 64, 128, 256], list(images))
        red = {size for size, image in images.items() if image.get(0, 0) == 0xFF0000FF}
        self.assertEqual({16, 48}, red)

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

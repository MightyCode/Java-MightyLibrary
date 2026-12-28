"""Tests of tools/make_logo.py: python -m unittest discover -s tools/tests"""
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import make_logo  # noqa: E402 (after the path of tools/)
from cut_sheet import decode_png  # noqa: E402


class MakeLogoTest(unittest.TestCase):
    def test_the_files_of_the_repository_are_those_of_the_drawing(self):
        for path, content in make_logo.files().items():
            with open(os.path.join(make_logo.ROOT, *path.split("/")), "rb") as file:
                actual = file.read()
            if path.endswith(".png"):
                # The compression depends on the version of zlib, not the pixels
                expected, actual = decode_png(content), decode_png(actual)
                self.assertEqual((expected.width, expected.height), (actual.width, actual.height), path)
                self.assertEqual(expected.pixels, actual.pixels, path)
            elif path.endswith(".svg"):
                self.assertEqual(content, actual.replace(b"\r\n", b"\n"), path)

    def test_the_symbol_is_centered_in_each_icon(self):
        for size, side in make_logo.ICONS.items():
            pixels = make_logo.icon(size).pixels
            columns, rows = [x for x, _ in pixels], [y for _, y in pixels]
            self.assertEqual(min(columns), min(rows), size)
            self.assertEqual(side * 5, max(columns) - min(columns) + 1, size)
            self.assertLessEqual(abs(size - 1 - max(columns) - min(columns)), 1, size)


if __name__ == "__main__":
    unittest.main()

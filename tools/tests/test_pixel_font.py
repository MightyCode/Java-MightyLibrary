"""Tests of mightylib/fonts/generate_pixel.py: python -m unittest discover -s tools/tests"""

import contextlib
import io
import re
import sys
import tempfile
import unittest
import zlib
from pathlib import Path
from unittest import mock

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "mightylib/fonts"))

import generate_pixel  # noqa: E402 (after the path of mightylib/fonts)


# The rows of a PNG: its compressed bytes depend on the version of zlib
def rows(path):
    data = path.read_bytes()
    start = data.index(b"IDAT")
    return zlib.decompress(data[start + 4:start + 4 + int.from_bytes(data[start - 4:start], "big")])


class PixelFontTest(unittest.TestCase):
    def read(self, sheet):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder, "sheet.glyphs")
            path.write_text(sheet, encoding="utf-8")
            with mock.patch.object(generate_pixel, "SHEET", path):
                return generate_pixel.read_sheet()

    # The sheet changed without the atlases, or the atlases by hand
    def test_the_atlases_are_the_ones_of_the_sheet(self):
        with tempfile.TemporaryDirectory() as folder, contextlib.redirect_stdout(io.StringIO()):
            for name, bold, italic, glyphs in generate_pixel.styles():
                generate_pixel.write_font(Path(folder), name, glyphs, bold, italic)
                self.assertEqual(Path(folder, name + ".fnt").read_text(encoding="utf-8"),
                                 (generate_pixel.OUT / (name + ".fnt")).read_text(encoding="utf-8"), name)
                self.assertTrue(rows(Path(folder, name + "_0.png")) == rows(generate_pixel.OUT / (name + "_0.png")),
                                name + ": atlas")

    # Text draws a character from its pen, without offset: the ink starts at the pen or after it, in the line
    def test_the_ink_stays_in_the_cells(self):
        for name, _, _, glyphs in generate_pixel.styles():
            for code, (advance, ink) in glyphs.items():
                self.assertGreater(advance, 0, f"{name} U+{code:04X}")
                self.assertTrue(all(x >= 0 and 0 <= y < generate_pixel.HEIGHT for x, y in ink), f"{name} U+{code:04X}")

    # Digits of one width: a counter does not move when its value changes
    def test_the_digits_have_one_width(self):
        for name, _, _, glyphs in generate_pixel.styles():
            self.assertEqual(1, len({glyphs[ord(digit)][0] for digit in "0123456789"}), name)

    def test_a_mark_is_placed_over_a_small_letter_and_a_capital(self):
        glyphs = self.read("U+0078 x 10\n###\n\nU+0058 X 7\n###\n\nU+0301 9\n#\n\n"
                           "U+00E1 á = U+0078 U+0301\nU+00C1 Á = U+0058 U+0301\n")
        self.assertEqual({(0, 10), (1, 10), (2, 10), (1, 9)}, glyphs[0xE1][1])
        self.assertEqual({(0, 7), (1, 7), (2, 7), (1, 6)}, glyphs[0xC1][1])
        self.assertNotIn(0x301, glyphs)

    def test_a_mistake_names_its_line(self):
        for sheet, reason in {"U+0061 b 10\n#\n": "U+0061 is a, not b", "U+0061 a 10\n##\n#\n": "same length",
                              "U+0061 a 21\n#\n#\n": "leaves the rows", "U+00E1 á = U+0061\n": "not drawn above",
                              "U+0061 a 10\n#\n\nU+0061 a 10\n#\n": "given twice", "a 10\n": "not an entry"}.items():
            with self.subTest(sheet), self.assertRaisesRegex(SystemExit, r"sheet.glyphs:\d+: .*" + re.escape(reason)):
                self.read(sheet)


if __name__ == "__main__":
    unittest.main()

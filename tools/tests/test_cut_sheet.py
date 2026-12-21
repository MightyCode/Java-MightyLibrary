"""Tests of tools/cut_sheet.py: python -m unittest discover -s tools/tests

The main test is a round trip: a clean sheet of known frames is made messy the way real sheets are (scaled by a whole
number, uneven gaps, frames moved in their row, a key color or a transparent background), then cut: the frames must
come back pixel for pixel. The reference of the engine (mightylib/src/test/resources/cutsheet, read by
AnimationSetDataTest) is written again by: python tools/tests/test_cut_sheet.py --fixture
"""

import io
import json
import os
import random
import struct
import sys
import tempfile
import unittest
import zlib

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import cut_sheet  # noqa: E402 (after the path of tools/)
from cut_sheet import CutError, Image  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
FIXTURE = os.path.join(ROOT, "mightylib", "src", "test", "resources", "cutsheet")
FIXTURE_ANIM = os.path.join(FIXTURE, "animations", "cutSheet.anim")
FIXTURE_PNG = os.path.join(FIXTURE, "textures", "cutSheet.png")
FIXTURE_SEED = 7
FIXTURE_ROWS = "idle:4,walk:8,attack:12:1"

PALETTE = [0x3C5AC8FF, 0xF0C8A0FF, 0x5A3C28FF, 0xAAAAB9FF, 0x282832FF, 0xDCE1EBFF]
KEY = 0xFF00FF


def skyline(rng, width, height):
    """A frame of art pixels whose box is full: every column filled from the bottom (no empty column nor row inside),
    one of them to the top, colors drawn from the palette."""
    heights = [rng.randint(1, height) for _ in range(width)]
    heights[rng.randrange(width)] = height
    art = Image(width, height)
    for x, h in enumerate(heights):
        for y in range(height - h, height):
            art.pixels[y * width + x] = rng.choice(PALETTE)
    return art


def messy(rng, frames_per_row, scale, keyed, arts=None):
    """A sheet of these frames (made with skyline() when not given) scaled by a whole number, with uneven gaps between
    frames and rows and each frame at its own height in its row. Returns the sheet and the frames by row."""
    if arts is None:
        arts = [[skyline(rng, rng.randint(3, 9), rng.randint(3, 11)) for _ in range(count)]
                for count in frames_per_row]
    places = []
    y = rng.randint(1, 5)
    right = 0
    for row in arts:
        x = rng.randint(1, 7)
        band = 0
        for art in row:
            down = rng.randint(0, 6)
            places.append((art, x, y + down))
            band = max(band, down + art.height * scale)
            x += art.width * scale + rng.randint(1, 6 * scale)
        right = max(right, x)
        y += band + rng.randint(1, 5 * scale)
    background = (KEY << 8 | 0xFF) if keyed else 0
    sheet = Image(right + rng.randint(0, 5), y + rng.randint(0, 5))
    sheet.pixels = [background] * (sheet.width * sheet.height)
    for art, left, top in places:
        for ay in range(art.height):
            for ax in range(art.width):
                pixel = art.get(ax, ay)
                if not pixel:
                    continue
                for sy in range(scale):
                    start = (top + ay * scale + sy) * sheet.width + left + ax * scale
                    sheet.pixels[start:start + scale] = [pixel] * scale
    return sheet, arts


def cell_content(result, frame):
    """The art of a frame as found in the sheet of cells: its cell trimmed to its opaque pixels."""
    width, height = result.cell
    sheet = result.sheet
    mask = bytearray(1 if p else 0 for p in sheet.pixels)
    x0, y0 = frame.column * width, frame.row * height
    box = cut_sheet.box_of(mask, sheet.width, x0, y0, x0 + width, y0 + height)
    return Image(box[2] - box[0], box[3] - box[1],
                 [sheet.get(x, y) for y in range(box[1], box[3]) for x in range(box[0], box[2])])


def fixture():
    """The sheet of the reference: 3 rows (4, 6 and 5 frames) at a scale of 3 on a key color."""
    rng = random.Random(FIXTURE_SEED)
    source, _ = messy(rng, [4, 6, 5], 3, True)
    result = cut_sheet.cut(source)
    clips = cut_sheet.parse_clips(FIXTURE_ROWS, 10)
    return result, cut_sheet.animation_set(result, "../textures/cutSheet.png", clips)


def png(width, height, color_type, depth, lines, filters, palette=None, transparency=None):
    """A PNG of raw lines (bytes without filter) written with the filter of each line."""
    channels = cut_sheet.CHANNELS[color_type]
    bpp = max(1, channels * depth // 8)
    raw = bytearray()
    previous = bytes(len(lines[0]))
    for line, kind in zip(lines, filters):
        raw.append(kind)
        for i, value in enumerate(line):
            a = line[i - bpp] if i >= bpp else 0
            b = previous[i]
            c = previous[i - bpp] if i >= bpp else 0
            if kind == 0:
                predicted = 0
            elif kind == 1:
                predicted = a
            elif kind == 2:
                predicted = b
            elif kind == 3:
                predicted = (a + b) >> 1
            else:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                predicted = a if pa <= pb and pa <= pc else b if pb <= pc else c
            raw.append((value - predicted) & 255)
        previous = line

    def chunk(kind, content):
        return struct.pack('>I', len(content)) + kind + content \
            + struct.pack('>I', zlib.crc32(kind + content) & 0xffffffff)

    data = cut_sheet.PNG_SIGNATURE + chunk(b'IHDR', struct.pack('>IIBBBBB', width, height, depth, color_type, 0, 0, 0))
    if palette is not None:
        data += chunk(b'PLTE', bytes(v for color in palette for v in color))
    if transparency is not None:
        data += chunk(b'tRNS', transparency)
    return data + chunk(b'IDAT', zlib.compress(bytes(raw))) + chunk(b'IEND', b'')


def run_main(args):
    """cut_sheet.main on these arguments: its code, what it printed and its errors."""
    out, err = io.StringIO(), io.StringIO()
    stdout, stderr, sys.stdout, sys.stderr = sys.stdout, sys.stderr, out, err
    try:
        code = cut_sheet.main(args)
    finally:
        sys.stdout, sys.stderr = stdout, stderr
    return code, out.getvalue(), err.getvalue()


class PngTest(unittest.TestCase):
    def test_written_pixels_are_read_back(self):
        rng = random.Random(1)
        image = Image(7, 5, [rng.getrandbits(32) for _ in range(35)])
        self.assertEqual(image.pixels, cut_sheet.decode_png(cut_sheet.encode_png(image)).pixels)

    def test_palette_of_2_bits_with_its_transparency_and_every_filter(self):
        palette = [(255, 0, 0), (0, 255, 0), (0, 0, 255), (9, 9, 9)]
        # 5 pixels of 2 bits per line: indices 0 1 2 3 0, then 3 2 1 0 3...
        lines = [bytes([0b00011011, 0b00000000]), bytes([0b11100100, 0b11000000]), bytes([0b01010101, 0b01000000]),
                 bytes([0b10101010, 0b10000000]), bytes([0b11111111, 0b11000000])]
        data = png(5, 5, 3, 2, lines, [0, 1, 2, 3, 4], palette, bytes([255, 128, 0]))
        image = cut_sheet.decode_png(data)
        self.assertEqual([0xFF0000FF, 0x00FF0080, 0x0000FF00, 0x090909FF, 0xFF0000FF], image.pixels[:5])
        self.assertEqual([0x090909FF, 0x0000FF00, 0x00FF0080, 0xFF0000FF, 0x090909FF], image.pixels[5:10])
        self.assertEqual([0x090909FF] * 5, image.pixels[20:25])

    def test_gray_of_16_bits_with_its_transparent_value(self):
        lines = [struct.pack('>HHH', 0, 0x8000, 0xFFFF), struct.pack('>HHH', 0x1234, 0x1234, 0)]
        image = cut_sheet.decode_png(png(3, 2, 0, 16, lines, [4, 2], transparency=struct.pack('>H', 0x1234)))
        self.assertEqual([0x000000FF, 0x808080FF, 0xFFFFFFFF, 0x12121200, 0x12121200, 0x000000FF], image.pixels)

    def test_rgb_with_its_transparent_color_and_gray_with_alpha(self):
        lines = [bytes([1, 2, 3, 4, 5, 6])]
        image = cut_sheet.decode_png(png(2, 1, 2, 8, lines, [1], transparency=struct.pack('>HHH', 4, 5, 6)))
        self.assertEqual([0x010203FF, 0x04050600], image.pixels)
        image = cut_sheet.decode_png(png(2, 1, 4, 8, [bytes([10, 255, 20, 0])], [3]))
        self.assertEqual([0x0A0A0AFF, 0x14141400], image.pixels)

    def test_what_is_not_read(self):
        with self.assertRaises(CutError):
            cut_sheet.decode_png(b'GIF89a')
        interlaced = bytearray(png(1, 1, 6, 8, [bytes(4)], [0]))
        interlaced[28] = 1  # interlace method of IHDR
        with self.assertRaises(CutError):
            cut_sheet.decode_png(bytes(interlaced))

    def test_a_damaged_png_is_an_error_with_a_message(self):
        good = png(2, 2, 6, 8, [bytes(8), bytes(8)], [0, 0])
        short_header = cut_sheet.PNG_SIGNATURE + struct.pack('>I', 4) + b'IHDR' + bytes(8)
        no_pixel = png(0, 1, 6, 8, [bytes(4)], [0])
        short_lines = png(2, 3, 6, 8, [bytes(8), bytes(8)], [0, 0])  # 2 lines for a height of 3
        short_transparency = png(1, 1, 2, 8, [bytes(3)], [0], transparency=bytes(2))
        for name, data in (("header", short_header), ("size 0", no_pixel), ("lines", short_lines),
                           ("tRNS", short_transparency), ("cut", good[:-30])):
            with self.assertRaises(CutError, msg=name):
                cut_sheet.decode_png(data)


class PartsTest(unittest.TestCase):
    def test_every_empty_band_cuts(self):
        self.assertEqual([(1, 3), (5, 6), (7, 9)], cut_sheet.parts([0, 1, 1, 0, 0, 1, 0, 1, 1, 0]))
        self.assertEqual([], cut_sheet.parts([0, 0]))

    def test_a_forced_count_keeps_the_widest_bands(self):
        counts = [0, 1, 1, 0, 0, 1, 0, 1, 1, 0]
        self.assertEqual([(1, 3), (5, 9)], cut_sheet.parts(counts, 2))
        self.assertEqual([(1, 9)], cut_sheet.parts(counts, 1))
        # On equal width, the first band
        self.assertEqual([(0, 1), (2, 5)], cut_sheet.parts([1, 0, 1, 0, 1], 2))
        with self.assertRaises(CutError):
            cut_sheet.parts(counts, 4)


class ScaleTest(unittest.TestCase):
    def test_the_largest_scale_of_most_runs(self):
        self.assertEqual(4, cut_sheet.find_scale([4, 8, 12, 4, 16, 4], 16)[0])
        self.assertEqual(3, cut_sheet.find_scale([3, 6, 9, 3, 3, 3, 3, 3, 3, 3, 1], 9)[0], "one odd run of eleven")
        self.assertEqual(1, cut_sheet.find_scale([2, 3, 5, 7], 7)[0])
        self.assertEqual(2, cut_sheet.find_scale([4, 8, 4], 2)[0], "no more than the smallest frame")


class BlockTest(unittest.TestCase):
    def test_a_block_is_opaque_from_half_of_it(self):
        self.assertEqual(0, cut_sheet.block_color([0x102030FF], 3))
        self.assertEqual(0x102030FF, cut_sheet.block_color([0x102030FF, 0x102030FF], 4))

    def test_the_color_of_the_largest_group_of_close_colors(self):
        # Three close reds against two equal blues: the red met the most often among the reds, never a mix
        reds = [0xF01010FF, 0xF11111FF, 0xF11111FF]
        self.assertEqual(0xF11111FF, cut_sheet.block_color(reds + [0x0000F0FF, 0x0000F0FF], 5))
        self.assertEqual(0x0000F0FF, cut_sheet.block_color([0x0000F0FF, 0x0000F0FF, 0xF01010FF], 3))


class CutTest(unittest.TestCase):
    def assert_round_trip(self, seed, scale, keyed):
        rng = random.Random(seed)
        counts = [rng.randint(1, 6) for _ in range(rng.randint(1, 4))]
        source, arts = messy(rng, counts, scale, keyed)
        result = cut_sheet.cut(source)
        context = "seed %d, scale %d, %s" % (seed, scale, "key color" if keyed else "transparent")
        self.assertEqual(scale, result.scale, context)
        self.assertEqual((KEY if keyed else None), result.background, context)
        self.assertEqual(counts, [len(row) for row in result.rows], context)
        cell_width, cell_height = result.cell
        self.assertEqual((0, 0), (cell_width % 8, cell_height % 8), context)
        for row, row_arts in zip(result.rows, arts):
            for frame, art in zip(row, row_arts):
                where = "%s, frame %d,%d" % (context, frame.row, frame.column)
                self.assertEqual([], frame.warnings, where)
                self.assertEqual((art.width, art.height), (frame.art.width, frame.art.height), where)
                self.assertEqual(art.pixels, frame.art.pixels, where)
                self.assertEqual(art.pixels, cell_content(result, frame).pixels, where)
                # Feet on the bottom of the cell, the middle of the base on the middle of the cell
                self.assertEqual(cell_height, frame.offset[1] + art.height, where)
                self.assertLessEqual(abs(frame.offset[0] + frame.anchor - cell_width / 2), 0.5, where)

    def test_messy_sheets_come_back_pixel_for_pixel(self):
        for seed in range(40):
            self.assert_round_trip(seed, 1 + seed % 5, seed % 2 == 1)

    def test_a_piece_apart_cuts_its_frame_unless_the_counts_are_given(self):
        rng = random.Random(3)
        piece = skyline(rng, 6, 8)
        for y in range(piece.height):
            piece.pixels[y * piece.width + 4] = 0  # a column of vacuum: a sword apart from the hand
            piece.pixels[y * piece.width] = PALETTE[2]  # the box kept whole
        arts = [[skyline(rng, 6, 8), piece, skyline(rng, 6, 8)]]
        source, _ = messy(rng, None, 2, False, arts)

        cut = cut_sheet.cut(source)
        self.assertEqual(4, len(cut.rows[0]))
        self.assertTrue(any("narrower" in w for f in cut.rows[0] for w in f.warnings))

        forced = cut_sheet.cut(source, frames_per_row=[3])
        self.assertEqual(3, len(forced.rows[0]))
        self.assertEqual(piece.pixels, forced.rows[0][1].art.pixels)

    def test_a_frame_wider_than_its_cell_is_an_error(self):
        source, _ = messy(random.Random(4), [2], 2, False)
        with self.assertRaises(CutError):
            cut_sheet.cut(source, cell=(2, 2))

    def test_a_frame_moved_to_fit_is_reported(self):
        flag = Image(8, 6)
        for y in range(6):
            flag.pixels[y * 8] = PALETTE[0]  # the pole, the only base
        for x in range(8):
            flag.pixels[x] = flag.pixels[8 + x] = PALETTE[1]
        source, _ = messy(random.Random(5), None, 1, False, [[flag]])
        result = cut_sheet.cut(source, cell=(8, 8))
        frame = result.rows[0][0]
        self.assertEqual((0, 2), frame.offset)
        self.assertTrue(any("moved by -4" in w for w in frame.warnings), frame.warnings)
        # Placed by the middle of its box, it fits without moving
        boxed = cut_sheet.cut(source, cell=(8, 8), anchor='box').rows[0][0]
        self.assertEqual(((0, 2), 4.0, []), (boxed.offset, boxed.anchor, boxed.warnings))

    def test_a_scale_not_whole_by_the_height_of_the_tallest_frame(self):
        rng = random.Random(6)
        art = skyline(rng, 8, 10)
        scale = 2.5
        source = Image(30, 32)
        for y in range(25):
            for x in range(20):
                source.pixels[(y + 3) * 30 + x + 4] = art.get(int(x / scale), int(y / scale))
        result = cut_sheet.cut(source, height=10)
        frame = result.rows[0][0].art
        self.assertEqual((8, 10), (frame.width, frame.height))
        same = sum(1 for a, b in zip(art.pixels, frame.pixels) if a == b)
        self.assertGreaterEqual(same / len(art.pixels), 0.9)

    def test_a_given_scale_checks_the_frames_and_is_not_measured(self):
        source, _ = messy(random.Random(12), [3], 2, False)
        given = cut_sheet.cut(source, scale=2)
        self.assertIsNone(given.scale_share)
        self.assertEqual([], [w for f in given.frames() for w in f.warnings])
        wrong = cut_sheet.cut(source, scale=4, cell=(64, 64))
        self.assertTrue(all(any("does not follow the scale 4" in w for w in f.warnings) for f in wrong.frames()))
        self.assertIsNotNone(cut_sheet.cut(source).scale_share)

    def test_a_length_not_a_multiple_of_the_scale_keeps_its_last_pixels(self):
        source = Image(14, 12)
        for y in range(2, 10):
            for x in range(2, 12):
                source.pixels[y * 14 + x] = PALETTE[0]  # 10 x 8 source pixels
        art = cut_sheet.cut(source, scale=4).rows[0][0].art
        self.assertEqual((3, 2), (art.width, art.height), "the 2 last columns: half of a block")

    def test_check_finds_what_must_not_happen(self):
        source, _ = messy(random.Random(8), [2], 1, False)
        result = cut_sheet.cut(source)
        mask, _ = cut_sheet.opacity_of(source)
        self.assertEqual([], cut_sheet.check(source, mask, result))
        frame = result.rows[0][0]
        bottom = (frame.row + 1) * result.cell[1] - 1
        for x in range(result.cell[0]):
            result.sheet.pixels[bottom * result.sheet.width + x] = 0  # the feet
        result.sheet.pixels[0] = 0x123456FF
        problems = cut_sheet.check(source, mask, result)
        self.assertTrue(any("feet" in p for p in problems), problems)
        self.assertTrue(any("not in the source" in p for p in problems), problems)


class OutputTest(unittest.TestCase):
    def test_the_set_of_animations(self):
        source, arts = messy(random.Random(9), [2, 1], 2, False)
        result = cut_sheet.cut(source, cell=(16, 16))
        data = json.loads(cut_sheet.animation_set(result, "../textures/hero.png",
                                                  cut_sheet.parse_clips("walk:8,attack:20:1", 10)))
        self.assertEqual("../textures/hero.png", data["texture"])
        self.assertEqual([8, 16], data["origin"])
        self.assertEqual(["walk", "attack"], list(data["clips"]))
        self.assertNotIn("repeat", data["clips"]["walk"])
        self.assertEqual(1, data["clips"]["attack"]["repeat"])
        second = data["clips"]["walk"]["frames"][1]
        self.assertEqual([16, 0, 16, 16], second["rect"])
        self.assertEqual(0.125, second["duration"])
        frame = result.rows[0][1]
        self.assertEqual([frame.offset[0] - 8, -arts[0][1].height, arts[0][1].width, arts[0][1].height],
                         second["boxes"]["bounds"])
        self.assertEqual([0, 16, 16, 16], data["clips"]["attack"]["frames"][0]["rect"])

    def test_the_clips_of_the_rows(self):
        clips = cut_sheet.parse_clips("idle, walk:8 ,jump:12:1", 10)
        self.assertEqual([("idle", 10, None), ("walk", 8, None), ("jump", 12, 1)],
                         [(c.name, c.fps, c.repeat) for c in clips])
        for wrong in ("walk,walk", "walk:0", "walk:a", ":8", "walk:8:1:2", "walk:8:-1", "walk:nan", "walk:inf"):
            with self.assertRaises(CutError, msg=wrong):
                cut_sheet.parse_clips(wrong, 10)

    def test_main_writes_the_sheet_and_its_set(self):
        source, _ = messy(random.Random(10), [3, 2], 3, True)
        with tempfile.TemporaryDirectory() as folder:
            os.makedirs(os.path.join(folder, "textures"))
            os.makedirs(os.path.join(folder, "animations"))
            cut_sheet.write_png(source, os.path.join(folder, "messy.png"))
            output = os.path.join(folder, "textures", "clean.png")
            anim = os.path.join(folder, "animations", "clean.anim")
            with open(os.devnull, 'w') as null:
                stdout, sys.stdout = sys.stdout, null
                try:
                    code = cut_sheet.main([os.path.join(folder, "messy.png"), output, "--anim", anim,
                                           "--rows", "walk,jump:12:1", "--json"])
                finally:
                    sys.stdout = stdout
            self.assertEqual(0, code)
            with open(anim, encoding='utf-8') as file:
                data = json.load(file)
            self.assertEqual("../textures/clean.png", data["texture"])
            sheet = cut_sheet.read_png(output)
            self.assertEqual(3 * data["clips"]["walk"]["frames"][0]["rect"][2], sheet.width)

            code, out, _ = run_main([os.path.join(folder, "messy.png"), output, "--scale", "3", "--cell", "40x48",
                                     "--anchor", "box", "--background", "#FF00FF"])
            self.assertEqual(0, code)
            self.assertIn("background #FF00FF", out)
            self.assertIn("(from the options)", out)
            self.assertIn("cell 40 x 48", out)

    def test_main_writes_nothing_on_an_error(self):
        source, _ = messy(random.Random(11), [3, 2], 1, False)
        with tempfile.TemporaryDirectory() as folder:
            messy_png = os.path.join(folder, "messy.png")
            cut_sheet.write_png(source, messy_png)
            output = os.path.join(folder, "clean.png")
            anim = os.path.join(folder, "clean.anim")
            damaged = os.path.join(folder, "damaged.png")
            with open(damaged, 'wb') as file:
                file.write(cut_sheet.encode_png(source)[:-40])
            taken = os.path.join(folder, "taken.anim")
            os.makedirs(taken)  # the .anim cannot be written once the sheet is: the sheet is removed
            wrong = [
                [messy_png, output, "--rows", "walk"],
                [messy_png, output, "--fps", "nan"], [messy_png, output, "--fps", "0"],
                [messy_png, output, "--rows", "walk:inf,jump"],
                [messy_png, output, "--scale", "nan"], [messy_png, output, "--scale", "inf"],
                [messy_png, output, "--scale", "2", "--height", "4"], [messy_png, output, "--height", "0"],
                [messy_png, output, "--background", "FFF"], [messy_png, output, "--background", "FFFFFFFF"],
                [messy_png, output, "--background=-FFFFF"], [messy_png, output, "--frames", "3,a"],
                [messy_png, output, "--cell", "16xa"], [messy_png, output, "--cell", "0"],
                [damaged, output], [os.path.join(folder, "missing.png"), output],
                [messy_png, os.path.join(folder, "clean")],
                [messy_png, os.path.join(folder, "missing", "clean.png"), "--anim", anim],
                [messy_png, output, "--anim", os.path.join(folder, "missing", "clean.anim")],
                [messy_png, output, "--anim", taken],
            ]
            for args in wrong:
                self.assertEqual(1, run_main(args)[0], args)
                self.assertEqual(["damaged.png", "messy.png", "taken.anim"], sorted(os.listdir(folder)), args)
                self.assertEqual([], os.listdir(taken), args)


class FixtureTest(unittest.TestCase):
    # The reference read by the engine (AnimationSetDataTest) is what the tool writes today
    def test_the_reference_of_the_engine_is_up_to_date(self):
        result, text = fixture()
        with open(FIXTURE_ANIM, encoding='utf-8') as file:
            self.assertEqual(text, file.read(), "python tools/tests/test_cut_sheet.py --fixture")
        sheet = cut_sheet.read_png(FIXTURE_PNG)
        self.assertEqual((result.sheet.width, result.sheet.height), (sheet.width, sheet.height))
        self.assertEqual(result.sheet.pixels, sheet.pixels, "python tools/tests/test_cut_sheet.py --fixture")


if __name__ == "__main__":
    if sys.argv[1:] == ["--fixture"]:
        fixture_result, fixture_text = fixture()
        os.makedirs(os.path.dirname(FIXTURE_ANIM), exist_ok=True)
        os.makedirs(os.path.dirname(FIXTURE_PNG), exist_ok=True)
        with open(FIXTURE_ANIM, 'w', encoding='utf-8', newline='\n') as out:
            out.write(fixture_text)
        cut_sheet.write_png(fixture_result.sheet, FIXTURE_PNG)
        print("wrote %s and %s" % (FIXTURE_ANIM, FIXTURE_PNG))
    else:
        unittest.main()

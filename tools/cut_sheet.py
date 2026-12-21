"""Cuts a sheet of sprites whose frames are not on an exact grid into cells of a fixed size, and writes the set of
animations of the engine (.anim) that plays it.

The sheet may be drawn at several screen pixels per art pixel and its columns and rows may have an uneven pitch: the
frames are found by the empty bands between them (every empty band of a row of frames cuts it, every empty row of the
sheet cuts it in rows of frames), the scale is found from the lengths of the runs of one color, each frame is reduced
to art pixels (opaque when half of its block is, of the most frequent color of the block) and placed in its cell with its feet at the bottom, the middle
of its base (its bottom rows) on the middle of the cell. Each row of frames becomes a clip, each frame gets its box
"bounds" (its opaque pixels, from the origin of the set: the middle of the bottom of the cell).

    python tools/cut_sheet.py <in.png> <out.png> [--anim <out.anim>] [--rows walk:10,attack:12:1] [--cell 16|16x32]
                              [--frames 8,6] [--scale 4 | --height 24] [--background RRGGBB] [--anchor base|box]
                              [--fps 10] [--json]

Nothing is written when an error is found (a frame wider than its cell, a count that does not match...); warnings
(a frame that does not follow the scale of the sheet, a part much narrower than the others, a frame moved to fit)
are printed with the report. Without dependency: the PNG are read and written by this file. Tests:
python -m unittest discover -s tools/tests (test_cut_sheet).
"""

import argparse
import json
import math
import os
import re
import struct
import sys
import zlib
from collections import Counter

# A pixel is opaque from this alpha (0 to 255) on
OPAQUE = 128
# The bottom rows of a frame read as its base (the part that does not move from a frame to the next), share of height
BASE_SHARE = 0.08
# A frame follows the scale of the sheet when this share of its runs of one color are multiples of it
SCALE_SHARE = 0.9
# A part narrower than this share of the median width of its row is reported (a piece of a frame?)
NARROW_SHARE = 1 / 3
# The default cell is the size the frames need, rounded up to a multiple of this
CELL_STEP = 8
EMPTY = -1


class CutError(Exception):
    """An error of the sheet or of the options: nothing is written."""


class Image:
    """An image of RGBA pixels: pixels[y * width + x] = 0xRRGGBBAA."""

    def __init__(self, width, height, pixels=None):
        self.width = width
        self.height = height
        self.pixels = pixels if pixels is not None else [0] * (width * height)

    def get(self, x, y):
        return self.pixels[y * self.width + x]


# ---------------------------------------------------------------------------------------------------------- PNG

PNG_SIGNATURE = b'\x89PNG\r\n\x1a\n'
CHANNELS = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}


def read_png(path):
    with open(path, 'rb') as file:
        return decode_png(file.read())


def decode_png(data):
    """The pixels of a PNG (every color type and bit depth, transparency of tRNS), not interlaced."""
    try:
        return _decode_png(data)
    except (struct.error, IndexError, zlib.error) as e:
        raise CutError("damaged PNG (%s)" % e) from None


def _decode_png(data):
    if not data.startswith(PNG_SIGNATURE):
        raise CutError("not a PNG file")
    pos = len(PNG_SIGNATURE)
    header = None
    palette = []
    transparency = None
    compressed = bytearray()
    while pos + 8 <= len(data):
        length, kind = struct.unpack('>I4s', data[pos:pos + 8])
        content = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if kind == b'IHDR':
            header = struct.unpack('>IIBBBBB', content)
        elif kind == b'PLTE':
            palette = [tuple(content[i:i + 3]) for i in range(0, len(content) - 2, 3)]
        elif kind == b'tRNS':
            transparency = content
        elif kind == b'IDAT':
            compressed += content
        elif kind == b'IEND':
            break
    if header is None:
        raise CutError("PNG without IHDR")
    width, height, depth, color_type, _, _, interlace = header
    if color_type not in CHANNELS or depth not in (1, 2, 4, 8, 16):
        raise CutError("PNG of an unknown color type %d or depth %d" % (color_type, depth))
    if interlace != 0:
        raise CutError("interlaced PNG are not read: save it without interlacing")
    if width < 1 or height < 1:
        raise CutError("PNG of %d x %d pixels: nothing to cut" % (width, height))

    channels = CHANNELS[color_type]
    stride = (width * channels * depth + 7) // 8
    lines = _unfilter(zlib.decompress(bytes(compressed)), height, stride, max(1, channels * depth // 8))
    maximum = (1 << depth) - 1
    pixels = []
    for line in lines:
        samples = _samples(line, width * channels, depth)
        for x in range(width):
            values = samples[x * channels:(x + 1) * channels]
            pixels.append(_rgba(values, color_type, depth, maximum, palette, transparency))
    return Image(width, height, pixels)


def _unfilter(raw, height, stride, bpp):
    lines = []
    previous = bytearray(stride)
    pos = 0
    for _ in range(height):
        kind = raw[pos]
        line = bytearray(raw[pos + 1:pos + 1 + stride])
        if len(line) < stride:
            raise CutError("damaged PNG (its pixels stop before its last line)")
        pos += 1 + stride
        if kind == 1:
            for i in range(bpp, stride):
                line[i] = (line[i] + line[i - bpp]) & 255
        elif kind == 2:
            for i in range(stride):
                line[i] = (line[i] + previous[i]) & 255
        elif kind == 3:
            for i in range(stride):
                left = line[i - bpp] if i >= bpp else 0
                line[i] = (line[i] + ((left + previous[i]) >> 1)) & 255
        elif kind == 4:
            for i in range(stride):
                a = line[i - bpp] if i >= bpp else 0
                b = previous[i]
                c = previous[i - bpp] if i >= bpp else 0
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                line[i] = (line[i] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 255
        elif kind != 0:
            raise CutError("PNG with an unknown filter %d" % kind)
        lines.append(line)
        previous = line
    return lines


def _samples(line, count, depth):
    if depth == 8:
        return line
    if depth == 16:
        return [(line[2 * i] << 8) | line[2 * i + 1] for i in range(count)]
    per_byte = 8 // depth
    mask = (1 << depth) - 1
    return [(line[i // per_byte] >> (8 - depth * (i % per_byte + 1))) & mask for i in range(count)]


def _rgba(values, color_type, depth, maximum, palette, transparency):
    def byte(value):
        return value >> 8 if depth == 16 else value * 255 // maximum

    if color_type == 3:
        index = values[0]
        if index >= len(palette):
            raise CutError("PNG with a palette index %d out of its palette" % index)
        r, g, b = palette[index]
        a = transparency[index] if transparency is not None and index < len(transparency) else 255
    elif color_type in (0, 4):
        r = g = b = byte(values[0])
        a = byte(values[1]) if color_type == 4 else 255
        if transparency is not None and color_type == 0 and values[0] == struct.unpack('>H', transparency[:2])[0]:
            a = 0
    else:
        r, g, b = byte(values[0]), byte(values[1]), byte(values[2])
        a = byte(values[3]) if color_type == 6 else 255
        if transparency is not None and color_type == 2 \
                and tuple(values[:3]) == struct.unpack('>HHH', transparency[:6]):
            a = 0
    return (r << 24) | (g << 16) | (b << 8) | a


def encode_png(image):
    """A PNG of RGBA 8 bits of the image."""
    raw = bytearray()
    for y in range(image.height):
        raw.append(0)
        for x in range(image.width):
            raw += struct.pack('>I', image.get(x, y))

    def chunk(kind, content):
        return struct.pack('>I', len(content)) + kind + content \
            + struct.pack('>I', zlib.crc32(kind + content) & 0xffffffff)

    return PNG_SIGNATURE + chunk(b'IHDR', struct.pack('>IIBBBBB', image.width, image.height, 8, 6, 0, 0, 0)) \
        + chunk(b'IDAT', zlib.compress(bytes(raw), 9)) + chunk(b'IEND', b'')


def write_png(image, path):
    with open(path, 'wb') as file:
        file.write(encode_png(image))


# ---------------------------------------------------------------------------------------------------------- Cutting

class Frame:
    """A frame of the sheet: its place (row, column), its box in the source, its art pixels and its place in its cell."""

    def __init__(self, row, column, box):
        self.row = row
        self.column = column
        self.box = box  # x0, y0, x1, y1 of the source, exclusive
        self.art = None  # Image of the art pixels, trimmed to its opaque pixels
        self.anchor = 0.0  # x of the middle of its base (or box), art pixels from its left
        self.offset = (0, 0)  # place of the art in its cell, art pixels
        self.warnings = []


class Clip:
    def __init__(self, name, fps, repeat):
        self.name = name
        self.fps = fps
        self.repeat = repeat


class Result:
    """What cut() found: the sheet of cells, the frames by row, the set of animations, the report."""

    def __init__(self):
        self.sheet = None
        self.rows = []
        self.cell = (0, 0)
        self.scale = 1.0
        self.scale_share = None  # share of the runs that are multiples of the scale found; None when given
        self.background = None  # None: transparent, else the 0xRRGGBB of the key color

    def frames(self):
        return [frame for row in self.rows for frame in row]


def opacity_of(image, background=None):
    """The opaque pixels of the image (1 per pixel) and the background: transparent (None) or a key color (0xRRGGBB),
    given, or the one of the top left pixel when it is opaque."""
    if background is None and (image.pixels[0] & 0xff) >= OPAQUE:
        background = image.pixels[0] >> 8
    mask = bytearray(len(image.pixels))
    for i, pixel in enumerate(image.pixels):
        if (pixel & 0xff) >= OPAQUE and (background is None or pixel >> 8 != background):
            mask[i] = 1
    return mask, background


def parts(counts, forced=None):
    """The parts of an axis between its empty bands (counts[i] = opaque pixels of the line i): (start, end) of each,
    exclusive, trimmed to its opaque lines. Every empty band cuts; with a count forced, only its widest bands."""
    filled = [i for i, count in enumerate(counts) if count]
    if not filled:
        return []
    bands = []  # (start, length) of the empty bands strictly inside
    start = None
    for i in range(filled[0], filled[-1] + 1):
        if counts[i] == 0 and start is None:
            start = i
        elif counts[i] != 0 and start is not None:
            bands.append((start, i - start))
            start = None
    if forced is not None:
        if forced < 1:
            raise CutError("a count of parts must be 1 or more, got %d" % forced)
        if len(bands) < forced - 1:
            raise CutError("only %d parts found, %d asked" % (len(bands) + 1, forced))
        # The widest bands, the first ones on equal width
        widest = sorted(range(len(bands)), key=lambda b: (-bands[b][1], b))[:forced - 1]
        bands = [bands[b] for b in sorted(widest)]
    result = []
    begin = filled[0]
    for band_start, length in bands:
        result.append((begin, band_start))
        begin = band_start + length
    result.append((begin, filled[-1] + 1))
    return result


def box_of(mask, width, x0, y0, x1, y1):
    """The box of the opaque pixels of a region (x0, y0, x1, y1, exclusive), None if it has none."""
    left, top, right, bottom = x1, y1, x0, y0
    for y in range(y0, y1):
        row = y * width
        for x in range(x0, x1):
            if mask[row + x]:
                left, right = min(left, x), max(right, x + 1)
                top, bottom = min(top, y), max(bottom, y + 1)
    return None if left >= right else (left, top, right, bottom)


def find_frames(mask, width, height, frames_per_row=None):
    """The frames of the sheet, by row: rows cut by the empty rows of the sheet, frames by the empty columns of their
    row. frames_per_row forces the count of rows and of frames of each row (the widest bands cut)."""
    row_counts = [sum(mask[y * width:(y + 1) * width]) for y in range(height)]
    rows = parts(row_counts, None if frames_per_row is None else len(frames_per_row))
    if not rows:
        raise CutError("the sheet has no opaque pixel")
    result = []
    for r, (y0, y1) in enumerate(rows):
        column_counts = [0] * width
        for y in range(y0, y1):
            row = y * width
            for x in range(width):
                column_counts[x] += mask[row + x]
        columns = parts(column_counts, None if frames_per_row is None else frames_per_row[r])
        result.append([Frame(r, c, box_of(mask, width, x0, y0, x1, y1)) for c, (x0, x1) in enumerate(columns)])
    return result


def runs(image, mask, box):
    """The lengths of the runs of one value (a color, or empty) along the rows and the columns of a box."""
    x0, y0, x1, y1 = box
    lengths = []

    def value(x, y):
        i = y * image.width + x
        return image.pixels[i] if mask[i] else EMPTY

    for y in range(y0, y1):
        length, last = 0, None
        for x in range(x0, x1):
            v = value(x, y)
            if v == last:
                length += 1
            else:
                if length:
                    lengths.append(length)
                length, last = 1, v
        lengths.append(length)
    for x in range(x0, x1):
        length, last = 0, None
        for y in range(y0, y1):
            v = value(x, y)
            if v == last:
                length += 1
            else:
                if length:
                    lengths.append(length)
                length, last = 1, v
        lengths.append(length)
    return lengths


def share_of_multiples(lengths, scale):
    if not lengths:
        return 1.0
    return sum(1 for length in lengths if length % scale == 0) / len(lengths)


def find_scale(lengths, largest):
    """The largest whole scale (source pixels per art pixel, up to largest) of which most runs are multiples, with
    that share."""
    counts = Counter(lengths)
    total = len(lengths)
    for scale in range(max(1, largest), 1, -1):
        share = sum(n for length, n in counts.items() if length % scale == 0) / total
        if share >= SCALE_SHARE:
            return scale, share
    return 1, 1.0


def block_color(colors, total):
    """The art pixel of a block of the source from its opaque colors: empty (0) when less than half of the block is
    opaque, else the most frequent color of the most frequent group of close colors (4 bits per channel), the first
    one met on equal count. Never a color the block does not have; the only color of a block of pixel art."""
    if 2 * len(colors) < total:
        return 0
    groups = Counter(color & 0xF0F0F000 for color in colors)
    group = groups.most_common(1)[0][0]
    return Counter(color for color in colors if color & 0xF0F0F000 == group).most_common(1)[0][0]


def reduce(image, mask, box, scale):
    """The art pixels of a box of the source, one per block it covers (block_color), trimmed to its opaque pixels;
    None if nothing opaque is left."""
    x0, y0, x1, y1 = box
    # Every source pixel of the box in a block: the last block of a length that is not a multiple of the scale is
    # smaller (opaque from half of it, as the others)
    width = max(1, int(math.ceil((x1 - x0) / scale - 1e-6)))
    height = max(1, int(math.ceil((y1 - y0) / scale - 1e-6)))

    def bounds(start, end, i, count):
        low = start + min(end - start - 1, int(round(i * scale)))
        if i == count - 1:
            return low, end
        return low, max(low + 1, min(end, start + int(round((i + 1) * scale))))

    art = Image(width, height)
    for j in range(height):
        sy0, sy1 = bounds(y0, y1, j, height)
        for i in range(width):
            sx0, sx1 = bounds(x0, x1, i, width)
            colors = [image.pixels[y * image.width + x] for y in range(sy0, sy1) for x in range(sx0, sx1)
                      if mask[y * image.width + x]]
            art.pixels[j * width + i] = block_color(colors, (sy1 - sy0) * (sx1 - sx0))
    art_mask = bytearray(1 if p else 0 for p in art.pixels)
    trimmed = box_of(art_mask, width, 0, 0, width, height)
    if trimmed is None:
        return None
    tx0, ty0, tx1, ty1 = trimmed
    return Image(tx1 - tx0, ty1 - ty0, [art.get(x, y) for y in range(ty0, ty1) for x in range(tx0, tx1)])


def anchor_of(art, mode):
    """The x of the point placed on the middle of the cell, art pixels from the left: the middle of the opaque pixels
    of the base (bottom rows) of the frame, or of its whole box."""
    if mode == 'box':
        return art.width / 2
    rows = max(1, int(round(art.height * BASE_SHARE)))
    columns = [x for y in range(art.height - rows, art.height) for x in range(art.width) if art.get(x, y)]
    return (min(columns) + max(columns) + 1) / 2


def positive(value):
    """True for a number greater than 0 and finite (NaN and the infinite are not)."""
    return value > 0 and math.isfinite(value)


def round_half_up(value):
    return int(math.floor(value + 0.5))


def parse_cell(text):
    try:
        if 'x' in text:
            width, height = (int(v) for v in text.split('x'))
        else:
            width = height = int(text)
    except ValueError:
        raise CutError("--cell expects a size (16) or a width and a height (16x32), got %s" % text) from None
    if width < 1 or height < 1:
        raise CutError("--cell must be 1 pixel or more, got %s" % text)
    return width, height


def parse_clips(text, fps):
    """The clips of --rows: name[:fps[:repeat]] separated by commas."""
    clips = []
    for item in text.split(','):
        fields = item.strip().split(':')
        if not fields[0] or len(fields) > 3:
            raise CutError("--rows expects name[:fps[:repeat]] separated by commas, got %s" % item)
        try:
            clip_fps = float(fields[1]) if len(fields) > 1 else fps
            repeat = int(fields[2]) if len(fields) > 2 else None
        except ValueError:
            raise CutError("--rows: fps and repeat of %s must be numbers" % item) from None
        if not positive(clip_fps) or (repeat is not None and repeat < 0):
            raise CutError("--rows: %s needs fps > 0 and a repeat of 0 (loop) or more" % item)
        if any(clip.name == fields[0] for clip in clips):
            raise CutError("--rows: the clip %s is named twice" % fields[0])
        clips.append(Clip(fields[0], clip_fps, repeat))
    return clips


def cut(image, cell=None, frames_per_row=None, scale=None, height=None, background=None, anchor='base'):
    """Cuts the sheet: frames, scale, art pixels, cells. Raises CutError when the result would be wrong."""
    if scale is not None and height is not None:
        raise CutError("give the scale or the height of the tallest frame, not both")
    if anchor not in ('base', 'box'):
        raise CutError("the anchor is base or box, got %s" % anchor)
    result = Result()
    mask, result.background = opacity_of(image, background)
    result.rows = find_frames(mask, image.width, image.height, frames_per_row)
    frames = result.frames()

    # The scale: given, from the height of the tallest frame, or found from the runs of all frames; each frame is
    # checked against a whole scale, found or given
    frame_lengths = None
    if scale is not None:
        if not positive(scale):
            raise CutError("the scale must be greater than 0, got %s" % scale)
        result.scale = float(scale)
    elif height is not None:
        if not (height >= 1 and math.isfinite(height)):
            raise CutError("the height must be 1 art pixel or more, got %s" % height)
        result.scale = max(f.box[3] - f.box[1] for f in frames) / height
    else:
        frame_lengths = [runs(image, mask, frame.box) for frame in frames]
        smallest = min(min(f.box[2] - f.box[0], f.box[3] - f.box[1]) for f in frames)
        found, result.scale_share = find_scale([n for own in frame_lengths for n in own], smallest)
        result.scale = float(found)
    if height is None and result.scale.is_integer():
        whole = int(result.scale)
        if frame_lengths is None:
            frame_lengths = [runs(image, mask, frame.box) for frame in frames]
        for frame, own in zip(frames, frame_lengths):
            share = share_of_multiples(own, whole)
            if share < SCALE_SHARE:
                frame.warnings.append("does not follow the scale %d of the sheet (%d%% of its runs)"
                                      % (whole, round(share * 100)))

    for frame in frames:
        frame.art = reduce(image, mask, frame.box, result.scale)
        if frame.art is None:
            raise CutError("frame %d,%d: nothing is left once reduced to the scale %g" % (frame.row, frame.column,
                                                                                       result.scale))
        frame.anchor = anchor_of(frame.art, anchor)

    for row in result.rows:
        widths = sorted(f.box[2] - f.box[0] for f in row)
        median = widths[len(widths) // 2]
        for frame in row:
            if frame.box[2] - frame.box[0] < median * NARROW_SHARE:
                frame.warnings.append("much narrower than the others of its row: a piece of a frame? (--frames)")

    # The cell: given, or what the frames need (both sides of the anchor), rounded up
    if cell is None:
        half = max(max(f.anchor, f.art.width - f.anchor) for f in frames)
        needed_width = 2 * int(math.ceil(half))
        needed_height = max(f.art.height for f in frames)
        cell = (-(-needed_width // CELL_STEP) * CELL_STEP, -(-needed_height // CELL_STEP) * CELL_STEP)
    result.cell = cell
    cell_width, cell_height = cell

    for frame in frames:
        art = frame.art
        if art.width > cell_width or art.height > cell_height:
            raise CutError("frame %d,%d: %d x %d art pixels do not fit in a cell of %d x %d"
                           % (frame.row, frame.column, art.width, art.height, cell_width, cell_height))
        x = round_half_up(cell_width / 2 - frame.anchor)
        fitted = min(max(x, 0), cell_width - art.width)
        if fitted != x:
            frame.warnings.append("moved by %d pixels to fit in its cell: its base is off the middle" % (fitted - x))
        frame.offset = (fitted, cell_height - art.height)

    columns = max(len(row) for row in result.rows)
    result.sheet = Image(columns * cell_width, len(result.rows) * cell_height)
    for frame in frames:
        left = frame.column * cell_width + frame.offset[0]
        top = frame.row * cell_height + frame.offset[1]
        for y in range(frame.art.height):
            for x in range(frame.art.width):
                pixel = frame.art.get(x, y)
                if pixel:
                    result.sheet.pixels[(top + y) * result.sheet.width + left + x] = pixel

    problems = check(image, mask, result)
    if problems:
        raise CutError("; ".join(problems))
    return result


def check(image, mask, result):
    """What must hold in every result, whatever the sheet: each frame has its feet on the bottom of its cell, inside its
    cell, and the sheet has no color the source does not have. The problems found (empty: none)."""
    problems = []
    cell_width, cell_height = result.cell
    sheet = result.sheet
    sheet_mask = bytearray(1 if p else 0 for p in sheet.pixels)
    for frame in result.frames():
        x0, y0 = frame.column * cell_width, frame.row * cell_height
        box = box_of(sheet_mask, sheet.width, x0, y0, x0 + cell_width, y0 + cell_height)
        if box is None or box[3] != y0 + cell_height:
            problems.append("frame %d,%d: its feet are not on the bottom of its cell" % (frame.row, frame.column))
        elif box != (x0 + frame.offset[0], y0 + frame.offset[1], x0 + frame.offset[0] + frame.art.width,
                     y0 + cell_height):
            problems.append("frame %d,%d: not where it was placed" % (frame.row, frame.column))
    colors = {p for p, m in zip(image.pixels, mask) if m}
    invented = {p for p in sheet.pixels if p} - colors
    if invented:
        problems.append("%d colors of the result are not in the source" % len(invented))
    return problems


# ---------------------------------------------------------------------------------------------------------- Output

def animation_set(result, texture, clips):
    """The text of the .anim: one clip per row of frames, the origin of the set on the middle of the bottom of the
    cell, the box "bounds" of each frame from it."""
    cell_width, cell_height = result.cell
    origin = (cell_width // 2, cell_height)
    lines = ['{', '    "texture": %s,' % json.dumps(texture), '    "origin": [%d, %d],' % origin, '    "clips": {']
    for r, row in enumerate(result.rows):
        clip = clips[r]
        head = '        %s: {' % json.dumps(clip.name)
        if clip.repeat is not None:
            head += ' "repeat": %d,' % clip.repeat
        lines.append(head)
        lines.append('            "frames": [')
        duration = round(1 / clip.fps, 6)
        for c, frame in enumerate(row):
            ox, oy = frame.offset
            entry = {"rect": [frame.column * cell_width, frame.row * cell_height, cell_width, cell_height],
                     "duration": duration,
                     "boxes": {"bounds": [ox - origin[0], oy - origin[1], frame.art.width, frame.art.height]}}
            lines.append('                ' + json.dumps(entry) + (',' if c < len(row) - 1 else ''))
        lines.append('            ]')
        lines.append('        }' + (',' if r < len(result.rows) - 1 else ''))
    lines += ['    }', '}']
    return '\n'.join(lines) + '\n'


def report(result, source, clips):
    """The report of a cut as JSON data."""
    return {
        "source": {"width": source.width, "height": source.height,
                   "background": None if result.background is None else "#%06X" % result.background},
        "scale": result.scale,
        "scaleShare": None if result.scale_share is None else round(result.scale_share, 3),
        "cell": list(result.cell), "sheet": [result.sheet.width, result.sheet.height],
        "rows": [{"clip": clips[r].name, "frames": [{
            "column": f.column, "box": list(f.box), "size": [f.art.width, f.art.height], "offset": list(f.offset),
            "warnings": f.warnings} for f in row]} for r, row in enumerate(result.rows)],
    }


def print_report(data):
    source = data["source"]
    print("source %d x %d, background %s" % (source["width"], source["height"], source["background"] or "transparent"))
    if data["scaleShare"] is None:
        print("scale %g source pixels per art pixel (from the options)" % data["scale"])
    else:
        print("scale %g source pixels per art pixel (%d%% of the runs)" % (data["scale"],
                                                                           round(data["scaleShare"] * 100)))
    print("cell %d x %d, sheet %d x %d" % tuple(data["cell"] + data["sheet"]))
    for r, row in enumerate(data["rows"]):
        print("row %d (%s): %d frames" % (r, row["clip"], len(row["frames"])))
        for frame in row["frames"]:
            for warning in frame["warnings"]:
                print("  warning: frame %d,%d %s" % (r, frame["column"], warning))


def write_all(sheet, output, anim, text):
    """Writes the sheet and its set (when text is not None), both or none: what was written is removed on an error."""
    written = []
    try:
        write_png(sheet, output)
        written.append(output)
        if text is not None:
            with open(anim, 'w', encoding='utf-8', newline='\n') as file:
                written.append(anim)
                file.write(text)
    except OSError:
        for path in written:
            try:
                os.remove(path)
            except OSError:
                pass
        raise


def main(argv=None):
    parser = argparse.ArgumentParser(description="Cuts a sheet of sprites not on an exact grid into cells of a fixed "
                                                 "size and writes its set of animations (.anim).")
    parser.add_argument("source", help="the sheet to cut (PNG)")
    parser.add_argument("output", help="the sheet of cells to write (PNG)")
    parser.add_argument("--anim", help="the set of animations to write (.anim), its texture = the output by its path")
    parser.add_argument("--rows", help="the clips of the rows, in order: name[:fps[:repeat]],... (default: row0...)")
    parser.add_argument("--fps", type=float, default=10, help="frames per second of the clips (default 10)")
    parser.add_argument("--cell", help="size of a cell in art pixels: 16 or 16x32 (default: what the frames need, "
                                       "rounded up to a multiple of 8)")
    parser.add_argument("--frames", help="frames of each row, forcing the cuts: 8,6,4 (default: every empty band cuts)")
    parser.add_argument("--scale", type=float, help="source pixels per art pixel (default: found)")
    parser.add_argument("--height", type=int, help="height of the tallest frame in art pixels, for a scale that is not "
                                                   "a whole number")
    parser.add_argument("--background", help="the key color of the background, RRGGBB (default: the top left pixel "
                                             "when opaque, else transparent)")
    parser.add_argument("--anchor", default="base", choices=("base", "box"),
                        help="what is placed on the middle of the cell: the base of the frame or its box")
    parser.add_argument("--json", action="store_true", help="prints the report as JSON")
    args = parser.parse_args(argv)

    try:
        background = None
        if args.background is not None:
            if not re.fullmatch(r'#?[0-9A-Fa-f]{6}', args.background):
                raise CutError("--background expects RRGGBB, got %s" % args.background)
            background = int(args.background.lstrip('#'), 16)
        frames_per_row = None
        if args.frames is not None:
            try:
                frames_per_row = [int(v) for v in args.frames.split(',')]
            except ValueError:
                raise CutError("--frames expects counts separated by commas, got %s" % args.frames) from None
        cell = parse_cell(args.cell) if args.cell is not None else None
        if not positive(args.fps):
            raise CutError("--fps must be a number greater than 0, got %s" % args.fps)
        if not args.output.lower().endswith('.png'):
            raise CutError("the output is a PNG, its name ends with .png: %s" % args.output)
        source = read_png(args.source)
        result = cut(source, cell, frames_per_row, args.scale, args.height, background, args.anchor)
        if args.rows is not None:
            clips = parse_clips(args.rows, args.fps)
            if len(clips) != len(result.rows):
                raise CutError("--rows names %d clips, the sheet has %d rows of frames" % (len(clips),
                                                                                         len(result.rows)))
        else:
            clips = [Clip("row%d" % r, args.fps, None) for r in range(len(result.rows))]
        text = None
        if args.anim is not None:
            try:
                texture = os.path.relpath(os.path.abspath(args.output),
                                          os.path.dirname(os.path.abspath(args.anim))).replace(os.sep, '/')
            except ValueError:
                raise CutError("the output and the .anim must be on the same drive: the .anim names its texture "
                               "by its relative path") from None
            text = animation_set(result, texture, clips)
        for path in (args.output, args.anim):
            folder = os.path.dirname(os.path.abspath(path)) if path is not None else None
            if folder is not None and not os.path.isdir(folder):
                raise CutError("the folder of %s does not exist" % path)
        write_all(result.sheet, args.output, args.anim, text)
    except (CutError, OSError) as e:
        print("error: %s" % e, file=sys.stderr)
        return 1

    data = report(result, source, clips)
    if args.json:
        print(json.dumps(data, indent=2))
    else:
        print_report(data)
        print("wrote %s%s" % (args.output, "" if args.anim is None else ", " + args.anim))
    return 0


if __name__ == "__main__":
    sys.exit(main())

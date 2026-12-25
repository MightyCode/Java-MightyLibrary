#!/usr/bin/env python3
"""Regenerates the pixel art font of the engine (enginePixel, four styles) from its glyph sheet.

    python mightylib/fonts/generate_pixel.py [--preview out.png [text...]]

The sheet (comic-relief/enginePixel.glyphs, UTF-8) is the source: the glyphs drawn from Comic Relief (SIL OFL 1.1) at
16 pixels, without smoothing, then thinned to strokes of one pixel and redrawn by hand. An entry is one of:

    U+0061 a 10            a drawing: its first row (the cell has the rows 2 to 21, the capitals start at 7, the
    ..####                 x-height at 10, the baseline is under 17), then its rows, '#' for the ink
    U+0410 А = U+0041      the drawing of another character
    U+00E9 é = U+0065 U+0301   a character and marks, placed over or under it
    U+0020 width 3         a blank of this width

The other styles come from the regular one: bold is one pixel wider, italic shifts the rows. No library is needed.
"""
import re
import struct
import sys
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent
SHEET = ROOT / "comic-relief/enginePixel.glyphs"
OUT = ROOT.parent / "src/main/resources/assets/mightylib/textures/fonts"

SIZE = 16
TOP, BOTTOM = 2, 21
HEIGHT = BOTTOM - TOP + 1
X_HEIGHT_TOP, BASELINE = 10, 17
OGONEK = 0x328
# Blank columns before and after the drawing of a character
BEARING = 1
# Rows of an italic glyph shifted by one more pixel
SLANT = 4
ATLAS_WIDTH = 512
STYLES = (("enginePixel", False, False), ("enginePixelBold", True, False),
          ("enginePixelItalic", False, True), ("enginePixelBoldItalic", True, True))


def fail(number: int, reason: str):
    raise SystemExit(f"{SHEET.name}:{number}: {reason}")


def compose(base, mark, code: int):
    """The ink of a mark, drawn for a letter of the x-height, moved over or under the ink of base."""
    ink, mark_ink = base[1], mark[1]
    above = max(y for _, y in mark_ink) < X_HEIGHT_TOP
    edge = min(y for _, y in ink) if above else max(y for _, y in ink)
    row = [x for x, y in ink if y == edge]
    # On the stem of a letter which has only it on this side (L, j, r, T), else on the middle of the letter
    centered = row if len(row) == 1 else [x for x, _ in ink]
    left, right = min(centered), max(centered)
    mark_left, mark_right = min(x for x, _ in mark_ink), max(x for x, _ in mark_ink)
    dx = right - mark_right if code == OGONEK else (left + right - mark_left - mark_right) // 2
    dy = edge - X_HEIGHT_TOP if above else edge - BASELINE
    return {(x + dx, y + dy) for x, y in mark_ink}


def read_sheet():
    """code -> (width of the drawing, ink as a set of (x, row))"""
    glyphs = {}
    lines = SHEET.read_text(encoding="utf-8").splitlines()
    i = 0
    while i < len(lines):
        number, line = i + 1, lines[i]
        i += 1
        if not line or line.startswith(";"):
            continue
        entry = re.fullmatch(r"U\+([0-9A-F]{4})(?: (\S))?(?: (\d+)| width (\d+)| = (.+))", line)
        if not entry:
            fail(number, f"not an entry: {line}")
        code = int(entry[1], 16)
        if code in glyphs:
            fail(number, f"U+{code:04X} is given twice")
        if entry[2] and entry[2] != chr(code):
            fail(number, f"U+{code:04X} is {chr(code)}, not {entry[2]}")

        if entry[4]:
            glyphs[code] = (int(entry[4]), set())
        elif entry[5]:
            parts = [int(part[2:], 16) for part in entry[5].split()]
            for part in parts:
                if part not in glyphs:
                    fail(number, f"U+{part:04X} is not drawn above")
            width, ink = glyphs[parts[0]]
            for part in parts[1:]:
                ink = ink | compose(glyphs[parts[0]], glyphs[part], part)
            left, right = min(0, min(x for x, _ in ink)), max(width - 1, max(x for x, _ in ink))
            glyphs[code] = (right - left + 1, {(x - left, y) for x, y in ink})
        else:
            start = i
            while i < len(lines) and lines[i] and not lines[i].startswith((";", "U+")):
                i += 1
            rows = lines[start:i]
            if not rows or len({len(row) for row in rows}) != 1 or set("".join(rows)) - set("#."):
                fail(number, f"U+{code:04X}: rows of '#' and '.', of the same length")
            top = int(entry[3])
            glyphs[code] = (len(rows[0]), {(x, top + y) for y, row in enumerate(rows)
                                           for x, pixel in enumerate(row) if pixel == "#"})
        if any(not TOP <= y <= BOTTOM for _, y in glyphs[code][1]):
            fail(number, f"U+{code:04X} leaves the rows {TOP} to {BOTTOM}")

    # The marks only serve the composed characters: the engine draws one character after the other
    return {code: glyph for code, glyph in sorted(glyphs.items()) if not 0x300 <= code < 0x370}


def style(glyph, bold: bool, italic: bool):
    """(advance, ink) of a glyph from its pen, in the rows of the cell"""
    width, ink = glyph
    ink = {(x + BEARING, y) for x, y in ink}
    if bold:
        ink |= {(x + 1, y) for x, y in ink}
    if italic:
        ink = {(x + (BASELINE - y) // SLANT, y) for x, y in ink}
    return width + 2 * BEARING + bold, {(x, y - TOP) for x, y in ink}


def pack(glyphs):
    """code -> (x, y) in the atlas, one transparent texel around each cell, and the height of the atlas"""
    places, x, y = {}, 1, 1
    for code, (_, ink) in glyphs.items():
        width = cell_width(ink)
        if x + width + 1 > ATLAS_WIDTH:
            x, y = 1, y + HEIGHT + 1
        places[code] = (x, y)
        x += width + 1
    height = 1
    while height < y + HEIGHT + 1:
        height *= 2
    return places, height


def cell_width(ink) -> int:
    return max((x for x, _ in ink), default=0) + 1


def write_png(path: Path, width: int, height: int, color_type: int, pixel) -> None:
    """8 bits by channel (color_type 0: gray, 6: RGBA), pixel(x, y) gives the bytes of a pixel"""
    rows = b"".join(b"\0" + b"".join(pixel(x, y) for x in range(width)) for y in range(height))

    def chunk(kind: bytes, data: bytes) -> bytes:
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    path.write_bytes(b"\x89PNG\r\n\x1a\n"
                     + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, color_type, 0, 0, 0))
                     + chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b""))


def write_font(folder: Path, name: str, glyphs, bold: bool, italic: bool) -> None:
    places, height = pack(glyphs)
    lit = {(places[code][0] + x, places[code][1] + y) for code, (_, ink) in glyphs.items() for x, y in ink}
    # White texels, the ink opaque: the color of the text multiplies them
    write_png(folder / f"{name}_0.png", ATLAS_WIDTH, height, 6,
              lambda x, y: b"\xff\xff\xff\xff" if (x, y) in lit else b"\xff\xff\xff\0")

    # No offset: the cell of a character starts at its pen and has the height of the line (Text draws it there)
    lines = [f'info face="Engine Pixel" size=-{SIZE} bold={int(bold)} italic={int(italic)} charset="" unicode=1 '
             "stretchH=100 smooth=0 aa=1 padding=0,0,0,0 spacing=1,1 outline=0",
             f"common lineHeight={HEIGHT} base={BASELINE + 1 - TOP} scaleW={ATLAS_WIDTH} scaleH={height} pages=1 "
             "packed=0 alphaChnl=0 redChnl=4 greenChnl=4 blueChnl=4",
             f'page id=0 file="{name}_0.png"', f"chars count={len(glyphs)}"]
    for code, (advance, ink) in glyphs.items():
        x, y = places[code]
        lines.append(f"char id={code} x={x} y={y} width={cell_width(ink)} height={HEIGHT} xoffset=0 yoffset=0 "
                     f"xadvance={advance} page=0 chnl=15")
    (folder / f"{name}.fnt").write_text("\n".join(lines) + "\n", encoding="utf-8", newline="\n")
    print(f"generated {name}: {len(glyphs)} characters, atlas {ATLAS_WIDTH} x {height}")


def preview(path: Path, fonts, texts, scale: int = 3) -> None:
    """The texts in each style, one line each, to check the sheet by eye"""
    lit, width, top = set(), 0, 0
    for glyphs in fonts:
        for text in texts:
            pen = 2
            for char in text:
                advance, ink = glyphs.get(ord(char), glyphs[32])
                lit |= {(pen + x, top + y) for x, y in ink}
                pen += advance
            width, top = max(width, pen + 4), top + HEIGHT
    write_png(path, width * scale, top * scale, 0,
              lambda x, y: b"\xff" if (x // scale, y // scale) in lit else b"\0")


def styles():
    """(name, bold, italic, code -> (advance, ink)) of each style"""
    drawings = read_sheet()
    return [(name, bold, italic, {code: style(glyph, bold, italic) for code, glyph in drawings.items()})
            for name, bold, italic in STYLES]


def main() -> None:
    fonts = styles()
    if len(sys.argv) > 2 and sys.argv[1] == "--preview":
        preview(Path(sys.argv[2]), [glyphs for _, _, _, glyphs in fonts],
                sys.argv[3:] or ["The quick brown fox jumps over the lazy dog. 0123456789"])
        return
    for name, bold, italic, glyphs in fonts:
        write_font(OUT, name, glyphs, bold, italic)


if __name__ == "__main__":
    main()

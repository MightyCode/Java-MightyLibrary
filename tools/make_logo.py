#!/usr/bin/env python3
"""The logo of the engine, an M of tiles, and everything made from it: the drawing is this file.

    python tools/make_logo.py

Writes, from the root of the repository:
- logo/: the symbol (logo.svg, logo.png, logo.ico) and the symbol with the name, for a light page (logo-name.svg,
  logo-name.png) and for a dark one (logo-name-dark.svg, logo-name-dark.png);
- resources/icon/: the icon of the windows of the demo, one image per size, each drawn on its own pixels;
- demo/src/main/package/: the icon of the executable of the demo (tools/make_icon.py);
- manual/overrides/assets/images/: the logo and the favicon of the manual.

Without dependency. Tests: python -m unittest discover -s tools/tests (test_make_logo).
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import make_icon  # noqa: E402 (after the path of tools/)
from cut_sheet import Image, encode_png  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# Lit side, face and shaded side of the tiles
TILES = {
    "B": ("6fb4f7", "3a8ee6", "2463ae"),
    "R": ("ff6a92", "e0245e", "9c1541"),
    "Y": ("ffe48a", "ffcc40", "d0922a"),
}
# On the header of the manual, blue itself
ON_BLUE = dict(TILES, B=("ffffff", "dde6f7", "a3b4d9"))
SYMBOL = ("B...B",
          "BR.RB",
          "B.Y.B",
          "B...B",
          "B...B")

# Side of the image: side of a tile
ICONS = {16: 3, 24: 4, 32: 6, 48: 9}
ICON_NAMES = {size: "icon" if size == 32 else "icon%d" % size for size in ICONS}

# The letters of the name, from the top of the capitals (7 rows, 2 more under the line)
LETTERS = {
    "M": ("X...X", "XX.XX", "X.X.X", "X.X.X", "X...X", "X...X", "X...X"),
    "L": ("X...", "X...", "X...", "X...", "X...", "X...", "XXXX"),
    "a": ("....", "....", ".XX.", "...X", ".XXX", "X..X", ".XXX"),
    "b": ("X...", "X...", "XXX.", "X..X", "X..X", "X..X", "XXX."),
    "g": ("....", "....", ".XXX", "X..X", "X..X", "X..X", ".XXX", "...X", "XXX."),
    "h": ("X...", "X...", "XXX.", "X..X", "X..X", "X..X", "X..X"),
    "i": ("X", ".", "X", "X", "X", "X", "X"),
    "r": ("...", "...", "X.X", "XX.", "X..", "X..", "X.."),
    "t": (".X.", ".X.", "XXX", ".X.", ".X.", ".X.", "..X"),
    "y": ("....", "....", "X..X", "X..X", "X..X", "X..X", ".XXX", "...X", "XXX."),
}
# Colors of the two words
LIGHT_PAGE = ("2463ae", "1b2340")
DARK_PAGE = ("6fb4f7", "fff6dc")


class Grid:
    """A drawing of pixels: (x, y) -> color in hexadecimal, transparent elsewhere."""

    def __init__(self, width, height):
        self.width = width
        self.height = height
        self.pixels = {}

    def fill(self, x, y, width, height, color):
        for j in range(y, y + height):
            for i in range(x, x + width):
                self.pixels[i, j] = color

    def image(self, factor=1):
        def pixel(x, y):
            color = self.pixels.get((x // factor, y // factor))
            return 0 if color is None else int(color, 16) << 8 | 0xFF

        width, height = self.width * factor, self.height * factor
        return Image(width, height, [pixel(x, y) for y in range(height) for x in range(width)])

    def svg(self, title):
        """The same pixels as rectangles, one path per color."""
        paths = {}
        for y in range(self.height):
            x = 0
            while x < self.width:
                color = self.pixels.get((x, y))
                length = 1
                while color is not None and self.pixels.get((x + length, y)) == color:
                    length += 1
                if color is not None:
                    paths.setdefault(color, []).append("M%d %dh%dv1h-%dz" % (x, y, length, length))
                x += length
        lines = ['<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 %d %d" shape-rendering="crispEdges">'
                 % (self.width, self.height), "<title>%s</title>" % title]
        lines += ['<path fill="#%s" d="%s"/>' % (color, "".join(parts)) for color, parts in paths.items()]
        return "\n".join(lines) + "\n</svg>\n"


def draw_symbol(grid, left, top, side, tiles):
    """The M, each tile lit from the top left; side: the one of a tile."""
    edge = max(1, side // 6)
    for row, line in enumerate(SYMBOL):
        for column, tile in enumerate(line):
            if tile == ".":
                continue
            lit, face, shaded = tiles[tile]
            x, y = left + column * side, top + row * side
            grid.fill(x, y, side, side, face)
            grid.fill(x, y + side - edge, side, edge, shaded)
            grid.fill(x + side - edge, y, edge, side, shaded)
            grid.fill(x, y, side - edge, edge, lit)
            grid.fill(x, y, edge, side - edge, lit)


def icon(size, tiles=None):
    grid = Grid(size, size)
    side = ICONS[size]
    margin = (size - side * len(SYMBOL)) // 2
    draw_symbol(grid, margin, margin, side, tiles or TILES)
    return grid


def draw_word(grid, word, x, y, scale, color):
    """Returns where the next letter goes."""
    for letter in word:
        rows = LETTERS[letter]
        for j, row in enumerate(rows):
            for i, dot in enumerate(row):
                if dot == "X":
                    grid.fill(x + i * scale, y + j * scale, scale, scale, color)
        x += (len(rows[0]) + 1) * scale
    return x


def logo_with_name(colors):
    height, scale, gap = 32, 2, 8
    words = ("Mighty", "Library")
    letters = [LETTERS[letter] for word in words for letter in word]
    text = sum(len(rows[0]) + 1 for rows in letters) * scale - scale
    grid = Grid(1 + 30 + gap + text + 1, height)
    draw_symbol(grid, 1, 1, 6, TILES)
    x = 1 + 30 + gap
    # The capitals are centered on the symbol
    for word, color in zip(words, colors):
        x = draw_word(grid, word, x, (height - 7 * scale) // 2, scale, color)
    return grid


def files():
    """Every file made from the drawing: path from the root -> content."""
    symbol = icon(32)
    made = {
        "logo/logo.svg": symbol.svg("MightyLibrary").encode("utf-8"),
        "logo/logo.png": encode_png(symbol.image(16)),
        "manual/overrides/assets/images/logo.svg": icon(32, ON_BLUE).svg("MightyLibrary").encode("utf-8"),
        "manual/overrides/assets/images/favicon.png": encode_png(icon(48).image()),
    }
    for name, colors in (("logo-name", LIGHT_PAGE), ("logo-name-dark", DARK_PAGE)):
        logo = logo_with_name(colors)
        made["logo/%s.svg" % name] = logo.svg("MightyLibrary").encode("utf-8")
        made["logo/%s.png" % name] = encode_png(logo.image(6))

    images = [icon(size).image() for size in ICONS]
    for size, image in zip(ICONS, images):
        made["resources/icon/%s.png" % ICON_NAMES[size]] = encode_png(image)
    png, ico = make_icon.icons(images)
    made["demo/src/main/package/icon.png"] = png
    made["demo/src/main/package/icon.ico"] = ico
    made["logo/logo.ico"] = ico
    return made


def main():
    for path, content in files().items():
        full = os.path.join(ROOT, *path.split("/"))
        os.makedirs(os.path.dirname(full), exist_ok=True)
        with open(full, "wb") as file:
            file.write(content)
        print("make_logo: %s" % path)
    return 0


if __name__ == "__main__":
    sys.exit(main())

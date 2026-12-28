#!/usr/bin/env python3
"""The icons of the executable of a game, from its pixel art icon: icon.ico (Windows) and icon.png (Linux), read by the
profile game-folder of mightylib-game-parent in src/main/package/.

    python tools/make_icon.py <image.png> <folder>
    python tools/make_icon.py resources/icon/icon.png demo/src/main/package

The image is enlarged to 256 x 256 by a whole factor, without smoothing: it is square and its side divides 256 (16, 32,
64, 128, 256). Without dependency. Nothing is written on an error. Exit codes: 0 ok, 2 error.
Tests: python -m unittest discover -s tools/tests (test_make_icon).
"""
import argparse
import os
import struct
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from cut_sheet import CutError, Image, encode_png, read_png  # noqa: E402 (after the path of tools/)

SIZE = 256


class IconError(Exception):
    """An image that can't be the icon, with its reason."""


def enlarge(image):
    """The image at SIZE x SIZE, each of its pixels repeated."""
    if image.width != image.height:
        raise IconError("the image is not square: %d x %d" % (image.width, image.height))
    if SIZE % image.width:
        raise IconError("its side does not divide %d: %d" % (SIZE, image.width))
    factor = SIZE // image.width
    return Image(SIZE, SIZE, [image.get(x // factor, y // factor) for y in range(SIZE) for x in range(SIZE)])


def ico(png):
    """An icon file of Windows that holds one PNG of SIZE x SIZE (a side of 256 is written 0)."""
    header = struct.pack("<HHH", 0, 1, 1)
    entry_size = 16
    entry = struct.pack("<BBBBHHII", 0, 0, 0, 0, 1, 32, len(png), len(header) + entry_size)
    return header + entry + png


def make(source, folder):
    """Writes icon.png and icon.ico in the folder, created when needed; returns their paths."""
    png = encode_png(enlarge(read_png(source)))
    os.makedirs(folder, exist_ok=True)
    paths = []
    for name, content in (("icon.png", png), ("icon.ico", ico(png))):
        path = os.path.join(folder, name)
        with open(path, "wb") as file:
            file.write(content)
        paths.append(path)
    return paths


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("image", help="the pixel art icon of the game (PNG)")
    parser.add_argument("folder", help="where icon.png and icon.ico are written (src/main/package of the game)")
    args = parser.parse_args(argv)
    try:
        for path in make(args.image, args.folder):
            print("make_icon: %s" % path)
    except (IconError, CutError, OSError) as e:
        print("make_icon: %s: %s" % (args.image, e), file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    sys.exit(main())

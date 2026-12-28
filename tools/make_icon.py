#!/usr/bin/env python3
"""The icons of the executable of a game, from its pixel art icon: icon.ico (Windows) and icon.png (Linux), read by the
profile game-folder of mightylib-game-parent in src/main/package/.

    python tools/make_icon.py <image.png>... <folder>
    python tools/make_icon.py icon.png icon16.png <your game>/src/main/package

icon.png is 256 x 256. icon.ico holds every size of SIZES that an image gives by a whole factor, without smoothing: each
size comes from the largest image whose side divides it. One image is enough when its side divides 256 (16, 32, 64, 128,
256); a second one of 16 or 48 pixels, drawn for this size, keeps the small icons of Windows sharp. The images are
square. Without dependency. Nothing is written on an error. Exit codes: 0 ok, 2 error.
Tests: python -m unittest discover -s tools/tests (test_make_icon).
"""
import argparse
import os
import struct
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from cut_sheet import CutError, Image, encode_png, read_png  # noqa: E402 (after the path of tools/)

SIZE = 256
# The sizes Windows shows (title bar, task bar, desktop, at each scale of the screen)
SIZES = (16, 24, 32, 48, 64, 128, SIZE)


class IconError(Exception):
    """An image that can't be the icon, with its reason."""


def enlarge(image, size):
    """The image at size x size, each of its pixels repeated."""
    factor = size // image.width
    return Image(size, size, [image.get(x // factor, y // factor) for y in range(size) for x in range(size)])


def ico(pngs):
    """An icon file of Windows that holds these PNG, by their side (a side of 256 is written 0)."""
    header = struct.pack("<HHH", 0, 1, len(pngs))
    offset = len(header) + 16 * len(pngs)
    entries = b""
    for size, png in pngs.items():
        entries += struct.pack("<BBBBHHII", size % 256, size % 256, 0, 0, 1, 32, len(png), offset)
        offset += len(png)
    return header + entries + b"".join(pngs.values())


def icons(images):
    """The contents of icon.png and icon.ico."""
    for image in images:
        if image.width != image.height:
            raise IconError("the image is not square: %d x %d" % (image.width, image.height))
        if not any(size % image.width == 0 for size in SIZES):
            raise IconError("its side divides none of the sizes %s: %d" % (", ".join(map(str, SIZES)), image.width))
    pngs = {}
    for size in SIZES:
        sources = [image for image in images if size % image.width == 0]
        if sources:
            pngs[size] = encode_png(enlarge(max(sources, key=lambda image: image.width), size))
    if SIZE not in pngs:
        raise IconError("no image whose side divides %d: %s" % (SIZE, ", ".join(str(image.width) for image in images)))
    return pngs[SIZE], ico(pngs)


def make(sources, folder):
    """Writes icon.png and icon.ico in the folder, created when needed; returns their paths."""
    contents = icons([read_png(source) for source in sources])
    os.makedirs(folder, exist_ok=True)
    paths = []
    for name, content in zip(("icon.png", "icon.ico"), contents):
        path = os.path.join(folder, name)
        with open(path, "wb") as file:
            file.write(content)
        paths.append(path)
    return paths


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("images", nargs="+", help="the pixel art icon of the game (PNG), in one or several sizes")
    parser.add_argument("folder", help="where icon.png and icon.ico are written (src/main/package of the game)")
    args = parser.parse_args(argv)
    try:
        for path in make(args.images, args.folder):
            print("make_icon: %s" % path)
    except (IconError, CutError, OSError) as e:
        print("make_icon: %s: %s" % (", ".join(args.images), e), file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    sys.exit(main())

"""
Generates the pixel art frame of the GUI of the demo (GUIWidgets2D, zone svg-gui): a frame of 16 x 16 pixels, corners of
4 pixels cut by one transparent pixel, a dark outline, a light edge at the top and the left, a darker one at the bottom
and the right, a flat center; drawn by a TextureDrawable in nine-slice (margins of 4). Written for the project. Without
dependency (PNG written by the script).

    python tools/generate_gui_frame.py
"""
import os
import struct
import zlib

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "demo", "src", "main", "resources", "assets",
                   "demo", "textures", "gui", "pixelFrame.png")
SIZE = 16

CLEAR = (0, 0, 0, 0)
OUTLINE = (27, 31, 46, 255)
LIGHT = (240, 214, 150, 255)
DARK = (122, 78, 40, 255)
FILL = (190, 135, 77, 255)


def pixel(x, y):
    last = SIZE - 1
    # The four corners cut by one pixel
    if (x, y) in ((0, 0), (last, 0), (0, last), (last, last)):
        return CLEAR
    if x == 0 or y == 0 or x == last or y == last:
        return OUTLINE
    if x == 1 or y == 1:
        return LIGHT
    if x == last - 1 or y == last - 1:
        return DARK
    return FILL


def write_png(path, width, height, rows):
    def chunk(kind, body):
        return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body) & 0xFFFFFFFF)

    raw = b"".join(b"\x00" + bytes(value for color in row for value in color) for row in rows)
    data = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
    data += chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as file:
        file.write(data)


if __name__ == "__main__":
    write_png(OUT, SIZE, SIZE, [[pixel(x, y) for x in range(SIZE)] for y in range(SIZE)])
    print("--" + os.path.relpath(OUT))

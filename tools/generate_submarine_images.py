"""
Generates the images of Submarine2D (resources/textures/world/submarine*.png), drawn by the code: no third-party
licence. The left and right sides of the three backgrounds join.

    python tools/generate_submarine_images.py
"""
import math
import os
import random

from generate_layers import write_png

FOLDER = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "resources", "textures", "world")
CLEAR = (0, 0, 0, 0)
# The height of the view, which the backgrounds fill
VIEW = 270


def rgb(text, alpha=255):
    return int(text[0:2], 16), int(text[2:4], 16), int(text[4:6], 16), alpha


class Canvas:
    """Rows of pixels; what leaves an image that repeats comes back on its other side."""

    def __init__(self, width, height, color=CLEAR, repeats=False):
        self.width, self.height, self.repeats = width, height, repeats
        self.rows = [[color] * width for _ in range(height)]

    def put(self, x, y, color):
        if self.repeats:
            x %= self.width
        if 0 <= x < self.width and 0 <= y < self.height:
            self.rows[y][x] = color

    def rect(self, left, top, width, height, color):
        for y in range(top, top + height):
            for x in range(left, left + width):
                self.put(x, y, color)

    def ellipse(self, center_x, center_y, radius_x, radius_y, color):
        """Around a point between pixels when it is a whole number."""
        for y in range(math.floor(center_y - radius_y), math.ceil(center_y + radius_y)):
            for x in range(math.floor(center_x - radius_x), math.ceil(center_x + radius_x)):
                if ((x + 0.5 - center_x) / radius_x) ** 2 + ((y + 0.5 - center_y) / radius_y) ** 2 <= 1:
                    self.put(x, y, color)

    def save(self, name):
        write_png(os.path.join(FOLDER, name + ".png"), self.width, self.height, self.rows)


def ship():
    image = Canvas(32, 16)
    hull, light, dark = rgb("e8b53a"), rgb("ffe08a"), rgb("a8702a")
    image.ellipse(16, 10, 13, 5.5, dark)
    image.ellipse(16, 9.5, 13, 4.8, hull)
    image.rect(9, 6, 13, 1, light)
    # The tower and its periscope, the propeller, the fin
    image.rect(13, 2, 7, 4, hull)
    image.rect(13, 2, 7, 1, light)
    image.rect(17, 0, 1, 2, dark)
    image.rect(17, 0, 3, 1, dark)
    image.rect(1, 6, 1, 7, rgb("c8d0d8"))
    image.rect(2, 9, 2, 1, dark)
    image.rect(5, 12, 4, 2, dark)
    # The portholes and the lamp
    for left in (10, 15, 20):
        image.rect(left, 8, 3, 3, rgb("28506e"))
        image.put(left, 8, rgb("9fe4ff"))
    image.rect(28, 9, 2, 2, rgb("fff6c8"))
    return image


def torpedo():
    image = Canvas(12, 6)
    image.rect(2, 1, 8, 4, rgb("d84a3a"))
    image.rect(2, 1, 8, 1, rgb("ff9a7a"))
    image.rect(10, 2, 1, 2, rgb("ffe8c0"))
    image.rect(0, 0, 2, 6, rgb("7a8694"))
    image.rect(0, 2, 1, 2, rgb("ffd060"))
    return image


def mine():
    image = Canvas(16, 16)
    spike = rgb("9aa4b0")
    image.rect(7, 0, 2, 16, spike)
    image.rect(0, 7, 16, 2, spike)
    for side in range(3):
        for x, y in ((2 + side, 2 + side), (13 - side, 2 + side), (2 + side, 13 - side), (13 - side, 13 - side)):
            image.put(x, y, spike)
    image.ellipse(8, 8, 5.5, 5.5, rgb("2c3440"))
    image.ellipse(7, 7, 3.5, 3.5, rgb("46525f"))
    image.rect(7, 7, 2, 2, rgb("ff4838"))
    return image


def jelly():
    """Two frames side by side, its arms apart then together."""
    image = Canvas(32, 24)
    body, light, arm = rgb("7ce8ff"), rgb("e0ffff"), rgb("48b8e8", 220)
    for frame in range(2):
        left, spread = 16 * frame, 1 - frame
        for index, x in enumerate((4, 7, 10)):
            side = (index - 1) * spread
            for y in range(10, 20 + 2 * (index % 2) + frame):
                wave = (y // 3 + index) % 2
                image.put(left + x + wave + side * (y - 10) // 5, y, arm)
        image.ellipse(left + 8, 7, 6 + spread, 6, body)
        image.rect(left + 1 + frame, 9, 14 - 2 * frame, 2, body)
        image.ellipse(left + 7, 5, 3, 2.2, light)
    return image


def boss():
    """An angler fish as large as a part of the screen, towards the left."""
    image = Canvas(80, 64)
    skin, shade, belly = rgb("6a4a78"), rgb("46304f"), rgb("9a7a98")
    image.ellipse(44, 36, 32, 24, shade)
    image.ellipse(43, 34, 31, 22, skin)
    image.ellipse(38, 46, 22, 8, belly)
    # The tail and the fin
    for step in range(12):
        image.rect(68 + step, 34 - step - 4, 1, 2 * step + 8, shade)
        image.rect(38 + step, 4 + step // 2, 2, 12, shade)
    # The mouth and its teeth
    image.rect(8, 36, 24, 10, rgb("1a0e1c"))
    for x in range(9, 32, 4):
        image.rect(x, 36, 2, 4, rgb("f4f0dc"))
        image.rect(x + 1, 42, 2, 4, rgb("f4f0dc"))
    # The eye
    image.ellipse(28, 25, 6, 6, rgb("f0e8a0"))
    image.ellipse(26, 25, 2.5, 3.5, rgb("280818"))
    # The lure in front of it
    for x, y in ((26, 14), (24, 11), (21, 9), (18, 8), (15, 8), (12, 9)):
        image.rect(x, y, 3, 2, shade)
    image.ellipse(9, 12, 4, 4, rgb("fff0a0"))
    return image


def blast():
    """Four frames of 32 pixels side by side."""
    image = Canvas(128, 32)
    spots = random.Random(5)
    colors = (rgb("fff8d0"), rgb("ffd060"), rgb("f07830"), rgb("8a8f98", 200))
    for frame, (radius, core) in enumerate(((7, 5), (12, 8), (15, 8), (15, 0))):
        center = 32 * frame + 16
        for _ in range(14):
            angle, far = spots.uniform(0, 2 * math.pi), spots.uniform(0.4, 0.8) * radius
            size = max(1.5, radius * 0.3 - 0.5 * (frame == 3))
            image.ellipse(center + math.cos(angle) * far, 16 + math.sin(angle) * far, size, size,
                          colors[min(3, frame + 1)])
        if core:
            image.ellipse(center, 16, core, core, colors[frame])
    return image


def bubble():
    """What the large enemy spits."""
    image = Canvas(8, 8)
    image.ellipse(4, 4, 4, 4, rgb("c050e0"))
    image.ellipse(4, 4, 2.5, 2.5, rgb("ffb0ff"))
    return image


def lamp():
    image = Canvas(16, 16)
    image.rect(4, 0, 8, 3, rgb("5a6470"))
    image.rect(5, 3, 6, 7, rgb("fff0b0"))
    image.rect(6, 4, 2, 4, rgb("ffffff"))
    image.rect(4, 10, 8, 1, rgb("5a6470"))
    return image


def rock():
    """Eight tiles of 16 pixels: four whole ones, then the surfaces of a ground (4, 5) and of a ceiling (6, 7)."""
    image = Canvas(64, 32)
    spots = random.Random(9)
    base, dark, light = rgb("5c5a6e"), rgb("454356"), rgb("77758a")
    moss, moss_light = rgb("3f7a68"), rgb("6fb890")
    for tile in range(8):
        left, top = 16 * (tile % 4), 16 * (tile // 4)
        image.rect(left, top, 16, 16, base)
        for color in (dark, dark, light):
            for _ in range(3):
                x, y = spots.randrange(1, 11), spots.randrange(1, 13)
                image.rect(left + x, top + y, spots.randrange(2, 5), 2, color)
        for x in range(16):
            thick = 2 + spots.randrange(3)
            if tile in (4, 5):
                image.rect(left + x, top, 1, thick, moss)
                image.put(left + x, top, moss_light)
            elif tile in (6, 7):
                image.rect(left + x, top + 16 - thick, 1, thick, dark)
    return image


def waves(x, width, *parts):
    """A line that joins at the width: each part is (turns, height, shift)."""
    return sum(height * math.sin(2 * math.pi * turns * x / width + shift) for turns, height, shift in parts)


def far():
    """The water, darker towards the bottom in flat bands, and rays from the surface."""
    width = 128
    image = Canvas(width, VIEW, repeats=True)
    top, bottom = (58, 142, 178), (16, 44, 84)
    for y in range(VIEW):
        part = y // 18 * 18 / VIEW
        color = tuple(round(a + (b - a) * part) for a, b in zip(top, bottom))
        for x in range(width):
            image.put(x, y, color + (255,))
    for start, size in ((10, 14), (58, 8), (92, 18)):
        for y in range(150):
            fade = 1 - y / 150
            for x in range(size):
                place = (start + x - y // 3) % width
                old = image.rows[y][place]
                image.put(place, y, tuple(min(255, round(c + 22 * fade)) for c in old[:3]) + (255,))
    return image


def middle():
    """Hills under the sea, and a wreck on one of them."""
    width = 320
    image = Canvas(width, VIEW, repeats=True)
    color, edge = rgb("1d4a70"), rgb("2a6288")
    for x in range(width):
        ground = round(196 + waves(x, width, (2, 22, 0.4), (5, 8, 1.9), (11, 3, 0.7)))
        image.rect(x, ground, 1, VIEW - ground, color)
        image.rect(x, ground, 1, 2, edge)
    wreck = rgb("173c5e")
    for step in range(44):
        image.rect(200 + step, 196 + step // 6, 1, 18, wreck)
    image.rect(216, 168, 3, 32, wreck)
    image.rect(208, 176, 18, 2, wreck)
    return image


def near():
    """Weeds and pillars, dark, the closest to the rock."""
    width = 256
    image = Canvas(width, VIEW, repeats=True)
    color, edge = rgb("12324e"), rgb("1c4668")
    for x in range(width):
        ground = round(238 + waves(x, width, (3, 8, 2.2), (7, 4, 0.1)))
        image.rect(x, ground, 1, VIEW - ground, color)
        image.put(x, ground, edge)
    for start, tall in ((18, 74), (30, 52), (104, 96), (116, 60), (126, 40), (196, 84), (210, 58)):
        for y in range(tall):
            place = start + round(3 * math.sin(y / 11 + start))
            image.rect(place, 244 - y, 4 if y < tall - 12 else 2, 1, color)
            if y % 9 == 4:
                image.rect(place + (4 if y % 2 else -4), 244 - y, 4, 2, edge)
    return image


IMAGES = {"submarineShip": ship, "submarineTorpedo": torpedo, "submarineMine": mine, "submarineJelly": jelly,
          "submarineBoss": boss, "submarineBlast": blast, "submarineBubble": bubble, "submarineLamp": lamp,
          "submarineRock": rock, "submarineFar": far, "submarineMiddle": middle, "submarineNear": near}


def main():
    for name, draw in IMAGES.items():
        draw().save(name)


if __name__ == "__main__":
    main()

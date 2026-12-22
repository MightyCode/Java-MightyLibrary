"""
Generates the sky of the rooms of JavaPlatformer2D (resources/textures/world/entitiesSky.png), drawn by the code: no
third-party licence. An evening sky of 192 x 272 pixels, as high as a room; its left and right sides join: the image
layers of the rooms (resources/tiled/entitiesRoom*.tmj) repeat it in x.

    python tools/generate_sky.py
"""
import os
import random

from generate_layers import write_png

WIDTH, HEIGHT = 192, 272
BAND = 16
PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "resources", "textures", "world",
                    "entitiesSky.png")

TOP, BOTTOM = (18, 20, 44), (112, 66, 88)
STAR = (170, 176, 210)
CLOUD, CLOUD_SHADE = (92, 72, 108), (70, 56, 92)

# Left, top, width of the lowest row of each cloud; a cloud may cross the side of the picture
CLOUDS = ((10, 150, 58), (84, 108, 44), (150, 176, 70), (60, 206, 40))


def sky():
    rows = []
    for y in range(HEIGHT):
        # Bands of one color, as in pixel art, a checkerboard of two rows between them
        band = (y + BAND // 2) // BAND
        if (y + BAND // 2) % BAND < 2:
            colors = [band - ((x + y) % 2) for x in range(WIDTH)]
        else:
            colors = [band] * WIDTH
        rows.append([shade(max(0, value) * BAND / HEIGHT) for value in colors])

    stars = random.Random(7)
    for _ in range(46):
        x, y = stars.randrange(WIDTH), stars.randrange(HEIGHT // 2)
        rows[y][x] = STAR + (255,)

    for left, top, width in CLOUDS:
        for row in range(4):
            inset = (4 - row) * width // 14
            for x in range(left + inset, left + width - inset // 2):
                for y in range(top + 3 * row, top + 3 * row + 3):
                    rows[y][x % WIDTH] = (CLOUD_SHADE if row == 3 else CLOUD) + (255,)
    return rows


def shade(position):
    return tuple(round(a + (b - a) * min(1, position)) for a, b in zip(TOP, BOTTOM)) + (255,)


if __name__ == "__main__":
    write_png(PATH, WIDTH, HEIGHT, sky())

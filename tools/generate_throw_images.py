"""
Generates the images that Throw2D repeats (resources/textures/world/throwClouds.png and throwEarth.png), drawn by the
code: no third-party licence. The left and right sides of each one join, the top and the bottom of the earth too.

    python tools/generate_throw_images.py
"""
import os
import random

from generate_layers import write_png

FOLDER = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "resources", "textures", "world")
CLOUDS_SIZE, EARTH_SIZE = (192, 32), (32, 32)
CLEAR, CLOUD, CLOUD_SHADE = (255, 255, 255, 0), (255, 255, 255, 255), (214, 226, 240, 255)
EARTH, PEBBLE, HOLE = (92, 66, 46, 255), (122, 92, 66, 255), (74, 52, 36, 255)

# Left, bottom, width of the lowest row of each cloud
CLOUD_PLACES = ((6, 26, 52), (76, 18, 34), (120, 30, 62))


def clouds():
    width, height = CLOUDS_SIZE
    rows = [[CLEAR] * width for _ in range(height)]
    for left, bottom, length in CLOUD_PLACES:
        # Flat rows of two pixels, shorter and shorter to the top
        for step in range(length // 8):
            inset = step * step // 2 + (step % 2) * 3
            for y in (bottom - 2 * step, bottom - 2 * step - 1):
                for x in range(left + inset, left + length - inset):
                    if y >= 0:
                        rows[y][x % width] = CLOUD_SHADE if step == 0 else CLOUD
    return rows


def earth():
    width, height = EARTH_SIZE
    rows = [[EARTH] * width for _ in range(height)]
    places = random.Random(11)
    for color, count in ((HOLE, 9), (PEBBLE, 9)):
        for _ in range(count):
            left, top = places.randrange(width), places.randrange(height)
            for x in range(left, left + places.randint(2, 4)):
                rows[top][x % width] = color
                rows[(top + 1) % height][x % width] = color
    return rows


def main():
    write_png(os.path.join(FOLDER, "throwClouds.png"), *CLOUDS_SIZE, clouds())
    write_png(os.path.join(FOLDER, "throwEarth.png"), *EARTH_SIZE, earth())


if __name__ == "__main__":
    main()

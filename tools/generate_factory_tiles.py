"""
Generates the tiles of the zone factory of LuaScripts2D (resources/textures/world/factoryTiles.png), drawn by the code:
no third-party licence. Tiles of 16 x 16 pixels, eight by row, their ids those of resources/tiled/factoryTiles.tsj:
0 to 2 a conveyor belt (left end, middle, right end), 3 and 4 a grating, 5 to 7 a sliding door (left edge, middle, right
edge), 8 and 9 a lever off and on, 10 the floor, 11 a wall.

    python tools/generate_factory_tiles.py
"""
import os

from generate_layers import write_png

FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "resources", "textures", "world",
                    "factoryTiles.png")
TILE, COLUMNS, ROWS = 16, 8, 2
CLEAR = (0, 0, 0, 0)
STEEL, STEEL_LIGHT, STEEL_DARK = (118, 128, 142, 255), (168, 178, 190, 255), (66, 73, 86, 255)
RUBBER, RUBBER_LIGHT = (44, 46, 54, 255), (74, 78, 90, 255)
YELLOW, BLACK = (236, 184, 54, 255), (40, 38, 42, 255)
FLOOR, FLOOR_LINE = (92, 94, 104, 255), (80, 82, 92, 255)
WALL, WALL_LIGHT, WALL_DARK = (148, 104, 82, 255), (176, 130, 102, 255), (112, 76, 62, 255)
RED, GREEN = (206, 70, 60, 255), (92, 190, 96, 255)


def belt(x, y, end):
    # end: -1 the left end, 1 the right one, 0 the middle; the notches join from a tile to the next
    from_end = x if end < 0 else TILE - 1 - x if end > 0 else TILE
    if from_end < 4:
        if from_end == 0 and y in (0, 15):
            return CLEAR
        return STEEL_LIGHT if y in (1, 2) else STEEL if from_end < 3 else STEEL_DARK
    if y in (0, 15):
        return STEEL_DARK
    if y in (1, 14):
        return STEEL
    return RUBBER_LIGHT if (x + abs(2 * y - 15) // 4) % 8 == 0 else RUBBER


def grating(x, y, crossed):
    if x in (0, 15) or y in (0, 15):
        return STEEL_LIGHT if x == 0 or y == 0 else STEEL_DARK
    if (x % 5 == 0) or (crossed and y % 5 == 0):
        return STEEL
    return BLACK


def door(x, y, edge):
    from_edge = x if edge < 0 else TILE - 1 - x if edge > 0 else TILE
    if from_edge < 3:
        return STEEL_LIGHT if from_edge == 1 else STEEL_DARK
    return YELLOW if (x + y) % 16 < 8 else BLACK


def lever(x, y, on):
    if 4 <= x <= 11 and 11 <= y <= 14:
        return STEEL_DARK if y == 14 else STEEL
    # The arm leans to the left (off) or to the right (on), a ball at its end
    side = 1 if on else -1
    tip = 7.5 + side * 4.5
    if (x - tip) ** 2 + (y - 3.5) ** 2 <= 5:
        return GREEN if on else RED
    if 4 <= y <= 10 and abs(x - (7.5 + side * (11 - y) * 0.6)) <= 1:
        return STEEL_LIGHT
    return CLEAR


def floor(x, y):
    return FLOOR_LINE if x == 0 or y == 0 else FLOOR


def wall(x, y):
    row = y // 8
    if y % 8 == 7 or (x + 4 * row) % 8 == 7:
        return WALL_DARK
    return WALL_LIGHT if y % 8 == 0 else WALL


TILES = (lambda x, y: belt(x, y, -1), lambda x, y: belt(x, y, 0), lambda x, y: belt(x, y, 1),
         lambda x, y: grating(x, y, False), lambda x, y: grating(x, y, True),
         lambda x, y: door(x, y, -1), lambda x, y: door(x, y, 0), lambda x, y: door(x, y, 1),
         lambda x, y: lever(x, y, False), lambda x, y: lever(x, y, True), floor, wall)


def main():
    rows = [[CLEAR] * (COLUMNS * TILE) for _ in range(ROWS * TILE)]
    for index, tile in enumerate(TILES):
        left, top = index % COLUMNS * TILE, index // COLUMNS * TILE
        for y in range(TILE):
            for x in range(TILE):
                rows[top + y][left + x] = tile(x, y)
    write_png(FILE, COLUMNS * TILE, ROWS * TILE, rows)


if __name__ == "__main__":
    main()

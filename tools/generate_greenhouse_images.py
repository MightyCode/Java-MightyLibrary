"""
Generates the image of the beds of Greenhouse2D (resources/textures/world/greenhouseBeds.png), drawn by the code: no
third-party licence. Tiles of 16 x 16 pixels, a row by palette (normal, then contrast), a column by drawing: the earth,
a sprout, the leaves then the ripe plant of each seed, a withered plant, one that is not known (its mod taken out), the
frame of the selected bed (white: tinted by the game). The plants are drawn over the earth. The columns are those of BedDrawings.

    python tools/generate_greenhouse_images.py
"""
import os

from generate_layers import write_png

FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "resources", "textures", "world",
                    "greenhouseBeds.png")
TILE = 16

# A letter by pixel, "." for nothing. The colors of the letters are those of the palette and of the plant
SPROUT = ("................",
          "................",
          "................",
          "................",
          "................",
          "................",
          "................",
          "................",
          "................",
          "......l..l......",
          ".....lLllLl.....",
          "......lLLl......",
          ".......LL.......",
          ".......LL.......",
          "................",
          "................")
LEAVES = ("................",
          "................",
          "................",
          "................",
          "......l..l......",
          "....l.lLLl.l....",
          "...lLl.LL.lLl...",
          "....lLlLLlLl....",
          ".....lLLLLl.....",
          "...ll.LLLL.ll...",
          "..lLLlLLLLlLLl..",
          "...llLLLLLLll...",
          "......LLLL......",
          ".......LL.......",
          "................",
          "................")
WITHERED = ("................",
            "................",
            "................",
            "................",
            "................",
            "....w...........",
            "...wW.....ww....",
            "....WW...wWw....",
            "......W.W.......",
            "..ww...WW..w....",
            ".wWWW..W..wWw...",
            "....WWWWWWW.....",
            "......WW........",
            ".......W........",
            "................",
            "................")
RIPE = {
    "lettuce": ("................",
                "................",
                "................",
                "................",
                ".....llllll.....",
                "...llLlffLlll...",
                "..llLffffffLll..",
                "..lLffFffFffLl..",
                ".llffFffffFffll.",
                ".lLfffFFFFfffLl.",
                ".llLffffffffLll.",
                "..llLLffffLLll..",
                "...lllLLLLlll...",
                ".....llllll.....",
                "................",
                "................"),
    "carrot": ("................",
               ".....l.l..l.....",
               "....lLl.lLl.....",
               ".....lLlLl.l....",
               "...l..LLL.lLl...",
               "..lLl.LLLlLl....",
               "...lLlLLLLl.....",
               ".....FffffF.....",
               ".....ffffff.....",
               ".....FFffff.....",
               "......ffff......",
               "......ffFF......",
               ".......ff.......",
               ".......ff.......",
               "................",
               "................"),
    "tomato": ("................",
               ".......LL.......",
               "...ll..LL..ll...",
               "..lLLl.LL.lLLl..",
               "....lLLLLLLl....",
               "...FFfLLLLFFf...",
               "..FffffLLFffff..",
               "..ffffflLfffff..",
               "...fff.LL.fff...",
               ".....l.LLFFf....",
               "...FFfLLFffff...",
               "..FffffLfffff...",
               "..fffffL.fff....",
               "...fff.LL.......",
               "................",
               "................"),
    "pumpkin": ("................",
                "................",
                ".......LL.......",
                ".......LLl......",
                "......LLl.......",
                "...FFffFFffFF...",
                "..FfffFffFfffF..",
                ".FfffFffffFfffF.",
                ".fffffFfffFffff.",
                ".fffffFfffFffff.",
                ".ffffFffffFffff.",
                ".fffffFffFfffff.",
                "..ffffFffFffff..",
                "...ffffffffff...",
                "................",
                "................"),
    "basil": ("................",
              "................",
              "......FffF......",
              ".....FffffF.....",
              "..FF..FLLF..FF..",
              ".FfffF.LL.FfffF.",
              ".FffffFLLFffffF.",
              "..FFFLLLLLLFFF..",
              "...FF..LL..FF...",
              "..FfffFLLFfffF..",
              "..FffffLLffffF..",
              "...FFFLLLLFFF...",
              ".......LL.......",
              ".......LL.......",
              "................",
              "................"),
}
# A mark of interrogation: a plant whose mod is not there
UNKNOWN = ("................",
           "................",
           ".....wwwwww.....",
           "....wwWWWWww....",
           "....wW....ww....",
           "..........ww....",
           ".........wwW....",
           "........wwW.....",
           ".......wwW......",
           ".......ww.......",
           ".......WW.......",
           "................",
           ".......ww.......",
           ".......WW.......",
           "................",
           "................")
FRUITS = {
    # The light color of the fruit, then the dark one
    "lettuce": ((168, 214, 96), (124, 178, 70)),
    "carrot": ((240, 140, 44), (204, 104, 30)),
    "tomato": ((224, 62, 52), (250, 120, 98)),
    "pumpkin": ((232, 128, 32), (188, 92, 22)),
    "basil": ((58, 150, 92), (34, 104, 70)),
}
CONTRAST_FRUITS = {
    "lettuce": ((214, 255, 92), (150, 220, 40)),
    "carrot": ((255, 170, 30), (255, 214, 120)),
    "tomato": ((255, 70, 70), (255, 170, 170)),
    "pumpkin": ((255, 220, 60), (230, 160, 20)),
    "basil": ((60, 230, 190), (20, 170, 150)),
}
NORMAL = {"earth": (94, 66, 46), "furrow": (78, 54, 38), "edge": (62, 44, 32), "l": (112, 176, 76),
          "L": (72, 132, 58), "w": (150, 128, 92), "W": (112, 92, 66)}
CONTRAST = {"earth": (34, 28, 26), "furrow": (24, 20, 18), "edge": (90, 84, 80), "l": (150, 240, 110),
            "L": (70, 190, 90), "w": (214, 214, 214), "W": (150, 150, 150)}


def earth(colors):
    def pixel(x, y):
        if x in (0, TILE - 1) or y in (0, TILE - 1):
            return colors["edge"] + (255,)
        return colors["furrow" if y % 4 == 3 else "earth"] + (255,)
    return [[pixel(x, y) for x in range(TILE)] for y in range(TILE)]


def plant(rows, colors, fruit=None):
    letters = dict(colors)
    if fruit is not None:
        letters["f"], letters["F"] = fruit
    return [[(0, 0, 0, 0) if letter == "." else letters[letter] + (255,) for letter in row] for row in rows]


def frame():
    return [[(255, 255, 255, 255 if min(x, y, TILE - 1 - x, TILE - 1 - y) < 2 else 0) for x in range(TILE)]
            for y in range(TILE)]


def tiles(colors, fruits):
    yield earth(colors)
    yield plant(SPROUT, colors)
    # The leaves are the same: the color of the fruit tells the seed from the start
    for name in RIPE:
        light, dark = fruits[name]
        yield plant(LEAVES, {"l": tuple((a + b) // 2 for a, b in zip(colors["l"], light)), "L": colors["L"]})
    for name, rows in RIPE.items():
        yield plant(rows, colors, fruits[name])
    yield plant(WITHERED, colors)
    yield plant(UNKNOWN, colors)
    yield frame()


def image():
    rows = []
    for colors, fruits in ((NORMAL, FRUITS), (CONTRAST, CONTRAST_FRUITS)):
        line = list(tiles(colors, fruits))
        rows += [[pixel for tile in line for pixel in tile[y]] for y in range(TILE)]
    return rows


def main():
    rows = image()
    write_png(FILE, len(rows[0]), len(rows), rows)


if __name__ == "__main__":
    main()

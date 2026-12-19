# Units of the world

Your game counts its world in units: a tile, a meter, whatever suits it. Your images, texts and SVG drawings are made
in pixels. The engine converts each size given in pixels into units by a number of *pixels per unit*, so that you
place things in tiles and still draw them pixel for pixel, and so that an image drawn at a higher resolution (the HD
version of a mod) keeps the size of the original.

## The pixels per unit of the project

[[example:WorldUnits#config]]

[[api:EngineConfig#setPixelsPerUnit|setPixelsPerUnit]] gives the default of the project: each `camera2D()` of a
scene starts with it, and so does each world of the [arcade physics](arcade-physics.md). A camera takes its own with
[[api:Camera2D#setPixelsPerUnit|Camera2D.setPixelsPerUnit]]. The camera of the screen (`screenCamera2D()`), used by
the interface and the texts fixed on the screen, stays at 1 pixel per unit: its sizes are pixels.

## Images

A size given in pixels of an image is divided by the pixels per unit of its texture, when `textures.json` declares
them, else by those of the camera of the renderer:

[[example:units/textures/textures.json]]

[[example:WorldUnits#images]]

`emblem` declares nothing: under a camera of 16 pixels per unit, one pixel of the image is one pixel of the virtual
screen at zoom 1. `emblemHD` is the same picture drawn in 64 pixels and declares 32 pixels per unit: it has the same
size, with twice the detail. The texture is the only place that decides: a value of 0 or less is ignored with a
warning, and nothing overrides it by renderer.

This holds for [[api:Shape2DRenderer#setSizePix|setSizePix]] and
[[api:Shape2DRenderer#setSizeToTexture|setSizeToTexture]] (computed when you call them), for the frames and the hot
point of an [[api:Animation2DRenderer]] (the texture of its animation) and for the tiles of a
[[api:TileMapRenderer]] (read again at each frame). The tiles of a map share one value, the one of the texture of its
first tile set: give all its tile sets the same, a different one is reported.

## Texts

[[example:WorldUnits#text]]

[[api:Text#setFontSize|setFontSize]] is in pixels of font, divided by the pixels per unit of the camera of the text,
like an image: the same size reads the same in the world and on the screen. The box of the text
([[api:Text#size|size]]), its padding and its widest line ([[api:Text#setMaxWidth|setMaxWidth]]) stay in units, the
units of its camera. When the pixels per unit of the camera change, the text is laid out again at its next draw.

## SVG drawings

An [[api:SVGRenderer]] has the size of its document (its pixels at 96 dpi) divided by the pixels per unit of its
camera, until you give it a size with [[api:SVGRenderer#setSize|setSize]], in units. The guide
[SVG drawings](svg-drawings.md) shows the rest.

## Maps

A map gives the positions and sizes of its objects and of the zones of its tiles in pixels of its grid. The custom
property `pixelsPerUnit` of the map, written in Tiled, says how many make a unit; without it, the value of the
project. [[api:TileMap#pixelsPerUnit|TileMap.pixelsPerUnit]] reads it, and
[[api:MapObject#boxInUnits(TileMap,Vector4f)|boxInUnits(map, out)]] converts the box of an object. For the
[arcade physics](arcade-physics.md), [[api:TileMapArcadeGrid#CellSizeOf|TileMapArcadeGrid.CellSizeOf]] gives the size
of a cell that keeps the tiles of the map at their size in units: a map of tiles of 32 pixels at 32 pixels per unit
and a map of tiles of 16 at 16 give the same cells.

The tiles are drawn by the pixels per unit of their texture, the objects placed by those of the map: declare the same
value in both places (or in neither). When they differ, the tiles would not lie on the grid of the objects, and the
engine reports it with a warning when the map loads.

## Check it in the game

| Command | Gives |
|---|---|
| `?camera main2D` | `ppu`: the pixels per unit of the camera |
| `?resources TextureData emblemHD` | `details.pixelsPerUnit` when the texture declares them |
| `?map info <map>` | the pixels per unit of the map and of each tile set |

## See also

- [Pixel-perfect display](pixel-perfect-display.md): the virtual size, the whole factor, the view on the pixel.
- [Tiled maps](tiled-maps.md): read the rooms drawn in Tiled.
- [Arcade physics](arcade-physics.md): bodies in the same units.

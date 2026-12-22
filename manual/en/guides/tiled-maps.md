# Tiled maps

[Tiled](https://www.mapeditor.org/) draws the rooms of your game: layers of tiles, objects placed on them, properties
written in the editor. The engine reads its JSON files as they are saved, maps (`.tmj`), tile sets (`.tsj`), object
templates (`.tj`) and project (`.tiled-project`), into its own model of maps: the same [[api:TileMap]] whatever the
editor, so that drawing, physics and your code never depend on Tiled.

!!! note "Experimental"
    The packages `resources.map` and `resources.map.tiled` are experimental: their API may still change.

## Read the files of Tiled

The plugin of your game registers the loaders of the maps and the tile sets, then the readers of Tiled:

[[example:TiledRoom#plugin]]

[[api:Tiled#register|Tiled.register]] adds a reader for each extension of Tiled: a map saved as `room.tmj` is then a
[[api:TileMap]] named `room`, loaded like any resource, drawn by a [[api:SlicedTileMapRenderer]]:

[[example:TiledRoom#load]]

A file of Tiled names the others by a path relative to itself (`"image": "../textures/tiles/room.png"`,
`"source": "room.tsj"`). The engine finds them by that path in the sources of resources, so the folders you use in
Tiled stay valid in the game, and in a mod that replaces one of them. The image of a tile set is a texture of the
game: declare it in `textures.json`, with `"qualityType": "pixelart"` for pixel art. A map, a tile set and a texture
are named by their file name without extension: two files with the same name in different folders collide, so give
them distinct names.

The reader refuses what the engine cannot draw: a map that is not orthogonal, an infinite map, data compressed by
zstd, a tile number that no tile set holds. A refused map fails to load with a message that names the file and the
cause. Save your maps in the JSON format, with the CSV or base64 encoding (zlib and gzip are read).

## Layers and slices

The layers of the map keep their order: [[api:TileMap#layers()|layers()]] lists the tile layers ([[api:TileLayer]])
and the object layers ([[api:ObjectLayer]]) from the back to the front; the groups of Tiled are flattened, their
visibility applied to their layers. The tiles keep their flips and rotations.

Your sprites go between the layers: the player walks in front of the background and behind the grass. The engine
cuts the tile layers into *slices*: the consecutive tile layers between two object layers. Draw each slice, and your
sprites after the slice of their object layer:

[[example:TiledRoom#display]]

Here the layer `Ground` is slice 0, the object layer `Objects` follows it, and the layer `Front` is slice 1: the player
is drawn under `Front`. [[api:TileMap#slices()|slices()]] gives each [[api:TileMapSlice]] with its first and last
layer, so the code finds where an object layer stands without knowing the map. A hidden tile layer is not drawn.

The animations of the tiles made in Tiled play on the map, flipped or rotated like the tile.

## Objects and properties

An object layer holds [[api:MapObject]]s: a name, a class (the *Class* of Tiled), a shape (rectangle, ellipse, point,
polygon, polyline, tile), a position in pixels and its properties. Find them by their name or class:

[[example:TiledRoom#objects]]

A tile object (a crate placed as a tile) has its top-left corner as position, like the other shapes, whatever the
*Object Alignment* of its tile set, and keeps its tile
([[api:MapObject#tileSet()|tileSet()]], [[api:MapObject#tileId()|tileId()]]) to draw it.

[[api:MapProperties]] holds the properties of the map, of a layer, of an object or of a tile, read by
[[api:MapProperties#getBool|getBool]], [[api:MapProperties#getInt|getInt]],
[[api:MapProperties#getFloat|getFloat]] and [[api:MapProperties#getString|getString]] with a default value.

A property of type list (Tiled 1.12) is a [[api:MapPropertyList]] ([[api:MapProperties#getList|getList]]): values
without names, of any type, read by index with the same getters and a default for an index out of the list. Its
elements may be classes of the project, completed by their defaults, or lists. A list of objects only links the
entities of its objects ([Entities](entities.md#signals)).

The set of animations of the tile set of each tile object is loaded with the map, so that its entity can be drawn by
its tile ([Animations](animations.md#a-tile-set-of-tiled)).

## Project, classes and templates

Tiled writes in a file only the values that differ from their class: a property left at its default is absent. Give
the projects of your game to [[api:Tiled#register|Tiled.register]], and the reader completes each element with the
values of its class:

[[example:room.tiled-project]]

With this project, every tile of class `Block` has `Solid` true, even if the tile set does not write it. Several
projects are merged in their order, a later one wins: a mod adds its own classes. Enums are read as their values,
written as strings or numbers. An object made from a template (`.tj`) takes the template's values, then its own.

## Collisions from the tiles

The arcade physics reads its grid from the tile layers: [[api:TileMapArcadeGrid#ofTileRule|ofTileRule]] gives each
cell the kind your rule chooses from the properties of its tile:

[[example:TiledRoom#rule]]

[[example:TiledRoom#grid]]

The zones drawn on a tile in the collision editor of Tiled are its boxes: a half tile blocks only its lower half, a
plank a few pixels thick is a thin one-way platform. A tile without zone blocks its whole cell. An ellipse or a polygon
blocks by its bounding box, with a warning; a rotated zone is ignored. With several layers, the first layer whose cell
holds a tile gives the kind. The size of a cell is in pixels of the physics world: when the map and the world do not
have the same pixels per unit, [[api:TileMapArcadeGrid#CellSizeOf|CellSizeOf]] gives it (see
[Units of the world](world-units.md)). See [Arcade physics](arcade-physics.md) for the bodies that move on this grid.

## Check a map in the game

In debug mode, the command `map` shows what the engine read:

| Command | Effect |
|---|---|
| `map info room` | size, layers in their order and their kind, slices, tile sets, objects |
| `map objects room --layer 2` | each object of a layer: id, name, class, shape, position |
| `map tile room 4 6` | the tile of each layer at a cell, its properties and zones |

## Not read yet

Image layers and text objects are skipped with a warning. The opacity, the offset, the tint and the parallax of a
layer are kept in the model but not drawn. Infinite maps and the isometric or hexagonal orientations are not
read. The worlds (`.world`) are read: see [Worlds of maps](map-world.md).

## See also

- [Arcade physics](arcade-physics.md): the bodies that move on the grid of the tiles.
- [Pixel-perfect display](pixel-perfect-display.md): the virtual resolution and the pixels per unit of a tile game.
- [Follow camera](follow-camera.md): a camera bounded to the room.
- [Worlds of maps](map-world.md): the rooms placed side by side, the next one loaded in advance.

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

The layers of the map keep their order: [[api:TileMap#layers()|layers()]] lists the tile layers ([[api:TileLayer]]),
the object layers ([[api:ObjectLayer]]) and the image layers ([[api:ImageLayer]]) from the back to the front; the
groups of Tiled are flattened, their visibility, opacity, tint, offset and parallax applied to their layers. The tiles
keep their flips and rotations.

Your sprites go between the layers: the player walks in front of the background and behind the grass. The engine
cuts the map into *slices*: the consecutive tile layers between two object layers. Draw each slice, and your sprites
after the slice of their object layer:

[[example:TiledRoom#display]]

Here the layer `Ground` is slice 0, the object layer `Objects` follows it, and the layer `Front` is slice 1: the player
is drawn under `Front`. [[api:TileMap#slices()|slices()]] gives each [[api:TileMapSlice]] with its first and last
layer, so the code finds where an object layer stands without knowing the map. A hidden layer is not drawn.

A slice is drawn in one go, so its layers look the same: a layer whose opacity, tint, offset, parallax or light
reception differs from the one below it starts a new slice, and an image layer is a slice of its own. The numbers of
the slices then change when you set such an attribute in Tiled: find a slice by the name of its layer rather than by a
number written in the code.

[[example:ParallaxRoom#slice]]

The animations of the tiles made in Tiled play on the map, flipped or rotated like the tile.

## Backgrounds and foregrounds

[[api:SlicedTileMapRenderer]] draws each layer as the editor shows it: its opacity, its tint, its offset and its
parallax. A room with a sky, hills and a wall in front needs no more code than a room without:

[[example:ParallaxRoom#display]]

The *Parallax Factor* of a layer says how fast it scrolls when the camera moves: 1 as fast as the room, 0.5 half as
fast, 0 stays fixed on the screen, more than 1 passes faster than the room, for a foreground. The layer is where Tiled
shows it when the center of the view is on the *Parallax Origin* of the map (its properties; the top left corner by
default): set the origin where the camera starts, and the background you see in the editor is the one the player sees
first. The origin follows the position of the map, so rooms placed side by side keep each their own background. With a
camera that rounds its view to the pixel ([Pixel-perfect display](pixel-perfect-display.md)), a layer in parallax is
placed on whole pixels of the screen too, and does not shake while the camera moves.

An image layer draws a texture of the game: declare its image in `textures.json`, like the one of a tile set (an image
not declared is left out, with a warning). *Repeat X* and *Repeat Y* fill the view with copies, wherever the camera
goes. Its pixels are those of the map: an image as high as the room covers it.

### Fade a layer in the game

[[api:SlicedTileMapRenderer#setOpacity|setOpacity]] and [[api:SlicedTileMapRenderer#setTint|setTint]] change one slice
in the game, multiplied by the opacity and the tint of Tiled. Here the wall in front fades while the player is behind
it:

[[example:ParallaxRoom#fade]]

The opacity applies to each layer of the slice, not to the slice as a whole: where two layers overlap, the one below
shows through. To open a hole around the player instead, see [Cutout zones](cutout-zones.md).

### The light on a layer

In a scene with a [2D lighting](lighting-2d.md#what-receives-the-light), the property `LightReception` of a layer, a
string, says what it receives: `FULL`, `AMBIENT`, `NONE` or `INHERIT`, the names of [[api:ELightReception2D]]. Give
`AMBIENT` to a background in parallax: the light of a torch would slide over it, since it does not move with the room.
[[api:SlicedTileMapRenderer#setLightReception(int,ELightReception2D)|setLightReception(slice, reception)]] wins over
the property.

### What these attributes do not change

- **The collisions**: the grid of the physics reads the tiles where they are in the map, and warns when its layer has
  an offset or a parallax. Keep the solid tiles in a layer without them.
- **The objects**: the attributes of an object layer are kept ([[api:MapLayer#opacity()|opacity()]],
  [[api:MapLayer#parallaxX()|parallaxX()]]…) with a warning, but your game draws the objects: apply them there if you
  need them.
- **The renderers by category**: [[api:LayersTileMapRenderer]] and [[api:TileMapRenderer]] draw several layers at once,
  without these attributes, and say so once.

## Objects and properties

An object layer holds [[api:MapObject]]s: a name, a class (the *Class* of Tiled), a shape (rectangle, ellipse, point,
polygon, polyline, tile), a position in pixels and its properties. Find them by their name or class:

[[example:TiledRoom#objects]]

A tile object (a crate placed as a tile) has its top-left corner as position, like the other shapes, whatever the
*Object Alignment* of its tile set, and keeps its tile
([[api:MapObject#tileSet()|tileSet()]], [[api:MapObject#tileId()|tileId()]]) to draw it. [[api:MapObject#tileShapes|tileShapes(tile)]] gives the collision
boxes drawn on a tile of that set, at the size and with the flips of the object.

[[api:MapProperties]] holds the properties of the map, of a layer, of an object or of a tile, read by
[[api:MapProperties#getBool|getBool]], [[api:MapProperties#getInt|getInt]],
[[api:MapProperties#getFloat|getFloat]] and [[api:MapProperties#getString|getString]] with a default value.

A property of type list (Tiled 1.12) is a [[api:MapPropertyList]] ([[api:MapProperties#getList|getList]]): values
without names, of any type, read by index with the same getters and a default for an index out of the list. Its
elements may be classes of the project, completed by their defaults, or lists. A list of objects only links the
entities of its objects ([Entities](entities.md#signals)).

The set of animations of the tile set of each tile object is loaded with the map, so that its entity can be drawn by
its tile ([Animations](animations.md#a-tile-set-of-tiled)).

### Sounds in the map

A waterfall, a fire or a crowd that is only heard needs no code: draw an object where the sound comes from, and register
[[api:MapSoundFactory]] under the class of your choice:

[[example:MillSounds#plugin]]

A point is heard from this point. A rectangle is heard from its whole box: at its full volume and in the center when you
are inside, from its nearest side when you are outside, so one object is enough for a long river. The sound is loaded with
the map and stops in a short fade when its room is removed. Its properties:

| Property | Type | What it sets |
|---|---|---|
| `Sound` | string | the name of the sound, required |
| `Volume`, `Pitch` | float | 1 by default, as recorded |
| `Loop` | bool | `true` by default: a source of a map lasts |
| `AutoPlay` | bool | starts with the map; by default, a loop does |
| `Range` | float | the distance from which it is no longer heard, in units: the width of the view by default * |
| `FullVolumeRadius` | float | the distance up to which it keeps its whole volume, in units, 0 by default * |
| `Node` | string | its node of the gain tree: `sfx` when your project has it, its root else * |
| `Priority` | string | `low`, `normal`, `high` or `always`: which sound is heard when there are too many, `normal` by default * |

\* When the sound has a description (a `.sound` file) that gives this value, it is the default one.

An unknown property or a wrong value is a warning, and its default is kept. An ellipse or a polygon is heard from the box
around it. A rotation is ignored, with a warning: the box is the one before the object was turned, so draw a river that
goes down as a tall rectangle, not as a wide one turned. The entity has the name of its object: `world.find("waterfall")` gives it, and
its [[api:SoundComponent]] changes the sound while the game runs. A sound that reacts (a machine switched by a lever)
belongs to a script: see [Entity scripts](entity-scripts.md#the-sounds-of-an-entity).

### Particles in the map

A mist, dust, steam that fills a place needs no code either: draw a rectangle, and register [[api:MapParticlesFactory]]
under the class of your choice:

[[example:MarshCrossing#plugin]]

The particles are born all over the rectangle, as dense whatever its size: the effect is written for one square unit
([Particles](particles.md#fill-an-area)). It is loaded with the map. Its properties:

| Property | Type | What it sets |
|---|---|---|
| `Particles` | string | the name of the effect, required |
| `Rate` | float | how likely a birth is at each moment: multiplies the rates of the effect, 1 by default; 0.5 for a mist half as dense, 0 for none |
| `Fill` | bool | `true` by default; `false` plays the effect in its own shape, at the middle of the object |

A point plays the effect in its own shape. An ellipse or a polygon fills the box around it, and a rotation is ignored,
both with a warning. `world.find("lake fog")` gives the entity of an object, and its [[api:ParticleComponent]] changes it while
the game runs.

## Project, classes and templates

Tiled writes in a file only the values that differ from their class: a property left at its default is absent. Give
the projects of your game to [[api:Tiled#register|Tiled.register]], and the reader completes each element with the
values of its class:

[[example:room.tiled-project]]

With this project, every tile of class `Block` has `Solid` true, even if the tile set does not write it. Several
projects are merged in their order, a later one wins: a mod adds its own classes. Enums are read as their values,
written as strings or numbers. An object made from a template (`.tj`) takes the template's values, then its own.

## Changing tiles

The [[api:TileMap]] is a resource, shared by all those who read it: it never changes. The tiles your game changes are
in a [[api:TileMapInstance]], the map in play, which every reader of tiles takes: the renderers, the grids of the physics
and of the lights.

[[example:DugGround#change]]

The collisions and the lights see the change at once, the drawing at its next `update()`. A tile is a number, its
*type*: [[api:TileMap#tileType|tileType(tileset, tile, orientation)]] gives the one of a tile of your tile sets, `-1`
empties the cell. Ask for the type when you need it rather than keeping it: it moves when a tile set is added to the map.
The tile set must be drawn by a tile layer of the map; two tile sets written in one map need two names. To put back the tile of the file, set the type that
[[api:TileMap#getTileType|map().getTileType]] gives.

`new TileMapInstance(map)` forgets its changes with it, which suits a menu or a level played again from its start. The
one of [[api:EntityWorld#instance(TileMap)|EntityWorld.instance]] keeps them in the save:
[Tiles kept in the save](entities.md#tiles-kept-in-the-save). A map saved again in Tiled while the game runs keeps the
changes, which win over the tiles of the file.

A tile changed costs next to nothing, even in a large map: the renderer writes that tile alone. Some changes rebuild the
layers of its renderer, a hitch of a few tens of milliseconds in a very large map: the first empty cell filled in a
layer, an animated tile added or removed, the changes of the map forgotten, thousands of tiles changed in one tick. Two
instances that share the changes of one map (the same room placed twice) rebuild at each tile changed: keep that for
small maps.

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
| `map info room` | size, layers in their order and their kind, slices and their attributes, tile sets, objects |
| `map objects room --layer 2` | each object of a layer: id, name, class, shape, position |
| `map tile room 4 6` | the tile of each layer at a cell, its properties and zones, the one changed in play |
| `map changes room` | how many tiles the game changed, by layer; `--reset` forgets them |

## Not read yet

Text objects are skipped with a warning, like the *Transparent Color* of an image (use the alpha of the image). The
blend mode of a layer is not read. Infinite maps and the isometric or hexagonal orientations are not read either. The
worlds (`.world`) are read: see [Worlds of maps](map-world.md).

## See also

- [Arcade physics](arcade-physics.md): the bodies that move on the grid of the tiles.
- [Pixel-perfect display](pixel-perfect-display.md): the virtual resolution and the pixels per unit of a tile game.
- [Follow camera](follow-camera.md): a camera bounded to the room.
- [Entity scripts](entity-scripts.md): the behavior of the objects, in Lua.
- [Worlds of maps](map-world.md): the rooms placed side by side, the next one loaded in advance.
- [Sounds](sounds.md#place-a-sound): how a placed sound is heard, and what happens to the ones that are far.

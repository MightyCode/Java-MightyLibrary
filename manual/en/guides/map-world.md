# Worlds of maps

A game of rooms needs the room the player is in, and the next one ready when they pass the door: loading every room at
the start does not scale to dozens of rooms, and loading a room when the player enters it makes them wait. A *world*
places the maps side by side; the engine reads it into a [[api:MapWorld]], keeps the current room and its neighbours
loaded with a [[api:MapWorldPreloader]], and [[api:ScreenFade2D]] hides the change of room behind a fade.

!!! note "Experimental"
    [[api:MapWorld]], [[api:MapWorldPreloader]] and the package `scenes.transition` are experimental: their API may
    still change.

## Place the rooms in a world

In Tiled, a world (`.world`, menu *World*) places maps by their rectangle, in pixels. [[api:Tiled#register|Tiled.register]]
adds its reader: a file `rooms.world` is then a [[api:MapWorld]] named `rooms`. Its maps are the [[api:TileMap]]
resources of the files it names, relative to the world, like any file of Tiled:

```json
{
    "maps": [
        { "fileName": "west.tmj", "x": 0, "y": 0, "width": 320, "height": 128 },
        { "fileName": "east.tmj", "x": 320, "y": 0, "width": 320, "height": 128 }
    ],
    "type": "world"
}
```

The *patterns* of a world are read too: a regular expression on the names of the map files of the folder of the world,
its two groups the column and the row of a map. A map that is not a tile map of the game, or a pattern that is not a
valid expression with two groups, is left out with a warning.

The world names its maps only: reading it loads none of them. Its queries work on the rectangles:
[[api:MapWorld#mapAt|mapAt]] gives the map at a point of the world (the left and top edges are inside it), and
[[api:MapWorld#neighbours|neighbours]] the maps that face a map along an edge, within a margin in pixels, up to a depth.
Two maps that share only a corner are not neighbours: the player cannot walk from one to the other.

The positions are yours to use. A game whose rooms stand side by side on screen spawns each map at its offset; a game
that draws one room at a time keeps every room at (0, 0) and uses the world only to know which rooms come next.

## Keep the next rooms loaded

[[example:MapWorldRooms#preloader]]

The preloader holds the current map now and loads its neighbours after everything the game wants now, like a
preloaded batch: they never slow down the room you are in. Give it the current room at each
room the player enters, with [[api:MapWorldPreloader#setCurrent|setCurrent]]; it finds the neighbours in the world,
within [[api:MapWorldPreloader#setMargin|setMargin]] pixels (0 by default, touching rooms only) and up to
[[api:MapWorldPreloader#setDepth|setDepth]] steps (1 by default).

A room is released only once it is more than the depth plus one step away: going back and forth through a door loads
nothing again. Create the preloader in `init`, before the loading of the scene, so that the loading screen waits for
the first room; close it in `release`. Call [[api:MapWorldPreloader#update|update]] each tick: it follows a world loaded
later, or saved again in Tiled while the game runs.

The preloader holds its maps under its owner name in the resources, through
[[api:Resources#reference|reference]] and [[api:Resources#preload|preload]]: use them yourself to hold any resource
one by one, beside the batches of your scenes, and [[api:Resources#release|release]] or
[[api:Resources#releaseAll|releaseAll]] to give it back.

## Fade between the rooms

[[example:MapWorldRooms#fade]]

[[api:ScreenFade2D#play|play]] fades to the color, runs its action once, at the tick the screen is covered, then fades
back. Change the room in that action: the player never sees the old room vanish nor the new one appear. While
[[api:ScreenFade2D#holdWhile|holdWhile]] is true the screen stays covered: wait there for the map of the new room, which
the preloader has usually loaded already. Enter the room only once its map is loaded and what it
draws is on the GPU: if your room is made from its map
when entered, keep the change pending until [[api:MapWorldPreloader#isReady|isReady]].

The fade draws a rectangle of the whole virtual screen on the screen camera, where you call
[[api:ScreenFade2D#draw|draw]]: after the room to cover it, before your interface to keep the interface visible. It
follows the real time of the engine: it goes on while the game is paused, and you decide whether the game runs under
it. Its curve and color are yours: [[api:ScreenFade2D#setCurve|setCurve]], [[api:ScreenFade2D#setColor|setColor]].

## Check a world in the game

| Command | Effect |
|---|---|
| `map world rooms` | the maps of the world and their rectangle |
| `map world rooms west` | the neighbours of a map, their depth and their loading state |
| `map world rooms west 16 2` | the same within 16 pixels, up to 2 steps |
| `resources TileMap east` | the state of a map and who holds it (`owner:…`, `preload:owner:…`) |

## See also

- [Tiled maps](tiled-maps.md): the maps a world places.
- [Follow camera](follow-camera.md): a camera bounded to the room, snapped to the player in a new room.
- [Entities](entities.md): the things of each room, made when the player enters it.

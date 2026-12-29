# Entities

A game is full of things that live a while, react to each other and come back as you left them: a lever, a door, an
enemy, a box you carry. [[api:EntityWorld]] holds them. It updates and draws your [[api:Entity]] objects, finds them
by name, type or place, makes them from the objects of a Tiled map, lets them talk by signals, and remembers what they
must keep from one visit of a room to the next.

!!! note "Experimental"
    The package `entities` is experimental: its API may still change.

## Make an entity from a Tiled object

An entity is a class of yours that extends [[api:Entity]]: a box in world units (`x`, `y`, `width`, `height`), a name,
a layer, and hooks you override when you need them (`update`, `draw`, `onSignal`…). There is no component system to
learn: a list of entities, each with plain Java fields, and small [[api:EntityComponent]] objects when a behavior is
shared (a body of the physics, a sprite).

[[example:LeverRoom#entities]]

Tiled draws the room; the plugin of your game says which class of Tiled object becomes which entity:

[[example:LeverRoom#plugin]]

[[api:EngineRegistry#entities|registry.entities()]] maps the *class* of an object (the one you give it in Tiled, from
the classes of your project) to a factory. The plugin of a mod can add its own classes, or replace one of yours. The
factory receives the object and an [[api:EntitySpawnContext]]: `place` gives the entity the box of the object, in
units, so a tile of 16 pixels at 16 pixels per unit is one unit.

[[example:LeverRoom#world]]

[[api:EntityWorld#instance(TileMap)|instance]] gives the map in play, its tiles as the game has changed them
([below](#tiles-kept-in-the-save)). [[api:EntityWorld#spawnMap(TileMapInstance,float,float)|spawnMap]] makes one
entity per object that has a factory, in a group you can remove later ([[api:EntityWorld#removeGroup|removeGroup]]); the objects without a factory stay data of the map.
The group takes an offset, so two maps can sit side by side. The *links* of the map (a property of type object: the
`target` of the lever) are resolved before `onAwake`, so `link("target")` already gives the door there.

## A tick

[[api:EntityWorld#update()|update()]] is called once per tick by your scene, after the physics: it follows the time of
the game, and calls nothing while the game is paused ([The time of the game](game-time.md)).
[[api:EntityWorld#update(float)|update(seconds)]] runs a tick of your own duration whatever the clock (a test, a
world you step yourself, as here). A tick:

1. every entity and its components are updated, in their order of addition;
2. the additions and removals asked during the pass are applied (`onAdded` for all, then `onAwake` for all): an entity
   can add or remove entities, even itself, without disturbing the loop;
3. the hits of the [combat](combat.md) are resolved, when the world has boxes;
4. the queued signals are delivered, then the changes they caused are applied again.

An entity that throws is reported as an ERROR and removed; the rest of the world goes on.

## Find, and only near

[[api:EntityWorld#find(String)|find]] by name or identifier, [[api:EntityWorld#first|first]] and
[[api:EntityWorld#all|all]] by type, [[api:EntityWorld#findIn|findIn]] in a
rectangle: the lists are indexed, so a query allocates nothing and costs by what is near, not by the size of the world.
Give [[api:EntityWorld#followCamera|followCamera]] a margin and only the entities in view are updated: a level of a
thousand entities costs what you see. An entity that must always run (a boss in another room) is
[[api:Entity#setAlwaysActive|always active]].

## Signals

An entity never calls another one. It *emits* a signal along the links of its map
([[api:Entity#emit|emit]], [[api:Entity#send|send("target", …)]]) or *publishes* it on a topic of the bus
([[api:EntitySignals#publish(String,Object,Entity)|publish]]), and its receivers get it in
[[api:Entity#onSignal|onSignal]] after the update, in the order it was sent.

[[example:LeverRoom#signal]]

A property of type list whose elements are all objects links each of their entities under its name, in the order of
the list: a lever with a list `Doors` opens every door of it. [[api:Entity#link|link]] gives the first entity still
in the world, [[api:Entity#links|links(name, out)]] all of them, and [[api:Entity#send|send]] reaches each of them.
[[api:Entity#mapObject|mapObject()]] gives the object an entity was made from, its class, properties and tile.

Why queued: the order of the updates no longer matters (the door sees the lever the same way whoever is first), a
signal never reenters the sender, and a loop of signals is bounded: after a few rounds in one tick the engine stops it
and warns, naming the entities that keep sending. A pressure plate that opens a gate publishes on a topic; the gate,
which subscribes to it, does not know the plate.

## What the world remembers

`state()` of an entity is a small bag of typed values (boolean, integer, float, text) the world keeps by the identifier
of the object (map and number), not by the life of the entity object: the room left is taken out of the world, the room
entered is made again from its map, and the lever finds its position in `onAwake`.
[[api:Entity#removeForGood|removeForGood]] marks an object that must not come back (a gem taken): `spawnMap` skips it.
An enemy that keeps nothing is made again at each entry.

These states are part of a [[api:GameSave]], the whole of what one game keeps: `setStates(save.states())` gives them to
the world before its first room. What belongs to the whole game, such as a gem counter, goes in the section of your
game, `save.section("mygame").values()`: the same typed values, under the namespace of your plugin.
A list or an inventory is a [[api:SavedObject]], a Java object declared with `registry.saves().object(...)` and read by
`save.get(...)`; when a later version of your game changes what it keeps, `version(2)` and `upgrade(1, ...)` convert the
saves of the players.

[[example:LeverRoom#save]]

[[api:GameSaves]], given by `engine().saves()`, keeps the slots of the player and the save played. A write is made on a
worker, and the version before stays next to it: a file damaged by a crash gives back that version instead of an empty
game. A slot the engine can't read is never written over: `create` refuses it until you call `delete`, because only the
player can decide to lose a save. What lives only in your scene, such as the position of the player, goes in the save
from [[api:Scene#onSaving|onSaving]], called before each write. With `setWriteOnExit(true)` the save played is also
written when the game stops, but not after a failure of the game, nor when your code calls `System.exit`.

[[api:EntityStates#resetMap|resetMap(name)]] forgets what one room remembers, its tiles changed included: the key that
makes a room new again.

## Tiles kept in the save

A wall broken, a hole dug: the states keep the tiles the game changes too, next to those of the entities. The world
gives the map in play, a [[api:TileMapInstance]], after `setStates`; give the same one to the grid of the physics, to
`spawnMap` and to the renderer of the map:

[[example:DugGround#enter]]

A tile changed ([Changing tiles](tiled-maps.md#changing-tiles)) is then in the save at its next write, and the room
entered again, in this run or in another one, shows it. There is nothing to put back yourself. Only the cells that
differ from the map are written, so a large map barely touched costs a few numbers.

The save names a tile by its tile set and its place in it, and a layer by its id in Tiled. You can go on drawing the
map after a player has saved: a tile the player changed stays as the player left it, the others follow the new file. What the
map no longer has, a layer deleted or a tile set taken out, is not shown and is kept in the save. When you rename a tile
set, the conversion of the save says so: [[api:TileChanges#renameTileset|renameTileset]] on
[[api:EntityStates#tiles(String)|states().tiles(map)]].

## Carry, collide, draw

[[api:Entity#attachTo|attachTo]] makes an entity carry another one: the object held above the head follows the player at
the end of each update, at the pixel, without a physics joint. The components [[api:ArcadeBodyComponent]],
[[api:SpriteComponent]] and [[api:AnimationComponent]] link an entity to a body of the
[arcade physics](arcade-physics.md), a renderer or an animation. [[api:EntityWorld#draw()|draw()]] draws by layer, then
depth, then order of addition; with a [[api:SlicedTileMapRenderer]] the entities of an object layer are drawn between
the slices of the map, as in [Tiled maps](tiled-maps.md): `draw(slices)`.

## Follow a route

[[api:RouteComponent]] moves its entity along a [[api:Route]] (see
[Arcade physics](arcade-physics.md#a-platform-on-a-route)): an entity with a kinematic body
([[api:ArcadeBodyComponent]]) moves by its body before each step of the physics, so what stands on it rides it; any
other entity (a saw, a decor) moves in its update. The entity is put on the route when it enters its world, and starts
unless [[api:RouteComponent#setAutoStart|setAutoStart(false)]]. Its anchor is the point of the entity put on the route,
a fraction of its box ([[api:RouteComponent#setAnchor|setAnchor]], the center by default, `(0.5, 0)` for the top of a
platform), also when its body is a smaller box. A carried entity follows its carrier: its own route waits.

Tiled draws the route; [[api:MapRoutes]] reads it from a property of the object, in one of two ways: a list of objects
(points in practice: the order of the list is the route, each point may carry `Wait` and `Speed`), or an object that is
a polyline (an open route) or a polygon (a closed one). The objects pointed at need not be entities. Points are read in
units of the world, the offset of the group and the rotation of the object included.

[[example:LeverRoom#route]]

[[api:MapRoutes#configure(RouteComponent,MapProperties,String)|configure]] then applies the settings of the object over
the ones of your code, so a level designer tunes each platform in Tiled without a line of code:

| Property of the object | Effect |
|---|---|
| `Route` | the route: a list of objects, or a polyline or a polygon |
| `RouteShape` | `linear` (default) or `smooth`, read with the route |
| `RouteSpeed` / `RouteDuration` | units per second, or seconds of a whole way (pauses not counted) |
| `RouteWait` | the pause at each point that gives none, seconds |
| `RouteMode` | `pingpong`, `loop` or `once` |
| `RouteAcceleration` | units per second squared at the stops, 0 for full speed at once |
| `RouteStart` | the start point, from 1 |
| `RouteAutoStart` | false: waits for `start()` |

Another property and its prefix are yours: `MapRoutes.read(context, "Path")` reads `Path`, and `PathSpeed` sets it. A
missing object, a list of less than two points or a value not valid is a WARNING that names the object and the map. A
listener ([[api:RouteComponent#setListener|setListener]]) is told each point reached, during the update of the entity,
never in the middle of the step of the physics: it can add or remove entities. Save the state with
[[api:RouteComponent#isRunning|isRunning()]], [[api:RouteComponent#direction|direction()]] and
[[api:RouteComponent#progress|progress()]] in the state of the entity, and give it back to
[[api:RouteComponent#restore|restore]]: what is saved is the choice of your game.

## Look at it while it runs

| Command | Effect |
|---|---|
| `entities list --type Door --map room` | the entities, filtered by type, name, map or area |
| `entities info <entity>` | the box, the components (the state of a route), the script, the links, the state of one entity |
| `entities signal lever toggle` | sends a signal by hand: try a door without the lever |
| `entities state` / `entities state reset <map>` | what the world remembers |
| `entities draw on` | the boxes (active green, inactive grey), the links, the carried objects and the routes drawn |

Call [[api:EntityWorld#debugDraw|debugDraw]] in the `display` of your scene to see the drawings: there they stay on
the sprites drawn between two ticks. A world you create is
listed by the commands until it is [[api:EntityWorld#unregister|unregistered]]: do it when the scene unloads.

## See also

- [Later: actions, sequences and phases](scheduling.md#an-entity-that-acts-later): `scheduler()`, what an entity does
  later, cancelled when it is removed.
- [Tiled maps](tiled-maps.md): the rooms the entities come from.
- [Entity scripts](entity-scripts.md): an entity written in Lua, with the same hooks and signals.
- [Arcade physics](arcade-physics.md): the bodies they move with.
- [Follow camera](follow-camera.md): the camera that follows the player and only wakes what it sees.
- [The time of the game](game-time.md): `world.update()` follows a clock: nothing is called in a pause, a world can be
  paused alone.

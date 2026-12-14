# Entity scripts

A lever, a door, a trap: most things of a level are a few lines of behavior that a designer wants to change without
building the game again. A [[api:ScriptComponent]] drives an [[api:Entity]] with a Lua script. The script is a file of
your resources, the map names it, and the entity needs no Java class nor factory. Java and Lua mix freely: a script
can drive an entity made by a Java factory, and a Java entity can talk to a scripted one.

!!! note "Experimental"
    The package `entities` is experimental: its API may still change.

## A lever and a door in Lua

A script is a file under `scripts/` that returns a table: `scripts/lever.lua` is the script `lever`. The table is the
*type* of the entities of the script. The engine calls the functions it defines, and each entity gets its own table
`self`, so two levers never share their state.

[[example:lever.lua]]

[[example:door.lua]]

The lever never sees the door: it sends a signal along the link `target` of its map object, and the door receives it
in `onSignal`, after the update, as a Java entity would ([Entities](entities.md#signals)).

## The map names the script

An object whose text property `LuaScript` names a script becomes an entity with that script. Give the property to a
class of your Tiled project, and every object of that class has its script. Here the class `ScriptedLever` gives
`LuaScript = lever` and `Kind = toggle`, and one object overrides `Kind` with `once`.

[[example:LuaLevers#plugin]]

[[example:LuaLevers#world]]

The scripts named by a map are *dependencies* of the map: they are loaded before it, without being listed in a batch.
The same mechanism serves your own properties:
[[api:EngineRegistry#mapResources|registry.mapResources()]] maps the name of a property to a type of resource, and
the reader of the map loads the resource each object names.

When the class of the object also has a Java factory, `spawnMap` adds the script after the factory, unless the factory
added a [[api:ScriptComponent]] itself.

## What a script sees

| Callback | When |
|---|---|
| `init(self)` | once, when every entity of the map is in the world and its links are resolved |
| `update(self, dt)` | each tick while the entity is active; `dt` in seconds |
| `draw(self)` | each draw of the world |
| `onSignal(self, name, value, sender)` | a signal sent to the entity, through a link or the bus |
| `onRemoved(self)` | the entity leaves its world |

The engine calls only the callbacks the script defines. A script that defines no `update` costs nothing per tick.
Sending a signal from `init` is an error: the other entities of the map may not have run their own `init` yet.

On `self`:

- **its own fields**, free: `self.on = true`;
- **the methods of the engine**: `self:x()`, `self:y()`, `self:width()`, `self:height()`, `self:setPosition(x, y)`,
  `self:moveBy(dx, dy)`, `self:name()`, `self:id()`, `self:send(property, signal, value)`,
  `self:emit(signal, value)`, `self:publish(topic, value)`, `self:subscribe(topic)`, `self:unsubscribe(topic)`,
  `self:attachTo(carrier, offsetX, offsetY)`, `self:detach()`, `self:destroy()`, `self:removeForGood()`,
  `self:isAlive()`. A script cannot define a field with one of these names, nor `props` or `saved`: it is refused
  when the script is loaded (at its line for a function), and an entity cannot set them either, `rawset` included;
- **`self.props`**: the properties of the map object, read-only (a color is an integer `0xAARRGGBB`, a nested class a
  table). A property of type object gives the entity it links, read at each access, so it is `nil` once that entity
  has left the world;
- **`self.saved`**: the persistent state of the entity ([Entities](entities.md#what-the-world-remembers)). Reading
  gives the value or `nil`, writing stores it at once (booleans, integers, numbers and strings; `nil` removes it).
  Only an entity of a map has one.

The values of the signals are simple: `nil`, booleans, integers, numbers, strings and entities. An entity reaches a
script as its table, always the same one, even for a Java entity without script: the comparison
`sender == self.props.target` works. A table that is not an entity is refused where it is sent. A Java value of
another type reaches the script as `nil`, with one warning per signal name.

An entity removed from its world keeps its table, but the table is dead: `self:isAlive()` is `false`, and every other
method fails with `entity removed`. A script that stored another entity in a field sees it this way, and cannot send
it as a value. A signal sent by an entity removed before its delivery has a `nil` sender.

## Values shared by the entities of a script

A file runs once, whatever the number of its entities: its locals (`local POWER = "power"`) are shared by all of them.
Keep them for constants. The state of an entity goes in `self`, set in `init`, so that two levers stay apart.

## Call the script from the game

The game calls its own functions of a script, such as an interaction of the player, with `self` given first:

[[example:LuaLevers#call]]

[[api:ScriptComponent#function|function(name)]] is `null` when the script does not define the function, so your game
can ask any entity. An error in a function called this way is logged and leaves the script running. A callback the
game declares in the registry (`registry.scripting().callback("onInteract", ...)`) is called by
[[api:ScriptComponent#call|call(name)]], which gives `self` itself and makes no call of Lua when the script does not
define it.

## When a script fails

A script that is absent, does not compile or names a function after a method of the engine leaves its entity in the
world with the script disabled. The same happens to a callback that fails: the error is logged once, with the file and
the line of the script, the entity and its identifier, and the game goes on without calling that script again.

[[example:LuaLevers#failure]]

[[api:ScriptComponent#isDisabled|isDisabled()]] and [[api:ScriptComponent#failure|failure()]] give the state and the
message, also shown by the commands.

## Look at it while it runs

| Command | Effect |
|---|---|
| `entities list --map room` | each entity with its script, disabled ones with their reason |
| `entities info <entity>` | the same for one entity, with its links and its state |
| `lua info` | the scripted entities and the disabled ones, by script |
| `lua eval <code>` | runs a piece of Lua in the state of the scripts |

## See also

- [Entities](entities.md): the world, the signals, what a room remembers.
- [Tiled maps](tiled-maps.md): the classes of the project that give the scripts to the objects.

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

This is the shape of a whole script: `components` declares what the entity is made of (here its animation,
[below](#animate-create-and-wait)), `init` poses its state, then the callbacks change it. The lever never sees the
door: it sends a signal along the link `Door` of its map object, and the door receives it in `onSignal`, after the
update, as a Java entity would ([Entities](entities.md#signals)). The door plays its transition, and once it is over
(`onAnimationEnd`) it publishes the end on the topic its property `Topic` names: whoever waits for it (an enemy behind
the door, a sound) subscribes to the topic, and the door never knows who listens.

## The map names the script

An object whose text property `LuaScript` names a script becomes an entity with that script. Give the property to a
class of your Tiled project, and every object of that class has its script. Here the class `ScriptedLever` gives
`LuaScript = lever` and `Kind = toggle`, and one object overrides `Kind` with `once`; `ScriptedPlayer` gives the player
its script.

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
| `update(self, dt)` | each tick while the entity is active and its world's clock moves; `dt` in seconds of that clock (scaled, never 0) |
| `draw(self)` | each draw of the world |
| `onSignal(self, name, value, sender)` | a signal sent to the entity, through a link or the bus |
| `onRemoved(self)` | the entity leaves its world |
| `onHit(self, attacker, damage, attack, dx, dy)` | a hitbox hit this entity ([Declaring a hitbox and a hurtbox](#declaring-a-hitbox-and-a-hurtbox)) |
| `onHitLanded(self, target, damage, attack, dx, dy)` | the hitbox of this entity hit another one |
| `onRoutePoint(self, point)` | the entity reached a point of its route, from 1 ([Follow a route](#follow-a-route)) |
| `onBodyHit(self, side, speed, other)` | the body of the entity ran into a tile or another body ([Declare a body](#declare-a-body)) |
| `onLand(self)`, `onLeaveGround(self)` | its body touches the ground, or no longer does |
| `onCrush(self, solid)` | a kinematic solid crushed its body |
| `onEmbed(self)` | its body is caught in the solid tiles |
| `onZoneEnter(self, other)`, `onZoneExit(self, other)` | an entity enters or leaves the zone of the entity ([Declare a zone](#declare-a-zone)) |
| `onReload(self)` | a new version of the script was loaded, before the next `update` ([Change a script while the game runs](#change-a-script-while-the-game-runs)) |

The engine calls only the callbacks the script defines. A script that defines no `update` costs nothing per tick.
Sending a signal from `init` is an error: the other entities of the map may not have run their own `init` yet.

On `self`:

- **its own fields**, free: `self.on = true`;
- **the methods of the entities**, called with `:`: `self:x()`, `self:y()`, `self:width()`, `self:height()`,
  `self:setPosition(x, y)`, `self:moveBy(dx, dy)`, `self:name()`, `self:id()`, `self:send(property, signal, value)`,
  `self:emit(signal, value)`, `self:publish(topic, value)`, `self:subscribe(topic)`, `self:unsubscribe(topic)`,
  `self:attachTo(carrier, offsetX, offsetY)`, `self:detach()`, `self:destroy()`, `self:removeForGood()`,
  `self:setAlwaysActive(on)`, `self:isAlwaysActive()` ([below](#a-mechanism-that-arrives-out-of-the-view)),
  `self:isAlive()`, `self:objectOf(property)`, `self:objectsOf(property)` (below), and those your game gives to its
  classes of entities (below). A script cannot define a field
  with one of these names, nor `props`, `saved`, `object` or the name of a component: it is refused when the script is loaded
  (at its line for a function), and an entity cannot set them either, `rawset` included;
- **its components**, as sub-objects: `self.sprite` (`setVisible`, `isVisible`, `setFlipX`, `flipX`, `setColor`,
  `setOffset`) and `self.body` (`velocity`, `setVelocity`, `impulse`, `carrierVelocity`, `isOnGround`, `isOnWall`, `isOnCeiling`,
  `hasGroundAhead`, `isEmbedded`, `isInWorld`, `fits`, `box`, `setSolid`, `move`, `setCategory`, `setMask`, `inCategory`, `collidesWith`) when the entity has a [[api:SpriteComponent]] or an
  [[api:ArcadeBodyComponent]], `nil` else: `self.body:setVelocity(4, 0)`; those of a zone are [below](#declare-a-zone);
- **`self.props`**: the properties of the map object, read-only (a color is an integer `0xAARRGGBB`, a nested class a
  table). A property of type object gives the entity it links, read at each access, so it is `nil` once that entity
  has left the world. A list of objects gives the table of the entities it links, in its order, read again at each
  access (an entity that left is no longer in it); any other list is a table from 1 (`#`, `ipairs`), an object in it
  its id;
- **`self.object`**: the object of the map of the entity, read-only, `nil` for an entity made by the code
  ([The objects of the map](#the-objects-of-the-map));
- **`self.saved`**: the persistent state of the entity ([Entities](entities.md#what-the-world-remembers)). Reading
  gives the value or `nil`, writing stores it at once (booleans, integers, numbers and strings; `nil` removes it).
  Only an entity of a map has one.

Every script also reads the modules of the engine: `log.info(message)` (and `debug`, `warn`, `error`: a line with
the file, the line and the entity), `input.held("game:jump")` (and `pressed`, `released`, `heldTime`: an action of
the project by its full identifier), `input.text("game:jump")` (what to show the player for it, "Space" or "Cross":
[The label of a button](gamepads.md#the-label-of-a-button)), `input.idleTime()`
([Hold a button, nobody playing](hold-and-idle.md)),
`entities.find(name)`, `entities.byScript(script)` and `entities.findIn(x, y, width,
height)` in the world of the entity that calls, `physics.bodiesIn(x, y, width, height[, category...])` (the entities
whose body overlaps the area, the caller left out; up to four names of categories, all without them),
`physics.bodiesAt(x, y[, category...])` (the same for a point),
`physics.fits(x, y, width, height)` (no solid tile in the area),
`physics.crossesSolid(fromX, fromY, toX, toY[, category...])` (a wall or a closed door between two points: a guard sees
the player when it is false) and `local x, y, side, entity = physics.rayCast(fromX, fromY, toX, toY[, category...])`
(the first tile or body on the way, never the caller: the point, the side touched, `"left"`, `"right"`, `"top"` or
`"bottom"`, and the entity, `nil` for a tile; all `nil` when nothing is met: a laser, a shot) in its physics world, `sound.play(name)` and
`sound.playAt(name, x, y)` (a sound played once and forgotten, [below](#the-sounds-of-an-entity)), `camera.shake(seconds, amplitudeX[, amplitudeY])` (nothing in an engine without window, as in the tests)
and `camera.position()`, `random.effects(min, max)` (a draw that changes nothing in those of the game, which
`math.random` takes: [Random draws](random.md#in-a-script)), `options.get("cards:hints")` (what the player set:
[Options of the player](player-options.md)), `achievements.unlock("cards:bluff")`
([Achievements](achievements.md#in-a-script)), `save.get("cards:gems")` and `tiles.clear("Ground", 12, 4)`
([The save and the tiles](#the-save-and-the-tiles)), and at the top of the file
`tweaks` and `commands` (below). The page [Lua API](../reference/lua-api.md)
lists all of them with their arguments; `lua api` lists those of your game too.

The values of the signals are simple: `nil`, booleans, integers, numbers, strings and entities. An entity reaches a
script as its table, always the same one, even for a Java entity without script: the comparison
`sender == self.props.target` works. A table that is not an entity is refused where it is sent. A Java value of
another type reaches the script as `nil`, with one warning per signal name.

An entity removed from its world keeps its table, but the table is dead: `self:isAlive()` is `false`, and every other
method fails with `entity removed`. A script that stored another entity in a field sees it this way, and cannot send
it as a value. A signal sent by an entity removed before its delivery has a `nil` sender.

## The objects of the map

`self.props` gives entities; `self.object` gives the geometry of the object of the entity, and `self:objectOf(property)`
the one an object property points at, an entity or plain data of the map (a point, a polyline drawn in Tiled):

```lua
local route = self:objectOf("Path")
for i, point in ipairs(route.points) do
    log.info(point.x .. ", " .. point.y)
end
```

Each table is read-only: `id`, `name`, `class`, `shape` (`"rectangle"`, `"ellipse"`, `"point"`, `"polygon"`,
`"polyline"`, `"tile"`), `x`, `y`, `width`, `height` (units of the world, the box before its rotation), `rotation`
(degrees), `points` (in the world, the rotation of the object applied) and `localPoints` (from the corner of the box,
as in the file), lists of `{x, y}` from 1: the points of a polygon or a polyline, the position of a point, the four
corners of any other box. An object pointed at also has its `props` (an object in them is its id).
`self:objectsOf(property)` gives the objects of a list of objects, in its order (those missing left out; an object
property is a list of one). `self.object` is made at its first read; `objectOf` and `objectsOf` make their tables at each
call: keep them in a field.

## Follow a route

The declarable `route` puts the entity on a route ([Entities](entities.md#follow-a-route)): the one of its object by
default (the property `Route`, a list of points or a polyline), followed by its kinematic body when it declares one,
by itself otherwise:

[[example:saw.lua]]

| Field | Meaning |
|---|---|
| `from` | the property of the object that gives the route, `Route` by default |
| `points` | `{x0, y0, x1, y1, ...}`: a route of the script instead, from the place of the anchor of the entity when it is made |
| `shape`, `closed` | for `points`: `linear` or `smooth`, back to the first point |
| `speed` or `duration` | units per second, or seconds of a whole way |
| `wait`, `acceleration` | the pause at each point (seconds), the ramp at the stops (units per second squared) |
| `mode` | `pingpong`, `loop` or `once` |
| `anchor` | `{fx, fy}`: the point of the entity on the route, a fraction of its box, `{0.5, 0.5}` by default |
| `start`, `autoStart` | the start point from 1, whether it starts when the entity enters its world |
| `prefix` | the prefix of the properties of the object that win over the script (`RouteSpeed`...), the value of `from` by default |

The properties of the object win over the script: the designer tunes each platform in Tiled, the script only says what
the platforms have in common. `self.route` drives it: `start()`, `stop()`, `isRunning()`, `setSpeed(s)`, `speed()`,
`setDuration(d)`, `setWait(w)`, `setMode(m)`, `direction()` (+1 or -1, to turn the image), `progress()`, `point()` (the
last one reached, from 1). `onRoutePoint(self, point)` is called at each point, during the update of the entity.

The state is four plain values, which `self.saved` keeps as you choose:

```lua
function Platform:init()
    if self.saved.progress ~= nil then
        self.route:restore(self.saved.running, self.saved.direction, self.saved.progress, self.saved.wait)
    end
end

function Platform:onRoutePoint(point)
    self.saved.running, self.saved.direction, self.saved.progress, self.saved.wait = self.route:state()
end
```

`restore` keeps a value given as `nil`, and puts the entity there at once. The last value is the time left of the pause
going on at a point, in seconds: without it, the entity leaves at once.

## Declare a body

A script can give its entities a body of the [arcade physics](arcade-physics.md) itself, without a line of Java:
`components` lists the components to make, each with its fields.

[[example:thief.lua]]

The components are made each time the entity enters its world (and removed when it leaves); the body, before
`init`, at the box of the entity (the size of the map object), in the physics world your scene gives to the world of the entities:

[[example:ThiefScripts#room]]

Its fields, all optional:

| Field | What it sets |
|---|---|
| `role` | `"actor"` (moved by the physics, the default) or `"kinematic"` (moved by the code, blocks the actors) |
| `box` | `{x, y, width, height}`: the offset from the top left corner of the entity and the size; the entity keeps its own size |
| `tile` | the collision boxes drawn on this tile of its tile set instead of `box`, for a tile object ([below](#a-body-drawn-on-a-tile)) |
| `gravity` | the scale of the gravity of an actor, 1 by default |
| `maxFallSpeed` | the fastest speed of an actor downward (units per second); no limit by default |
| `categories` | the categories of collision of the body, by name |
| `collidesWith` | the categories that block, carry and push it, by name: `{"solid"}` by default |
| `pushable` | the actors push it (a crate) |
| `oneWay` | it blocks from above only |
| `dropThrough` | it always goes through the one-way tiles |
| `stepHeight` | an actor walks up and down steps of this height (units) without leaving the ground; 0 by default |
| `cornerCorrection` | how far an actor slides (units) around a corner that stops its jump; 0 by default |
| `keepsCarrierVelocity` | an actor that jumps or falls off a moving platform goes on at its speed ([Jump off a moving platform](arcade-physics.md#jump-off-a-moving-platform)); `false` by default |

The names of the categories are those of your game ([Categories of collision](arcade-physics.md#categories-of-collision)).
`components` can also be a function of `self.props` that returns the table, to read the properties of the map
object: `Thief.components = function(props) return { body = { gravity = props.Gravity } } end`. Its second argument is
the object of the map itself, the `self.object` of the entity ([The objects of the map](#the-objects-of-the-map)).

`self.body:move(dx, dy)` moves an actor at once, stopped by what it collides with, and returns where the entity is
and whether something stopped it: the thief turns back at a wall. A kinematic body moves at the next step instead.
`setMask(name, on)` and `setCategory(name, on)` change what the body sees and is while the game runs.

An enemy moved by its velocity turns back at a wall, a closed door or an edge by asking its body, `side` being
`"left"` or `"right"`: `if body:isOnGround() and (body:isOnWall(side) or not body:hasGroundAhead(side)) then`.
Without a side, `isOnWall()` answers for both. A step within its `stepHeight` does not turn it back.

What happens to the body of an actor calls the script once, during the update of the entity that follows:

```lua
function Crate:onBodyHit(side, speed, other)
    -- side: "left", "right", "top" or "bottom"; other: the entity hit, nil for a tile
    if side == "bottom" and speed > 12 then
        self:burst("dust", 0.5, 1)
    end
end

function Crate:onCrush(solid)
    self:destroy()
end
```

`onBodyHit` tells the speed before the shock, in units per second; `onLand` follows it when the body lands. It is not
`onHit`, a blow of a hitbox. An entity out of the active area is told nothing: when it comes back, it reads the state
of its body (`isOnGround`, `isEmbedded`). The callbacks also work with a body your Java code gave the entity.

A mistake in `components` (a field or a category unknown, a value of the wrong type, no physics world, a body that
your Java code already gave the entity) disables the script with an error at the line of `components`. Your game can
declare components of its own the same way, with `registry.scripting().declarable(...)`.

### A body drawn on a tile

A door placed in Tiled as a tile object may be solid in some places only. Draw its collision boxes on its tile, in the
collision editor of the tile set, and name the tile: `body` and `occluder` ([2D lighting](lighting-2d.md)) take them.

```lua
function Door.components(props, object)
    return {
        animation = {},
        body = { role = "kinematic", tile = object.tile },
        occluder = { tile = object.tile },
    }
end
```

- `tile` is a number in the tile set of the object: `object.tile` is the tile placed, another one may be the closed
  tile of a door placed open.
- The boxes are flipped and scaled with the object. A tile without box gives the whole entity; a shape that is not a
  rectangle gives its box (a warning).
- A kinematic body takes any number of boxes: `setSolid`, `setVelocity`, `move`, `fits`, `setCategory`, `setMask` and a
  route act on all of them as one body. An actor takes one.
- `self.body:box()` gives `x, y, width, height` of the box around them all, even while the door is open: it closes when
  `#physics.bodiesIn(self.body:box())` is 0.

## Declare a zone

A pressure plate, a trap, the exit of a room, the sight of an enemy: `zone` declares a box that notices the entities in
it and blocks nothing ([Zones that notice](arcade-physics.md#zones-that-notice)).

[[example:plate.lua]]

| Field | What it sets |
|---|---|
| `box` | `{x, y, width, height}`: the offset from the top left corner of the entity and the size; the box of the entity by default |
| `detects` | the categories of collision it notices, by name: `{"actor"}` by default |
| `enabled` | `false` to start switched off |

An entity is noticed by its body: one without body never is (`entities.findIn` finds it). A body in a category of your
game alone, as the thief above in `enemy`, is not an `actor` any more: name its category in `detects`. The zone
never notices its own entity, and follows its body when it has one, or the body of the entity that carries it.

`onZoneEnter(other)` and `onZoneExit(other)` are called during the update of the entity of the zone, the exits first.
Each entry has exactly one exit: when the other entity disappeared, `other` is `nil`. Ask `self.zone:count()` rather
than keep a counter of your own: it follows the callbacks one by one, and stays right after a reload of the script,
which makes nobody enter again. A zone out of the active area is told nothing; when it comes back, it is told the
difference.

| Function | Effect |
|---|---|
| `self.zone:entities()` | the entities inside, in the order they entered: what lasts while they stay, in `update` |
| `self.zone:count()`, `contains(other)` | their number (one that has just disappeared counts until its `onZoneExit`), and whether this one is inside |
| `self.zone:setEnabled(on)`, `isEnabled()` | switched off, those inside exit at the next update |
| `self.zone:setBox(x, y, width, height)` | moves or resizes the box: a sight turned to the other side |

A script has one zone at most: give a second one to another entity, attached to the first (`attachTo`). That zone
notices the entity that carries it like any other one: leave its category out of `detects`. The callbacks also work with
an [[api:ArcadeZoneComponent]] your Java code gave the entity.

## Declaring a hitbox and a hurtbox

`components` also makes the boxes of the [combat](combat.md): `hitbox` says where the entity hits, `hurtbox` where it
can be hit. A script has one of each at most. The goblin of that page declares both, next to its body:

[[example:goblin.lua]]

| Field of `hitbox` | What it sets |
|---|---|
| `box` | `{x, y, width, height}` from the top left corner of the entity, in units; the box of the entity by default |
| `frame` | the name of a box of the current frame of the [animation](animations.md) (instead of `box`) |
| `mask` | the categories it hits, by name; all by default |
| `damage` | a number the game gives a meaning to, 1 by default |
| `attack` | a name for the kind of blow (`"light"`), empty by default |
| `direction` | `{x, y}` of the push; away from the attacker by default |
| `knockback`, `lift`, `knockbackTime` | the speed, the upward speed and the duration of the push |
| `repeats` | hits at each tick instead of once per activation (a contact damage) |
| `active` | `false` to start deactivated, for a strike that the script starts |

| Field of `hurtbox` | What it sets |
|---|---|
| `box` or `frame` | as above |
| `categories` | the categories of the box, by name; `actor` by default |
| `knockbackScale` | multiplies the push it receives, 1 by default, 0 for an entity that is never moved |
| `invincibleTime` | seconds of invincibility after each hit received |
| `enabled` | `false` to start disabled |

`box` and `frame` together, an unknown field or an unknown category disable the script with an error at the line of
`components`, as for a body. `components` can be a function of `self.props` too.

The boxes are sub-objects of `self`:

| Function | Effect |
|---|---|
| `self.hitbox:activate()`, `deactivate()`, `isActive()` | a strike: deactivate then activate to hit again what was hit |
| `self.hitbox:setDirection(x, y)`, `setDamage(n)`, `setKnockback(speed, lift, time)`, `setAttack(name)` | change the blow while the game runs |
| `self.hitbox:setBox(x, y, width, height)` | moves the box, units from the top left corner of the entity (y down): a strike upward or downward |
| `self.hurtbox:setInvincible(seconds)`, `isInvincible()` | an invincibility of your own, and whether one is in progress |
| `self.hurtbox:knockbackRemaining()` | the seconds of push left: do not set the velocity of the body while it is above 0 |
| `self.hurtbox:setEnabled(on)` | a disabled hurtbox is hit by nothing |

In `onHit`, `attacker` is `nil` for a hit made by the command `combat hit`, and `attack` is `""` when the hitbox names
none; `dx, dy` is the direction of the blow. `time.freeze(seconds)` there stops the game for a hit stop. The page
[Combat](combat.md) explains what the engine does with these values.

## Animate, create and wait

An entity can be written only in Lua, its picture included. The script of this torch declares its animation, lights
on a signal, flashes at an event of a frame, then spits an ember every second:

[[example:torch.lua]]

Java only places it, with what it must know as properties:

[[example:TorchScripts#torch]]

**The animation.** `components.animation` makes an [[api:AnimationComponent]] from a
[set of animations](animations.md), seen as `self.animation`:

| Field | What it sets |
|---|---|
| `set` | the name of the set; without it, an entity of a tile object is drawn by its tile ([below](#an-entity-drawn-by-its-tile)) |
| `clip` | the clip played at first: the first of the set by default, the clip of its tile without `set` |
| `offset` | `{x, y}`: drawn at the top left corner of the entity plus this offset, in units |
| `flipX`, `flipY` | mirrored left to right, top to bottom; without `set`, as its tile object is |
| `speed` | multiplies the time of every clip, 1 by default |
| `signalEvents` | each event of a frame is also a signal to the entity itself |

| Function | Effect |
|---|---|
| `self.animation:play(clip[, restart])` | plays a clip from its start, unless it is the current one |
| `self.animation:show(clip[, frame])` | poses a clip at a frame (from 0, the last one by default) without its events nor its end: a state as it was left |
| `self.animation:clip()`, `isFinished()` | the clip played, and whether a clip that does not loop is over |
| `self.animation:has(clip)`, `frames(clip)` | whether it has that clip, and its number of frames: `false` and 0 while the set of animations loads |
| `self.animation:setSpeed(s)`, `setFlipX(b)`, `setFlipY(b)` | the speed of the clip played, the mirrors |
| `self.animation:setVisible(b)`, `isVisible()` | draws the animation or not, the clip still played: a blink while invincible |
| `self.animation:point(name)` | `x, y` of a point of the current frame, in units of the world; `nil` when the frame has not that point |
| `self.animation:box(name)` | `x, y, width, height` of a box of the current frame |

`onAnimationEvent(name, frame)` is called for each event of a frame the animation enters, `onAnimationEnd(clip)` when
a clip that does not loop is over.

**An effect.** `entities.effect(set, clip, x, y)` plays a clip once at a point of the world, the origin of its frames
at that point, then removes itself: no script, nothing to clean. `self:effect(set, clip, dx, dy)` places it from the
top left corner of the entity. The clip must end: one that loops is refused. Both take a last table of options:
`scale` (`scaleX` and `scaleY` replace it on their axis), `flipX`, `flipY`, `layer`, `depth`, `speed` (of the clip),
`velocityX` and `velocityY` (units per second), or `attachTo` (an entity the effect follows from that point). An option
the engine does not know is refused at the line.

```lua
self:effect("sparks", "burst", 0.5, 0, { scale = 2, flipX = true, speed = 1.5 })
entities.effect("smoke", "puff", x, y, { attachTo = self })
```

**Particles.** `entities.burst(effect, x, y)` and `self:burst(effect, dx, dy)` play a [particle effect](particles.md)
once, at the layer and the depth of the entity: hundreds of sparks, where an effect plays one clip. The options are
`layer`, `depth`, `rotation` (degrees), `scale`, `tint`, `clip` and `region` (the
[image of the particles](particles.md#one-effect-several-images)), `velocityX` and `velocityY`. For a smoke that follows the
entity, declare `particles = { effect = "smoke" }` in its `components`, then `self.particles:stop()` and `start()`.

**An entity of a script.** `self:spawn(script, dx, dy[, props])` creates an entity of another script, placed from the
top left corner of this one; `entities.spawn(script, x, y[, props])` places it in the world. The ember:

[[example:ember.lua]]

- `props` is a flat table (numbers, strings, booleans, entities) the new entity reads as `self.props`. `layer`,
  `depth`, `width` and `height` in it set those of the entity; without them it takes the layer and the depth of the
  entity that creates it, and its room: it leaves with it.
- `spawn` returns the table of the new entity at once: write the fields its `init` needs. The entity enters the world
  at the end of the update (of the next one when it is created in an `init` or an `onRemoved`); until then its methods
  (`x()`, `send`...) are refused.
- While the room of the caller is removed or the world cleared, `spawn` returns `nil` and `effect` plays nothing: the
  loot an enemy drops in its `onRemoved` stays when it dies, not when the player leaves the room.
- It has no identifier of a map: nothing of it is saved (`self.saved` is refused).

**What a script names is loaded with it.** The script of the ember, the set `torch` and its sheet are in no batch: a
name written as it is in `spawn(...)`, in `effect(...)`, in `burst(...)`, in `sound.play(...)`, `sound.playAt(...)` or
`playSound(...)`, in `set = ...`, in `particles = { effect = ... }` or in `sound = { name = ... }` of `components` is
read in the text of the script and loaded along with it. A script may create itself, or the one that created it. A name that is computed
(`self:spawn("mobs/" .. kind, 0, 0)`) is not read: list those scripts in a batch, or the call fails with a message
that says so.

**A wait.** `self:after(seconds, "method")` calls a method of the script once the time has passed, before the update
of the entity; `self:cancel("method")` stops it. One wait per method: a new `after` replaces the old one, so starting
a timer again needs no cancel. The time is that of the updates of the entity (it stops with the world), and a wait is
lost when the entity leaves its world, unless it is saved (below).

`self:every(seconds, "method")` calls it again and again, each time this period has passed, until
`self:cancel("method")`: the rhythm does not drift, whatever the duration of the ticks.

**A wait that is saved.** With `true` as a last argument, `self:after(3, "shut", true)` (or `self:every`) is kept with
the state of the entity: it stops when the entity leaves its world, and goes on with the time it had left when the
room is entered again, or when a saved game is loaded. It waits again before `init` runs, and `self:waitLeft("shut")`
gives the seconds left, `nil` when nothing waits:

```lua
function Door:init()
    if self:waitLeft("shut") then
        self.animation:show("open")
    end
end
```

Only an entity of a map can save a wait: the ones made by the code have no identifier.

## An entity filled with tiles

A bridge, a pillar, a crate, a grid: things whose size changes from one place to the next, drawn with the same few
tiles. The declarable `tiles` fills the box of the entity with tiles of a tile set (`.tsj`), so that one script makes
bridges of every length, each one a rectangle in Tiled:

[[example:bridge.lua]]

| Field | What it sets |
|---|---|
| `set` | the name of the tile set (or of any [set of animations](animations.md)), required |
| `tiles` | the tiles, row after row, required: their ids in Tiled, -1 for a hole |
| `columns` | the number of tiles in a row; all of them on one row by default |
| `borders` | `{left, top, right, bottom}`: how many columns and rows stay at the edges; the others are repeated between them |
| `offset`, `size` | drawn from the top left corner plus this offset, over this size, in units; the box of the entity by default |

The pattern starts at the top left corner, and the last tile is cut when the size is not a whole number of tiles. The
tiles are drawn at the size of their pixels, move pixel by pixel with the entity, and take its layer and its depth. An
animated tile shows its first frame.

`self.tiles:cutTo(left, top, right, bottom)` draws only what is inside these limits of the world, `nil` for no limit:
a gate that rises into the stone, a pillar that sinks into its base. The limits do not move with the entity. Set them once, in
`init`: `self.tiles:cutTo(nil, nil, nil, self:y() + self:height())` hides everything that goes below the place where the
entity starts. `self.tiles:cutTo()` draws it whole again, `self.tiles:setVisible(false)` hides it.

In Java, a [[api:TilesComponent]] does the same, and a [[api:TilePatternRenderer]] draws a pattern without entity.

## A mechanism that arrives out of the view

When the camera follows the player ([[api:EntityWorld#followCamera|followCamera]]), the entities far from it sleep: their `update` no longer
runs. A door that moves when the player leaves would stop half-way. `self:setAlwaysActive(true)` keeps it awake for the time of its
move, and `false` lets it sleep again once arrived. Signals reach sleeping entities too, so a lever wakes it:

[[example:gate.lua]]

This gate has a body, and a body needs three precautions:

- **Read its place from the body.** The physics moves the body after the update of the entities, and the entity follows
  it at its next update: in `update`, `self:y()` is where the body was one tick ago. `self.body:box()` is
  where it is now. Without a body, `self:y()` is right.
- **End with `move`, not with a velocity.** `setVelocity(0, left / dt)` followed by a stop at the next tick depends on
  the order of the two; `move` places the body there. Test the arrival with a small distance, never with `== 0`: a
  place in `float` may never be exactly the one asked.
- **Stop it before it sleeps.** The body of a sleeping entity keeps its velocity: it would go on without its script.

## The sounds of an entity

An entity makes two kinds of sounds: one that lasts, which it carries and rules (a wheel, a flame), and short ones, played
and forgotten (a click, a blow). The wheel of this mill declares the first kind:

[[example:mill.lua]]

Its sluice plays the second kind, then sends its state to the mill:

[[example:sluice.lua]]

**A sound that lasts.** `components.sound` makes a [[api:SoundComponent]], seen as `self.sound`. It is heard from the
entity wherever it goes, and it fades out when the entity leaves the world: no loop is left behind. One per entity.

| Field | What it sets |
|---|---|
| `name` | the name of the sound, required |
| `loop` | it starts again at its end, `false` by default |
| `autoPlay` | it starts with the entity; by default, a loop does and another sound waits for `play` |
| `volume`, `pitch` | 1 by default, as recorded; a pitch of 2 is one octave higher and twice as fast |
| `range` | the distance from which it is no longer heard, in units: the width of the view by default * |
| `fullVolumeRadius` | the distance up to which it keeps its whole volume, 0 by default * |
| `size` | `{width, height}`: the box it is heard from, a point by default |
| `offset` | `{x, y}`: placed at the top left corner of the entity plus this offset, else at its middle |
| `node` | its node of the gain tree: `sfx` when your project has it, its root else * |
| `priority` | which sound is heard when there are too many: `"low"`, `"normal"`, `"high"` or `"always"`, `"normal"` by default * |
| `fadeOut` | the seconds it takes to stop, 0.2 by default, 0 to cut it |
| `finishesAlone` | heard to its end after the entity is gone, a loop to the end of its pass; it still stops when its room is removed or the world cleared |

\* When the sound has a description (a `.sound` file) that gives this value, it is the default one.

| Function | Effect |
|---|---|
| `self.sound:play()` | plays it, unless it plays already |
| `self.sound:restart()` | plays it from its start |
| `self.sound:stop([seconds])` | stops it, faded out in `fadeOut` or in this time |
| `self.sound:seek(seconds)`, `position()` | goes to a position in its file, tells the one it is at |
| `self.sound:isPlaying()` | `false` once it is over or stopped |
| `self.sound:setVolume(v)`, `volume()`, `setPitch(p)`, `pitch()` | change it while it plays |

**A short sound.** `self:playSound(name[, volume[, pitch[, node]]])` plays a sound once at the middle of the entity, where
it is now. It is heard to its end even when the entity leaves, so an enemy can play the sound of its death in
`onRemoved`. While its room is removed or the world cleared, nothing is played: leaving a room does not sound like the
death of everyone in it. `sound.playAt(name, x, y[, volume[, pitch[, node]]])` plays it at a point of the world, and
`sound.play(name[, volume[, pitch[, node[, pan]]]])` everywhere at the same volume, for the interface; a `pan` from -1
(left) to 1 (right) gives it a side.

**Steps that do not repeat.** The name can be the one of a description, a file `sounds/footstep.sound` that lists several
recordings and gives ranges of volume and pitch: `self:playSound("footstep")` draws one of them each time, so the script
does not change when a sound gets variants.

**Who hears them.** The placed sounds are heard from the center of the camera. `sound.listen(self)`, in the `init` of the
player, hears them from the middle of the player instead; `sound.listen()` goes back to the camera.

[[example:miller.lua]]

A sound that needs no behavior, a waterfall or a crowd, needs no script either: it is an object of the map
([Tiled maps](tiled-maps.md#sounds-in-the-map)).

When a script is changed while the game runs, its declared sound goes on if it does not change; a sound whose declaration
changes is made again. If the one before was playing, the new one goes on from the same position when it has the same
`name`; with another name, or a description that draws among several recordings, it starts from its beginning.

## An entity drawn by its tile

In Tiled, a lever is often a tile object: you place the tile, its animation plays in the editor. The script of such an
entity declares its animation without `set`, and the engine draws it by its tile: the set is the tile set of the object,
the clip the one of its tile. This panel opens every door of its list `Doors`:

[[example:panel.lua]]

The tile set (`.tsj`) is read as a [set of animations](animations.md#a-tile-set-of-tiled) of its name, a clip per
tile. The properties `clip`, `repeat` and `direction` of a tile, set in Tiled, name its clip and tell how it plays:

[[example:leverTiles.tsj]]

- The clip of the tile of the object plays at first, as in Tiled; `show(clip, -1)` poses the end of a clip that does
  not loop, still (the panel off, at the end of `switchOff`). The object flipped in Tiled is drawn mirrored (`flipX`,
  `flipY`).
- The set is loaded with the map: no batch names it, no script writes its name.
- A tile set written in the map (not exported as `.tsj`) has no set of animations: the script fails and says so. A
  rotated object is drawn without its rotation (a warning).

The list `Doors` is a property of type list whose elements are objects (Tiled 1.12). Each of its objects that made an
entity is a link of the same name: `self:send("Doors", signal, value)` reaches all of them, in the order of the list,
and `self.props.Doors` is the table of those still in the world. A list that mixes objects and other values stays
data, without link.

## Scripts that call each other

A callback of your game, like `onInteract` ([below](#give-your-game-to-the-scripts)), is a function of the table of
the entity: another script calls it directly and gets its answer at once. The player uses the first thing in its
reach that answers:

[[example:player.lua]]

A callback a script does not define is `nil`: test it before calling it. Call when the caller needs an answer (did
the lever move?); send a signal when the sender must not know its receivers. A call runs now, inside the update of
the caller; a signal waits for the end of the update and reaches whoever is linked or subscribed.

## A room found again

A room left and entered again is made again from its map ([Entities](entities.md#what-the-world-remembers)): what an
entity wrote in `self.saved` comes back, and its `init` poses it. Pose the state, do not replay it: `show` instead of
`play` for the animation, the body solid or not, and nothing else, no sound, no effect, no signal (sending one from
`init` is an error anyway). The player finds the room as it left it, not the lever being pulled again. Here the lever
and the door keep their state only when their object has `Saved`, a property of the game: without it they start
again, and so does every entity in a room made new by [[api:EntityStates#resetMap|resetMap]].

An entity that depends on another reads its state in `init` through its link (`self.props.Door:isOpen()`) instead of
waiting for a signal that a room entered again never sends: the entities before it in the map have run their `init`.

## The save and the tiles

`self.saved` belongs to one entity. What belongs to the whole game, a number of gems or a power found, is in the values
of the save played, under the full identifier of the value: the namespace of your plugin, then its name. Java reads the
same value with `save.section("cards").values()`.

```lua
if save.exists() then
    save.set("cards:gems", (save.get("cards:gems") or 0) + 1)
end
```

`save.get` gives a boolean, an integer, a number or a string, `nil` for a value never set; `save.set` with `nil`
removes it. An integer beyond 32 bits is an error, and a number keeps about seven digits (`0.1` comes back as
`0.10000000149`): compare it with a margin, count in integers. A table is refused: an inventory stays an object of Java
([[api:SavedObject]]). Without a save played (a
menu, a test), `get` and `set` are errors: ask `save.exists()` first where that can happen. The namespace is
always written, so the script of a mod names what it changes.

The module `tiles` changes the map the entity comes from: a wall that falls, a bridge that closes.

```lua
function Wall:onHit(attacker)
    local column, row = tiles.cell(self:x() + 0.5, self:y() + 0.5)
    tiles.clear("Ground", column, row)
    self:removeForGood()
end
```

- `tiles.cell(x, y)` gives the column and the row of a point of the world;
- `tiles.get(layer, column, row)` gives the tile set, the tile and its orientation, `nil` for an empty cell;
- `tiles.set(layer, column, row, tileset, tile[, orientation])` puts a tile, `tiles.clear(layer, column, row)` empties
  the cell.

The drawing, the collisions and the lights follow, and the change is kept with the states of the world
([Tiles kept in the save](entities.md#tiles-kept-in-the-save)): `init` has nothing to put back. A layer is named as in Tiled. An
entity made by the code comes from no map: `tiles` is an error there.

## Values shared by the entities of a script

A file runs once, whatever the number of its entities: its locals (`local POWER = "power"`) are shared by all of them.
Keep them for constants. The state of an entity goes in `self`, set in `init`, so that two levers stay apart.

## Call the script from the game

The game calls any function of a script with [[api:ScriptComponent#function|function(name)]], `self` given first:

[[example:LuaLevers#call]]

`function(name)` is `null` when the script does not define the function, so your game can ask any entity. An error in
a function called this way is logged and leaves the script running.

## Give your game to the scripts

A game gives its scripts what the engine gives them, in the registry of its plugin: its components as sub-objects,
methods on its classes of entities, and the callbacks it calls. Its classes:

[[example:StoneScripts#classes]]

What the scripts see of them:

[[example:StoneScripts#plugin]]

- `component(HealthComponent.class, "health")` makes `self.health` of every entity with a `HealthComponent` (or a
  subclass); `nil` on the others. A second component of the same class on an entity is seen by a name of its own,
  given with [[api:EntityComponent#setScriptName|setScriptName]] before it is added.
- `entityMethod(Player.class, ...)` puts the method on the tables of the players only (and of the subclasses of
  `Player`): one name is one method, whatever the class.
- `callback("onInteract", ...)` declares a function the scripts may define. A function named `on` and an upper case
  letter that is no callback is reported at its line: a typo, most likely.

The script of a pedestal uses all three:

[[example:pedestal.lua]]

The game calls the callback with [[api:ScriptComponent#call|call(name)]], which gives `self` itself; another entity
goes as its table, [[api:ScriptComponent#tableOf|tableOf(entity)]]:

[[example:StoneScripts#call]]

`call(name)` is `null` when the script does not define the callback: no call of Lua at all. A name that is not a
declared callback is refused (use `function(name)`).

A module of your game can also have functions written in Lua, those that take a table or a function of the script
(`tweaks.declare` and `commands.declare` are made this way):
[[api:ScriptingSection.Module#scriptFunction|scriptFunction(name, signature)]] declares one (its signature may take
an `EScriptType.FUNCTION` and give a `TABLE`), and [[api:ScriptingSection.Module#glue|glue]] gives the Lua file that
writes them, a [[api:ModuleGlue]]. The glue runs once in each state of the scripts, before any script: it receives
`host`, the Java functions you give it, writes each function with `implement(name, fn)`, and what it returns goes to
your listener.

## Completion in the editor

`lua api --luals` in the console writes the definitions of everything above, your game included, into
`.luals/mightylib.lua` of the working folder of the game. With the extension Lua of Visual Studio Code, add the folder
to the library of the workspace (`.luarc.json`: `{"workspace.library": [".luals"]}`): `self.sprite:` then completes
the functions of the sprite, with their arguments and their description. Annotate a script with
`---@type mightylib.EntityScript` and the type of `self` with `---@param self mightylib.Entity`.

## When a script fails

A script that is absent, does not compile or names a function after a method of the entities leaves its entity in the
world with the script disabled. The same happens to a callback that fails: the error is logged once, with the file and
the line of the script, the entity and its identifier, and the game goes on without calling that script again. A
function that ends with `return self:x()` makes a tail call, for which Lua keeps no line: an error raised under it
names the nearest caller that still has a line, or none, and says so. Write `local r = self:x() return r` where you
want the line.

[[example:LuaLevers#failure]]

[[api:ScriptComponent#isDisabled|isDisabled()]] and [[api:ScriptComponent#failure|failure()]] give the state and the
message, also shown by the commands.

## Change a script while the game runs

Edit a script and save it: the game runs the new version without a restart, and its entities stay where they are.
You tune a jump or fix a door in the state where you found the problem, instead of playing up to it again.

[[example:sprinkler.lua]]

In debug mode the engine watches the files of the resources: a script whose file changes runs again. The option
`mightylib.resources.watch` (`off`, `poll` or `service`) and the command `watch` choose how; a released game watches
nothing. The command `lua reload` does it by hand:

| Command | What runs again |
|---|---|
| `lua reload` | the scripts whose file changed since it was read |
| `lua reload garden/sprinkler` | this script, even unchanged |
| `lua reload --all` | every script loaded |
| `--restart` | with one of the above: `init` runs again for every entity, in place of `onReload` |

Each entity of the script keeps its table, so its fields (`self.dir`, `self.start`) stay, and `init` does not run
again. Before its next `update`, on the main thread, the entity takes the new version (its other callbacks, and
the calls of the game, already run the new code):

- a disabled entity runs again, and one whose `init` failed runs `init` again;
- the `components` it declares are made again only when the declaration changed, and go on as they were: a body keeps
  its velocity, a light turned off stays off, a clip plays on, even when a wrong declaration was refused in between. A
  value whose field you changed comes from the new version;
- then `onReload(self)` is called, if the script defines it. An error there disables the entity, as in any callback.

A component your game declares ([`registry.scripting().declarable(...)`](#declare-a-body)) starts
from its declaration alone when it is made again, unless its [[api:IDeclarationReader]] says what to keep
([[api:IDeclarationReader#keep|keep]]).

The new file replaces the old one: a function removed from it is gone, nothing is merged. A wait
(`self:after(seconds, "method")`, `self:every`) keeps its name and calls the new code. A version refused (it does not compile, or
it names a field after a method of the entities) leaves the previous one running, with a warning at its line: fix the
file and save it again.

## Tweaks of a script

A script declares its own [tweaks](tweak-values.md), the values you change while the game runs, at the top of its
file, once:

```lua
local T = tweaks.declare {
    speed = 9,                                  -- a number
    lives = { 3, int = true, min = 1, max = 5, description = "Lives at the start" },
    jump = { 2.5, min = 0, max = 10, step = 0.5 },
    fly = false,                                -- a boolean
    title = "hi",                               -- a string
    mode = { "once", choices = { "once", "toggle" } },
}
```

A value is its default, or a table with the default first then its options: `int`, `min`, `max`, `step`,
`description`, and `choices` for a string. `T` is read-only and the engine keeps it up to date: `T.speed` is a plain
read of a table, no call to Java, so read it where you use it, each update. Writing into `T` is an error.

The group of tweaks is named after the file: `scripts/garden/sprinkler.lua` gives `script.garden.sprinkler`, shown
by `tweak list`, the tweak window and the web page, and its place is the line of `tweaks.declare`. So
`tweak set script.garden.sprinkler.speed 4` changes the speed of every sprinkler at once. `tweaks.watch(name,
function)` adds a monitor the debug tools show, `tweaks.button(name, function)` an action they run on the main thread.

A value you changed by hand (command, window, page, `tweaks.txt`) survives a new version of the script, while its
name and its type stay; the default follows the file. A name removed disappears, a type changed starts from its new
default. The group closes when the script is unloaded, or when a new version declares nothing. A released game
reads the defaults. A mistake (a second `declare`, a `declare` inside a function, an unknown option, a wrong type or
bound) is an error at its line of the script.

## Commands of a script

A script declares [console commands](../getting-started/debug-console.md) at the top of its file, with the help, the
completion and the errors of the commands written in Java. Here the command `garden:plant` asks the gardener for
sprinklers:

[[example:gardener.lua]]

| Field | What it gives |
|---|---|
| `name` | the name of the command; its namespace is the first folder of the script (`scripts/garden/gardener.lua` gives `garden:plant`; `scripts:` for a script at the root, or a folder that is no namespace) |
| `level` | `"user"`, `"cheat"` or `"dev"` (the default) |
| `description` | the line of the help |
| `args` | the arguments in order: `{ name, type, optional = true, description = ..., choices = {...} }`; types `int`, `number`, `bool`, `word`, `text` (the rest of the line), `choice` |
| `sub` | the sub-commands by name, each with its `description`, `args` and `run` |
| `run` | `function(args, out)`: `args` by name (`nil` when an optional one is absent), `out.message` the answer, `out.data` its data; a string returned is the message |

The script owns its commands: they are removed and declared again at each version of the file, and removed when the
script is unloaded. A command whose identifier another owner has is refused, with an error at the line of the
script. An error in `run` fails the command with the file and the line, and leaves the script running.

A command runs outside of any entity, so it has no `self`: it changes the state of the file (a counter, here
`asked`), and an entity reads it in its `update`, as the gardener plants with `self:spawn`.

## Look at it while it runs

| Command | Effect |
|---|---|
| `entities list --map room` | each entity with its script, disabled ones with their reason |
| `entities info <entity>` | the same for one entity, with its links and its state |
| `lua info` | the scripted entities and the disabled ones, by script |
| `lua eval <code>` | runs a piece of Lua in the state of the scripts |
| `lua api` | what the scripts can call, your game included (`--luals`: the definitions for an editor) |
| `lua reload [script] [--all] [--restart]` | runs scripts again ([above](#change-a-script-while-the-game-runs)) |

## See also

- [Entities](entities.md): the world, the signals, what a room remembers.
- [Tweak values in game](tweak-values.md): the window, the web page, `tweaks.txt`.
- [Animations](animations.md): the sets, their clips, events, points and boxes.
- [Tiled maps](tiled-maps.md): the classes of the project that give the scripts to the objects.
- [The time of the game](game-time.md): the module `time`, a pause that stops the scripts and their waits.
- [2D lighting and shadows](lighting-2d.md): the lights and occluders the scripts declare.
- [The time of the game](game-time.md#sounds-that-pause-with-the-game): the sounds that pause with the game.
- [Random draws](random.md#in-a-script): `math.random`, the module `random`, the seed.
- [Sounds](sounds.md) and [Music](music.md): the descriptions, the voices, the volumes, the layers.
- [Test your game](../getting-started/test-your-game.md#test-without-a-window): scripts and their animations driven by
  simulated actions, without window.
- [Demo scenes](../reference/demo-scenes.md): `LuaPlatformer2D`, a whole room in this form, the player included.

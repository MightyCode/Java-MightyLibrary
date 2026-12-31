# Arcade physics

A platformer does not need real physics: it needs a player that stops exactly against a wall, lands exactly on a
floor, pushes a crate without a gap and rides a platform without sliding. The arcade physics of the engine moves its
bodies pixel by pixel in whole pixels, like Celeste and TowerFall: what you see is where the body is, and the same
inputs give the same game, tick after tick.

!!! note "Experimental"
    The package `physics.arcade` is experimental: its API may still change.

## A world and its bodies

The world, its grid of tiles and its gravity:

[[example:Platformer#world]]

[[api:ArcadeWorld2D]] counts in *units* of your game, here tiles of 16 pixels
([[api:ArcadeWorld2D#setPixelsPerUnit|setPixelsPerUnit]]; a new world takes the value of the project, the same as the
cameras, see [Pixel-perfect display](pixel-perfect-display.md)). Inside, each body has a whole position in pixels
plus a remainder below a pixel: a speed of 15 tiles per second moves it by exactly 4 pixels per tick. The gravity is
in units per second², y downward, as on the screen.

The player is an *actor*: moved by its speed and the gravity, blocked by what is solid.

[[example:Platformer#player]]

Its speed is set at each tick from the actions of the player, and the jump only when it stands on something
([[api:ArcadeBody#isOnGround|isOnGround]]). The world moves its bodies when you call
[[api:ArcadeWorld2D#step()|step()]], once per tick, in the `update` of your scene:

[[example:Platformer#update]]

`step()` cuts the time of the game into steps of the fixed tick of the engine: one step per tick at normal speed,
none while the game is paused, one tick out of two at half speed, always the same duration, so the game replays the
same way (see [The time of the game](game-time.md)). Read
the positions afterward: [[api:ArcadeBody#x|x()]] and [[api:ArcadeBody#y|y()]] in units,
[[api:ArcadeBody#pixelX|pixelX()]] and [[api:ArcadeBody#pixelY|pixelY()]] in whole pixels, those to draw.

A platformer often forgives a late or an early jump. A late one, just after walking off an edge (*coyote time*):
[[api:ArcadeBody#stepsSinceGround|stepsSinceGround()]] counts the steps since the body last stood on the ground, and
[[api:ArcadeBody#leftGroundRising|leftGroundRising()]] tells a jump from a fall, so that the grace time only follows a
fall. An early one, pressed just before landing (*jump buffer*):
[[api:IInputs#pressedWithin|pressedWithin(action, ticks)]] tells whether the action was pressed in the last
ticks, and [[api:IInputs#consumePressed|consumePressed]] forgets the press it answers for, so that it jumps once.
The ticks are those of the game: a pause or a freeze keeps the press, a slow motion lengthens the memory, and a key
pressed in the pause menu is not kept for the return, but one at a tick the command `time step` moves is
([[api:IInputManager#setPressClock|setPressClock]] for the clock of a world).
A slow motion has ticks without a step: a game that reads its commands once per step asks
`consumePressed(action, 1)` there rather than `inputPressed(action)`, and a press made between two steps is played by
the next one.
The rules and their durations stay in your game.

## The grid

[[api:ArrayArcadeGrid]] holds a kind for each tile, [[api:EArcadeCell]]: `EMPTY`, `SOLID` or `ONE_WAY`;
`setOutside` gives the kind of what is out of it (a wall, here). Change a tile at any time with `set` or `fill`: the
next step sees it. A level drawn in a [[api:TileMap]] uses [[api:TileMapArcadeGrid]] instead: it reads one layer of
the map directly, and a function of yours gives the kind of each tile number.

A tile does not have to block as a whole: [[api:ArrayArcadeGrid#setBoxes|setBoxes]] gives a cell one or more boxes in
whole pixels (a half tile, a quarter, a thin one-way plank), and only they block. A map made with Tiled gets them from
the collision zones of its tiles with [[api:TileMapArcadeGrid#ofTileRule|ofTileRule]], see
[Tiled maps](tiled-maps.md).

A *one-way* tile blocks only a body that comes down on its top: the player jumps through it from below and lands on
it. [[api:ArcadeBody#dropThrough|dropThrough()]] lets a body fall through the one-way tile or body it stands on
(Down on a platform).

Before you put something down or teleport it, ask the world whether the place is free: see *Queries* below.

## Solids, crates and platforms

A crate is an actor that others push:

[[example:Platformer#crate]]

[[api:ArcadeBody#setPushable|setPushable(true)]] makes it block the actors and move when one of them runs into it
horizontally: the crate stays against the pusher, pixel for pixel, and what stands on the crate moves with it. A row of
crates moves together or not at all: if the last one is against a wall, the pusher stops.

A moving platform is a *kinematic solid*: your code gives its path, and it pushes and carries the actors.

[[example:Platformer#platform]]

[[api:ArcadeWorld2D#createKinematic|createKinematic]] makes it. It goes through the tiles: its path is yours. The
actors standing on it ride it without a gap, even a stack of crates; those in its way are pushed. Its path here is a
route, followed by an [[api:ArcadeRouteMover]] (see [A platform on a route](#a-platform-on-a-route)). By hand,
[[api:ArcadeBody#moveTo|moveTo]] (or [[api:ArcadeBody#moveBy|moveBy]], or a speed) gives where it goes at the next
step.

Other settings of a body:

- [[api:ArcadeBody#setOneWay|setOneWay(true)]]: a solid that blocks only from above, like a one-way tile.
- [[api:ArcadeBody#setCategories|setCategories(0)]]: a solid that blocks nothing, a grating or a ladder;
  [[api:ArcadeBody#attachTo|attachTo(solid)]] makes an actor follow it exactly (the player holding the grating), until
  [[api:ArcadeBody#detach|detach()]].
- A door or a platform made of several boxes: attach the other kinematic solids to one of them with the same
  [[api:ArcadeBody#attachTo|attachTo(solid)]]. They move with it as one, pushing and carrying the actors together. For
  an entity, [[api:ArcadeBodyComponent#addPart|addPart]] does it.
- [[api:ArcadeBody#setRestitution|setRestitution]]: a body that bounces above a speed.
- [[api:ArcadeBody#setStepHeight|setStepHeight]]: an actor walks up and down steps of this height without leaving
  the ground.
- [[api:ArcadeBody#setCornerCorrection|setCornerCorrection]]: a jump whose head hits the corner of a tile, by this
  distance at most, slides beside it and goes on instead of stopping. A quarter of a tile forgives a jump made a
  little too early or too late; the actor never slides against its speed.
- [[api:ArcadeBody#setMaxFallSpeed|setMaxFallSpeed]]: the fastest fall of an actor, so that a long one stays
  readable. It holds whatever makes the body fall, your own speeds included: raise it during a dive attack, lower it
  while the player slides down a wall.
- [[api:ArcadeBody#setKeepsCarrierVelocity|setKeepsCarrierVelocity(true)]]: an actor that jumps or falls off a moving
  platform goes on at its speed instead of being left behind, and jumps higher from one that rises (see
  [Jump off a moving platform](#jump-off-a-moving-platform)).
- [[api:ArcadeWorld2D#remove|remove]] and [[api:ArcadeWorld2D#add|add]]: an object picked up leaves the world, and
  comes back where your code puts it.

### Jump off a moving platform

By default an actor in the air keeps its own speed alone: a jump straight up from a platform lands behind it. With
[[api:ArcadeBody#setKeepsCarrierVelocity|setKeepsCarrierVelocity(true)]], the speed of the platform is added to its
own once, when it leaves it for the air: a crate thrown off, a player who jumps, an actor that lets go of a grating.
The speed upward counts too, never the one downward: a jump is not shorter from a platform that goes down.

Many games set the horizontal speed of the player at each tick, from the keys: that replaces what was added. Read
[[api:ArcadeBody#carrierVelocityX|carrierVelocityX()]] at the tick of the jump instead, keep it, and add it to the
speed you set until the player lands. It is the speed of what carried the body during the last step, 0 when nothing
did.

## A platform on a route

A [[api:Route]] is a path through points, in units: straight segments ([[api:ERouteShape#LINEAR|LINEAR]]) or a curve
that goes through every point and rounds the corners ([[api:ERouteShape#SMOOTH|SMOOTH]]). A [[api:RouteFollower]] moves
along it: a speed or the duration of a whole way, a pause at each point, and at the end
([[api:ERouteMode]]) back the other way (`PING_PONG`, the default), around again (`LOOP`, the default of a closed
route) or a stop (`ONCE`, the next `start()` goes back). An acceleration ramps up and brakes at the stops only (a pause,
an end, a stop asked), never at a point crossed. Each point may carry its own pause and its own speed.

[[api:ArcadeRouteMover]] puts a kinematic solid on a follower:

[[example:Platformer#route]]

`attach()` puts the body on the start of the route and adds the mover to the listeners of the world
([[api:ArcadeWorld2D#addStepListener|addStepListener]]): before *each* step it advances the follower by the duration of
the step and asks the body to go there. A tick that runs two steps moves the platform twice, and a pause of the clock
of the world stops it: its passengers never drift from it. The anchor ([[api:ArcadeRouteMover#setAnchor|setAnchor]])
is the point of the body put on the route, a fraction of its box: `(0, 0)` its top left corner, `(0.5, 0)` the middle
of its top. A body taken out of the world waits there, its route with it.

The state of a follower is four values: [[api:RouteFollower#isRunning|isRunning()]],
[[api:RouteFollower#direction|direction()]], [[api:RouteFollower#progress|progress()]] (the distance along the route)
and [[api:RouteFollower#waitLeft|waitLeft()]] (the time left of the pause going on at a point). Save the ones you want
and give them back to [[api:RouteFollower#restore(boolean,int,float,float)|restore]]. The points reached are read after
the steps by [[api:ArcadeRouteMover#reachedCount|reachedCount()]] and
[[api:ArcadeRouteMover#reached|reached(i)]], then [[api:ArcadeRouteMover#clearReached|clearReached()]].

A step listener of your own ([[api:IArcadeStepListener]]) is the place of any move of the code that must follow the
time of the physics. An entity follows a route with [[api:RouteComponent]], which uses a mover when it has a kinematic
body: see [Entities](entities.md#follow-a-route).

## A walker that turns back

An enemy on patrol needs two answers from its body, both on the side it walks to:
[[api:ArcadeBody#isOnWall(EArcadeSide)|isOnWall(side)]], true against a tile or a closed door, and
[[api:ArcadeBody#hasGroundAhead|hasGroundAhead(side)]], false when the ground stops just past its feet. It turns
back when it is on the ground ([[api:ArcadeBody#isOnGround|isOnGround]]) and one of them says so. One-way tiles,
moving platforms and crates are ground too. A step that its step height lets it walk, up or down, is ground and no
wall: it goes on. A script asks the same questions ([Entity scripts](entity-scripts.md#declare-a-body)).

## Categories of collision

Your game names its categories of collision in its plugin; `solid` and `actor` are those of the engine:

[[example:ThiefScripts#plugin]]

A body *is* in some categories and *sees* others, its mask. Seen from the actor that moves or is pushed: another body
blocks it, carries it and pushes it when its mask sees one of the categories of that body. By default a kinematic
solid is `solid`, an actor is `actor`, and an actor sees `solid`: the actors cross one another, the solids stop them.
A player that the enemies stop sees them too:

[[example:ThiefScripts#player]]

The rule goes one way: the enemy, which sees only the solids, walks through the player. A ghost whose mask is 0
goes through the walls; the tiles of the grid always block, unless
[[api:ArcadeBody#setPassesOneWayCells|setPassesOneWayCells(true)]] lets a body through the one-way tiles.
[[api:ArcadeBody#setPushable|setPushable(true)]] and [[api:ArcadeBody#setOneWay|setOneWay(true)]] add `solid` to the
categories of a body. [[api:ArcadeWorld2D#collisionCategories|collisionCategories()]] turns names into bits;
`physics bodies` shows them by name.

[[api:ArcadeBody#move|move(dx, dy)]] moves an actor at once with the same rules, pushing what it pushes, and says
whether something stopped it: a patrol given by your code. A script declares the same body in Lua
([Entity scripts](entity-scripts.md), section *Declare a body*).

## Queries

The world answers questions about a box, a point or a line, between the steps or from the listener at the end of a step:

- [[api:ArcadeWorld2D#fits|fits(x, y, width, height)]]: does the box overlap a solid tile, or a solid box of a tile?
  One-way tiles and the bodies do not count. [[api:ArcadeWorld2D#fits|fits(body)]] asks the same for a body where it
  is, in its pixels, also for a body out of the world;
- [[api:ArcadeWorld2D#bodiesIn|bodiesIn(x, y, width, height, mask, exclude, out)]]: which bodies overlap the box? A
  body is found when its categories have a bit of the mask
  ([[api:CollisionCategories#ALL_BITS|CollisionCategories.ALL_BITS]] for all of them, a body without category never
  is), `exclude` is never found (`null` for none);
  [[api:ArcadeWorld2D#bodiesOverlapping|bodiesOverlapping(body, mask, out)]] takes the box of a body, the body itself
  left out, and [[api:ArcadeWorld2D#bodiesAt|bodiesAt(x, y, mask, exclude, out)]] a point (the mouse);
- [[api:ArcadeWorld2D#crossesSolid|crossesSolid(fromX, fromY, toX, toY, mask)]]: does the line go through a wall, a
  solid tile or a kinematic solid of the mask? An enemy sees the player when the line between them crosses nothing.
  The matter in which the line starts or ends does not count, nor do the one-way tiles and the actors;
- [[api:ArcadeWorld2D#rayCast|rayCast(fromX, fromY, toX, toY, mask, exclude, out)]]: what does the line meet first,
  and where? A solid tile, or a body of the mask, actor or solid. The [[api:ArcadeRayHit]] of yours it fills gives the
  body (`null` for a tile), the point, the side touched and the distance. What the line starts in is not met, nor is
  what is one-way.

The boxes are rounded to the pixels as a body would be, and a body that only touches the box is not in it. The bodies
found go into a list of yours, cleared first, in the order of the world: kept by the game, it allocates nothing at
each tick. A door that waits until nothing stands in it, and a crate put down only where it fits:

[[example:Platformer#query]]

A laser that stops at the first thing it touches. A ray costs a little for each pixel of its length: end it at the
range of the shot.

[[example:Platformer#ray]]

A script asks the same with `physics.bodiesIn`, `physics.bodiesAt`, `physics.fits`, `physics.crossesSolid`,
`physics.rayCast` and `self.body:fits()` ([Entity scripts](entity-scripts.md)); `physics query x y width height` and
`physics ray x y toX toY` show the answers in the console.

The world finds the bodies by square cells of 64 physics pixels, and lists each body in every cell it overlaps. A game
whose bodies are commonly several hundred pixels wide makes the cells larger when it creates its world,
[[api:ArcadeWorld2D#setCellPixels|setCellPixels(256)]]: the answers are the same, only their cost changes.

## Zones that notice

A deadly room, the exit of a level, a pressure plate, the sight of an enemy: a *zone* is a box that notices the bodies
in it and blocks nothing. It is not a body: no body, no query and no ray meets it.

[[example:Platformer#zone]]

[[api:ArcadeWorld2D#createZone|createZone]] puts it in the world. At the end of each step, once every body is at its
place, the world reads who is in the zone with the rule of `bodiesIn`, then tells its [[api:IArcadeZoneListener]] what
changed, after the events of the bodies: the exits of every zone first, then the entries. A body that goes from one zone
to the next leaves the first before it enters the second. Each entry has exactly one exit, also when the body was taken
out of the world ([[api:ArcadeBody#isInWorld|isInWorld()]] is then false) or the zone switched off
([[api:ArcadeZone#setEnabled|setEnabled(false)]]): a counter always comes back to 0. Only a zone that you
[[api:ArcadeWorld2D#remove(ArcadeZone)|remove]] says nothing more.

- **Who is noticed**: the bodies in one of the categories of its [[api:ArcadeZone#setMask|mask]], `actor` alone by
  default. An enemy whose only category is `enemy` is not noticed until the mask has it. The tiles and the other zones
  never are, and [[api:ArcadeZone#setExcluded|setExcluded(body)]] leaves one body out.
- **Who is inside now**: [[api:ArcadeZone#bodies|bodies()]], [[api:ArcadeZone#contains|contains(body)]] and
  [[api:ArcadeZone#isEmpty|isEmpty()]], for what lasts as long as someone stays (a current, a poison).
- **A zone that moves**: [[api:ArcadeZone#attachTo|attachTo(body, dx, dy)]] makes it follow a body, read where the body
  ends each step; [[api:ArcadeZone#setPosition|setPosition]] and [[api:ArcadeZone#setSize|setSize]] count from the next
  step.

A body fast enough to cross the whole zone within one step is not noticed: make a thin zone thicker, or ask
`crossesSolid` or `rayCast` along its way.

With [entities](entities.md), give the zone to one of them: [[api:ArcadeZoneComponent]] notices the *entities*, each
once even with several boxes, never its own. Its [[api:IZoneListener]] is called during the update of its entity, where
it may create, move or remove any entity, and nothing is told while that entity is out of the active area. A script
declares it in Lua ([Entity scripts](entity-scripts.md#declare-a-zone)). `physics zones` lists the zones, with who is
in them.

## Crushed, landed, hit

A solid that pushes an actor against a wall crushes it, and goes on. Your [[api:IArcadeListener]] decides what this
means:

```java
world.setListener(new IArcadeListener() {
    @Override
    public void onCrush(ArcadeBody body, ArcadeBody solid) {
        if (body == player)
            respawn();
        else
            world.remove(body);
    }
});
```

Its methods `onHit` (a side hits a tile or a body), `onLand`, `onLeaveGround` and `onCrush` are called at the end of
the step, in order; they may change, add or remove bodies. A solid that must stop instead of crushing an actor
([[api:ArcadeBody#setIncompressible|setIncompressible(true)]] on the actor: a heavy block) stops before it.

An entity can listen to its own body alone: give the same kind of listener to its component
([[api:ArcadeBodyComponent#setListener|setListener]]). It is called during the update of the entity, after the steps,
where it may do anything, moving the body at once included. The script of an entity is told the same way, by its
callbacks `onBodyHit`, `onLand`, `onLeaveGround`, `onCrush` and `onEmbed`
([Entity scripts](entity-scripts.md#declare-a-body)).

## When the grid changes under a body

The grid may change while an actor stands in a place: a tile set by the game, a zone of a
[[api:CutoutArcadeGrid]] that moves away, switches off or shrinks, a new grid. The world does not stop it: at the end of each step it
reads, for each actor, whether its box overlaps a solid tile or a solid box of a tile, the rule of `fits(body)`. An
actor caught there is [[api:ArcadeBody#isEmbedded|isEmbedded()]] until it is free again, and your listener receives
[[api:IArcadeListener#onEmbed|onEmbed]] once, when it goes from free to caught, after the other events of that body.
The cause is not known: an actor that your code places inside a wall (`setPosition`, `setSize`, a new actor) is caught
the same way at the next step.

What it means is up to your game. Move it out, kill it, restart the room, or leave it: an actor caught moves through
what it overlaps and stops at the next edge.
[[api:ArcadeWorld2D#findFreePlace|findFreePlace(body, maxDistance, mask, out)]] gives the nearest place where it would
be free, in every direction, without moving it:

```java
world.setListener(new IArcadeListener() {
    private final Vector2f place = new Vector2f();

    @Override
    public void onEmbed(ArcadeBody body) {
        if (world.findFreePlace(body, 2, body.mask(), place))
            body.setPosition(place.x, place.y);
        else if (body == player)
            respawn();
    }
});
```

The nearest place is the smallest shift in whole pixels, up to the distance (in units, at most
[[api:ArcadeWorld2D#MAX_FREE_PLACE_PIXELS|MAX_FREE_PLACE_PIXELS]] pixels); on a tie, upward first, then leftward. It
is free of the grid and of the bodies whose categories have a bit of the mask (`body.mask()` keeps it out of the
solids, 0 looks at the grid alone). The search costs more as the distance grows: keep it short, a tile or two.

A game may refuse the change instead: [[api:ArcadeWorld2D#embeddedBodies|embeddedBodies(mask, out)]] lists the actors
caught now, without waiting for the step, so a zone about to close on an actor is put back where it was. A script
reads the state with `self.body:isEmbedded()`; `physics bodies` shows it in its field `embedded`, and the debug
drawing gives an actor caught its own color.

## How a step works

Before each [[api:ArcadeWorld2D#step()|step()]], the step listeners are called in the order they were added: the
routes give the moves of their platforms. Then, in the step:

1. Each actor finds what carries it: the solid it is attached to, or the body under its feet.
2. The kinematic solids move, in the order you created them, along x then y, one pixel at a time, pushing the actors
   in their way and carrying those on them.
3. The actors move, in the order you created them: gravity, speed, then x and y one pixel at a time.
4. The contacts are read: which sides touch something, what the actor stands on.
5. The zones read who is in them.
6. The listener receives the events of the bodies, then those of the zones receive theirs.

Each pixel is all or nothing: a body and everything it must push move together, or nothing moves. This is why a crate
never sinks into a wall and a pusher is never ahead of its crate. Pushing comes before carrying: a platform first
pushes what is in its way, then its passengers follow by the same pixel.

A tile blocks only the pixel that enters it: a body put inside a wall by your code (a respawn, a crushed body) gets out
freely instead of being stuck.

The frames between two steps draw each body between its position before the step and its position now
([[api:ArcadeBody#drawPosition(Vector2f)|drawPosition]], [[api:ArcadeWorld2D#drawFraction()|drawFraction]]): smooth in
slow motion, fixed in a pause. [[api:ArcadeBody#setPosition(float,float)|setPosition]] is a teleport, drawn at once;
the speed and [[api:ArcadeBody#moveTo(float,float)|moveTo]] are drawn on the way. See
[The time of the game](game-time.md).

## Debug

In debug mode, the command `physics` lists the worlds of the engine (call
[[api:ArcadeWorld2D#unregister|unregister()]] in the `unload` of your scene, so that the world leaves the list):

| Command | Effect |
|---|---|
| `physics` | the worlds: bodies, gravity, steps, their clock |
| `physics bodies` | each body: position in pixels and units, speed, contacts, what it stands on |
| `physics zones` | each zone: its box, the categories it notices, the bodies in it |
| `physics draw on` | draws the boxes, the contacts, the tiles around the bodies, the zones (light green when a body is in it) |

A world stops with its clock: `time pause`, `time step 1` and `time resume` pause the game, move it by one tick and
start it again. While a tick grants no step (a pause, a slow motion), [[api:ArcadeWorld2D#willStep|willStep()]] is
false: skip the commands of the player then (a press, a timer in ticks), or they are applied again at each frame of
the pause.

The drawing needs the world to give it to the debug drawings of its view: `world.debugDraw(debugDraw())` in the
`display` of your scene, where the boxes stay on the bodies drawn between two steps. The gravity of a world is a tweakable value of its
group (`tweak set platformer.gravity 0 40`, see [Tweak values in game](tweak-values.md)).

## Not there yet

Slopes, friction, masses (a heavy crate pushed slower), zones that are not one rectangle, and rigid bodies that turn are
not part of the arcade physics today.

## See also

- [Pixel-perfect display](pixel-perfect-display.md): the units and the pixel.
- [Follow camera](follow-camera.md): a camera that follows the player.
- [Tiled maps](tiled-maps.md): the grid read from a map, with the boxes of its partial tiles.
- [The time of the game](game-time.md): pause, slow motion, a world with its own clock.
- [Cutout zones](cutout-zones.md): a grid cut by zones, a wall that closes on a body.
- [Reference of the commands](../reference/commands.md): `physics` in full.
